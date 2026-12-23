package app.linkedinagent.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.linkedinagent.LinkedInAgentApp
import app.linkedinagent.R
import app.linkedinagent.core.PlanWidgetProvider
import app.linkedinagent.data.WorkflowDraft
import app.linkedinagent.net.LlmException
import app.linkedinagent.net.LlmPresets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowId
import app.linkedinagent.workflow.WorkflowOutput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WorkflowViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as LinkedInAgentApp).container

    /** Above this rough token count, the app asks the user before it sends a prompt. */
    data class PendingLarge(val tokens: Int, val hook: ResultBlock? = null)

    data class UiState(
        val workflow: WorkflowId? = null,
        val inputs: Map<String, String> = emptyMap(),
        val busy: Boolean = false,
        val error: String? = null,
        val output: WorkflowOutput? = null,
        val hooksOutput: WorkflowOutput? = null,
        val hooksVisible: Boolean = false,
        val chosenHook: ResultBlock? = null,
        val loggedIndices: Set<Int> = emptySet(),
        val pdfBusy: Boolean = false,
        val pdfError: String? = null,
        val streamText: String = "",
        val pendingLarge: PendingLarge? = null,
        val feedback: String = "",
        val canRetry: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var runJob: Job? = null

    /**
     * Called when a workflow screen opens. Keeps state when the same workflow is shown again,
     * and restores the saved draft the first time the workflow opens.
     */
    fun ensure(workflow: WorkflowId) {
        if (_state.value.workflow == workflow) return
        val draft = container.drafts.load(workflow)
        _state.value = if (draft == null) {
            UiState(workflow = workflow)
        } else {
            UiState(
                workflow = workflow,
                inputs = draft.inputs,
                output = draft.output?.let { container.engine.restoreDrafts(it) },
                hooksOutput = draft.hooksOutput?.let { container.engine.restoreDrafts(it) },
                hooksVisible = draft.hooksVisible,
                chosenHook = draft.chosenHook,
                loggedIndices = draft.loggedIndices,
                feedback = draft.feedback,
            )
        }
    }

    fun setInput(key: String, value: String) {
        _state.update { it.copy(inputs = it.inputs + (key to value), error = null) }
        persist()
    }

    fun setFeedback(value: String) {
        _state.update { it.copy(feedback = value) }
        persist()
    }

    fun retry() {
        if (_state.value.busy) return
        performRun()
    }

    fun regenerate() {
        if (_state.value.busy) return
        performRun()
    }

    /** Fills the first text field with text shared from another app. */
    fun applySharedText(text: String) {
        val current = _state.value
        val field = current.workflow?.fields?.firstOrNull() ?: return
        _state.update {
            it.copy(
                inputs = it.inputs + (field.key to text),
                output = null,
                hooksOutput = null,
                hooksVisible = false,
                chosenHook = null,
                loggedIndices = emptySet(),
                error = null,
            )
        }
        persist()
    }

    fun run() {
        val current = _state.value
        val workflow = current.workflow ?: return
        val missing = workflow.fields.filter { field ->
            field.required && current.inputs[field.key].orEmpty().isBlank()
        }
        if (missing.isNotEmpty()) {
            val labels = missing.joinToString(", ") { uiContext().getString(it.labelRes) }
            _state.update { it.copy(error = uiContext().getString(R.string.workflow_input_missing, labels), canRetry = false) }
            return
        }
        val config = container.settings.llmConfig()
        if (!workflow.local && !config.isUsable) {
            val message = if (config.hasValidBaseUrl) R.string.workflow_needs_key else R.string.error_bad_url
            _state.update { it.copy(error = uiContext().getString(message), canRetry = false) }
            return
        }
        if (!workflow.local) {
            val tokens = container.engine.estimateRunTokens(
                workflow = workflow,
                inputs = current.inputs,
                context = container.userContext(),
                saveTokens = config.saveTokens,
            )
            if (tokens > LARGE_PROMPT_TOKENS) {
                _state.update { it.copy(pendingLarge = PendingLarge(tokens), error = null) }
                return
            }
        }
        performRun()
    }

    private fun performRun() {
        val current = _state.value
        val workflow = current.workflow ?: return
        val config = container.settings.llmConfig()
        _state.update {
            it.copy(
                busy = true,
                error = null,
                output = null,
                hooksOutput = null,
                loggedIndices = emptySet(),
                chosenHook = null,
                streamText = "",
                pendingLarge = null,
                canRetry = false,
            )
        }
        val estimatedTokens = if (workflow.local) 0 else container.engine.estimateRunTokens(
            workflow = workflow,
            inputs = current.inputs,
            context = container.userContext(),
            saveTokens = config.saveTokens,
        )
        val feedbackExtra = if (current.feedback.isNotBlank()) {
            mapOf("Feedback from the user" to current.feedback)
        } else {
            emptyMap()
        }
        runJob = viewModelScope.launch {
            try {
                val output = container.engine.run(
                    workflow = workflow,
                    inputs = current.inputs,
                    context = container.userContext(),
                    config = config,
                    extra = feedbackExtra,
                    onDelta = ::appendStream,
                )
                container.settings.addTokens(estimatedTokens, workflow.name, LlmPresets.providerName(config.baseUrl))
                output.blocks.forEach { block ->
                    block.humanized?.let { container.settings.addHumanScore(it.after.overall) }
                }
                _state.update {
                    it.copy(
                        busy = false,
                        output = output,
                        hooksOutput = if (workflow.postPipeline) output else null,
                        hooksVisible = workflow.postPipeline,
                        streamText = "",
                        canRetry = false,
                    )
                }
                persist()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        busy = false,
                        error = errorText(error),
                        streamText = "",
                        canRetry = isRetryable(error),
                    )
                }
            } finally {
                runJob = null
            }
        }
    }

    /** Stops a live request. The partial streamed text is dropped and the inputs stay saved. */
    fun cancel() {
        if (!_state.value.busy) return
        runJob?.cancel()
        runJob = null
        _state.update {
            it.copy(busy = false, streamText = "", error = null, pendingLarge = null, canRetry = true)
        }
    }

    fun chooseHook(block: ResultBlock) {
        val current = _state.value
        val workflow = current.workflow ?: return
        if (workflow != WorkflowId.POST) return
        val config = container.settings.llmConfig()
        if (!config.isUsable) {
            _state.update { it.copy(error = uiContext().getString(R.string.workflow_needs_key), canRetry = false) }
            return
        }
        val tokens = container.engine.estimatePostTokens(
            idea = current.inputs["idea"].orEmpty(),
            hookLabel = block.label,
            hookLine = block.body,
            context = container.userContext(),
            saveTokens = config.saveTokens,
        )
        if (tokens > LARGE_PROMPT_TOKENS) {
            _state.update { it.copy(pendingLarge = PendingLarge(tokens, block), error = null) }
            return
        }
        performChooseHook(block)
    }

    private fun performChooseHook(block: ResultBlock) {
        val current = _state.value
        val config = container.settings.llmConfig()
        _state.update {
            it.copy(
                busy = true,
                error = null,
                loggedIndices = emptySet(),
                streamText = "",
                pendingLarge = null,
                canRetry = false,
            )
        }
        val estimatedTokens = container.engine.estimatePostTokens(
            idea = current.inputs["idea"].orEmpty(),
            hookLabel = block.label,
            hookLine = block.body,
            context = container.userContext(),
            saveTokens = config.saveTokens,
        )
        runJob = viewModelScope.launch {
            try {
                val output = container.engine.writePost(
                    idea = current.inputs["idea"].orEmpty(),
                    hookLabel = block.label,
                    hookLine = block.body,
                    context = container.userContext(),
                    config = config,
                    onDelta = ::appendStream,
                )
                container.settings.addTokens(estimatedTokens, current.workflow?.name, LlmPresets.providerName(config.baseUrl))
                output.blocks.forEach { block ->
                    block.humanized?.let { container.settings.addHumanScore(it.after.overall) }
                }
                _state.update {
                    it.copy(
                        busy = false,
                        output = output,
                        hooksVisible = false,
                        chosenHook = block,
                        streamText = "",
                        canRetry = false,
                    )
                }
                persist()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        busy = false,
                        error = errorText(error),
                        streamText = "",
                        canRetry = isRetryable(error),
                    )
                }
            } finally {
                runJob = null
            }
        }
    }

    fun confirmLarge() {
        val pending = _state.value.pendingLarge ?: return
        _state.update { it.copy(pendingLarge = null) }
        if (pending.hook == null) performRun() else performChooseHook(pending.hook)
    }

    fun cancelLarge() = _state.update { it.copy(pendingLarge = null) }

    private fun appendStream(chunk: String) {
        _state.update { it.copy(streamText = it.streamText + chunk) }
    }

    fun backToHooks() {
        val hooks = _state.value.hooksOutput ?: return
        _state.update {
            it.copy(
                output = hooks,
                hooksVisible = true,
                chosenHook = null,
                loggedIndices = emptySet(),
            )
        }
        persist()
    }

    /** Logs the chosen draft block. Each draft has its own button and its own log entry. */
    fun markPosted(index: Int) {
        val current = _state.value
        val workflow = current.workflow ?: return
        if (!workflow.canLog) return
        val block = current.output?.blocks?.getOrNull(index) ?: return
        if (!block.draft) return
        container.logs.add(
            workflow = workflow.name,
            hook = current.chosenHook?.label.orEmpty(),
            firstLine = block.displayBody,
        )
        _state.update { it.copy(loggedIndices = it.loggedIndices + index) }
        persist()
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun authorName(): String = container.settings.settings.value.name

    fun clearResult() {
        _state.update {
            it.copy(
                output = null,
                hooksOutput = null,
                error = null,
                hooksVisible = false,
                chosenHook = null,
                loggedIndices = emptySet(),
                streamText = "",
            )
        }
        persist()
    }

    private fun persist(state: UiState = _state.value) {
        val workflow = state.workflow ?: return
        val existing = container.drafts.load(workflow)
        container.drafts.save(
            workflow,
            WorkflowDraft(
                inputs = state.inputs,
                output = state.output,
                hooksOutput = state.hooksOutput,
                hooksVisible = state.hooksVisible,
                chosenHook = state.chosenHook,
                loggedIndices = state.loggedIndices,
                feedback = state.feedback,
                label = existing?.label.orEmpty(),
                pinned = existing?.pinned ?: false,
            ),
        )
        if (workflow == WorkflowId.PLAN) {
            try {
                PlanWidgetProvider.updateAll(app())
            } catch (_: RuntimeException) {
                // The widget is optional.
            }
        }
    }

    private fun errorText(error: Throwable): String = when (error) {
        is LlmException -> ErrorMessages.llm(uiContext(), error)
        is java.io.IOException -> uiContext().getString(R.string.error_network)
        else -> uiContext().getString(R.string.error_unknown, error.message.orEmpty())
    }

    private fun isRetryable(error: Throwable): Boolean = when (error) {
        is LlmException.NoKey, is LlmException.Unauthorized, is LlmException.BadUrl -> false
        else -> true
    }

    private fun uiContext(): android.content.Context =
        LocaleHelper.localized(app(), container.settings.settings.value.language)

    private fun app(): Application = getApplication()

    private companion object {
        const val LARGE_PROMPT_TOKENS = 12_000
    }
}
