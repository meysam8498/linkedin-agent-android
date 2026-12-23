package app.linkedinagent.desktop

import app.linkedinagent.R
import app.linkedinagent.data.WorkflowDraft
import app.linkedinagent.net.LlmException
import app.linkedinagent.net.LlmPresets
import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowId
import app.linkedinagent.workflow.WorkflowOutput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Runs one workflow for the desktop UI. It follows the Android view model: validate inputs,
 * ask before a large prompt, stream text, save a draft, and log a post only when asked.
 */
class WorkflowController(
    private val container: DesktopContainer,
    val workflow: WorkflowId,
) {
    data class PendingLarge(val tokens: Int, val hook: ResultBlock? = null)

    data class State(
        val inputs: Map<String, String> = emptyMap(),
        val busy: Boolean = false,
        val error: String? = null,
        val output: WorkflowOutput? = null,
        val hooksOutput: WorkflowOutput? = null,
        val hooksVisible: Boolean = false,
        val chosenHook: ResultBlock? = null,
        val loggedIndices: Set<Int> = emptySet(),
        val streamText: String = "",
        val pendingLarge: PendingLarge? = null,
        val feedback: String = "",
        val canRetry: Boolean = false,
        val message: String? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<State> = _state.asStateFlow()
    private var runJob: Job? = null

    private fun restore(): State {
        val draft = container.drafts.load(workflow)
        return if (draft == null) {
            State()
        } else {
            State(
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

    private fun strings(): Strings = Strings(container.settings.settings.value.language)

    fun setInput(key: String, value: String) {
        _state.update { it.copy(inputs = it.inputs + (key to value), error = null) }
        persist()
    }

    fun setFeedback(value: String) {
        _state.update { it.copy(feedback = value) }
        persist()
    }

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
                message = null,
            )
        }
        persist()
    }

    fun run() {
        val current = _state.value
        val text = strings()
        val missing = workflow.fields.filter { field ->
            field.required && current.inputs[field.key].orEmpty().isBlank()
        }
        if (missing.isNotEmpty()) {
            val labels = missing.joinToString(", ") { text.t(it.labelRes) }
            _state.update { it.copy(error = text.f("workflow_input_missing", labels), canRetry = false) }
            return
        }
        val config = container.settings.llmConfig()
        if (!workflow.local && !config.isUsable) {
            val message = if (config.hasValidBaseUrl) R.string.workflow_needs_key else R.string.error_bad_url
            _state.update { it.copy(error = text.t(message), canRetry = false) }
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

    fun retry() {
        if (!_state.value.busy) performRun()
    }

    fun regenerate() {
        if (!_state.value.busy) performRun()
    }

    fun cancel() {
        if (!_state.value.busy) return
        runJob?.cancel()
        runJob = null
        _state.update { it.copy(busy = false, streamText = "", error = null, pendingLarge = null, canRetry = true) }
    }

    fun confirmLarge() {
        val pending = _state.value.pendingLarge ?: return
        _state.update { it.copy(pendingLarge = null) }
        if (pending.hook == null) performRun() else performChooseHook(pending.hook)
    }

    fun cancelLarge() = _state.update { it.copy(pendingLarge = null) }

    fun chooseHook(block: ResultBlock) {
        val current = _state.value
        if (workflow != WorkflowId.POST) return
        val config = container.settings.llmConfig()
        if (!config.isUsable) {
            _state.update { it.copy(error = strings().t(R.string.workflow_needs_key), canRetry = false) }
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

    fun backToHooks() {
        val hooks = _state.value.hooksOutput ?: return
        _state.update {
            it.copy(output = hooks, hooksVisible = true, chosenHook = null, loggedIndices = emptySet(), message = null)
        }
        persist()
    }

    fun markPosted(index: Int) {
        val current = _state.value
        if (!workflow.canLog) return
        val block = current.output?.blocks?.getOrNull(index) ?: return
        if (!block.draft) return
        container.logs.add(
            workflow = workflow.name,
            hook = current.chosenHook?.label.orEmpty(),
            firstLine = block.displayBody,
        )
        _state.update { it.copy(loggedIndices = it.loggedIndices + index, message = strings().t(R.string.workflow_marked_posted)) }
        persist()
    }

    /** Waits for a running request. Used by tests. */
    suspend fun awaitIdle() {
        runJob?.join()
    }

    private fun performRun() {
        val current = _state.value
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
                message = null,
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
        runJob = scope.launch {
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
                    it.copy(busy = false, error = errorText(error), streamText = "", canRetry = isRetryable(error))
                }
            }
        }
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
                message = null,
            )
        }
        val estimatedTokens = container.engine.estimatePostTokens(
            idea = current.inputs["idea"].orEmpty(),
            hookLabel = block.label,
            hookLine = block.body,
            context = container.userContext(),
            saveTokens = config.saveTokens,
        )
        runJob = scope.launch {
            try {
                val output = container.engine.writePost(
                    idea = current.inputs["idea"].orEmpty(),
                    hookLabel = block.label,
                    hookLine = block.body,
                    context = container.userContext(),
                    config = config,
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
                    it.copy(busy = false, error = errorText(error), streamText = "", canRetry = isRetryable(error))
                }
            }
        }
    }

    private fun appendStream(chunk: String) {
        _state.update { it.copy(streamText = it.streamText + chunk) }
    }

    private fun persist() {
        val state = _state.value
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
    }

    private fun errorText(error: Throwable): String {
        val text = strings()
        return when (error) {
            is LlmException -> when (error) {
                LlmException.NoKey -> text.t(R.string.error_no_key)
                LlmException.Unauthorized -> text.t(R.string.error_bad_key)
                LlmException.BadUrl -> text.t(R.string.error_bad_url)
                is LlmException.RateLimited -> text.f(R.string.error_rate_limited, error.retryAfterSeconds)
                is LlmException.Server -> text.f(R.string.error_server, error.status)
                LlmException.Network -> text.t(R.string.error_network)
                LlmException.Timeout -> text.t(R.string.error_timeout)
                is LlmException.BadResponse -> text.t(R.string.error_bad_response)
            }
            is java.io.IOException -> text.t(R.string.error_network)
            else -> text.f(R.string.error_unknown, error.message.orEmpty())
        }
    }

    private fun isRetryable(error: Throwable): Boolean = when (error) {
        is LlmException.NoKey, is LlmException.Unauthorized, is LlmException.BadUrl -> false
        else -> true
    }

    companion object {
        const val LARGE_PROMPT_TOKENS = 12_000
    }
}
