package app.linkedinagent.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.linkedinagent.LinkedInAgentApp
import app.linkedinagent.R
import app.linkedinagent.net.LlmException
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
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Called when a workflow screen opens. Keeps state when the same workflow is shown again. */
    fun ensure(workflow: WorkflowId) {
        if (_state.value.workflow != workflow) {
            _state.value = UiState(workflow = workflow)
        }
    }

    fun setInput(key: String, value: String) {
        _state.update { it.copy(inputs = it.inputs + (key to value), error = null) }
    }

    fun run() {
        val current = _state.value
        val workflow = current.workflow ?: return
        val missing = workflow.fields.filter { field ->
            field.required && current.inputs[field.key].orEmpty().isBlank()
        }
        if (missing.isNotEmpty()) {
            val labels = missing.joinToString(", ") { uiContext().getString(it.labelRes) }
            _state.update { it.copy(error = uiContext().getString(R.string.workflow_input_missing, labels)) }
            return
        }
        val config = container.settings.llmConfig()
        if (!workflow.local && !config.isUsable) {
            val message = if (config.hasValidBaseUrl) R.string.workflow_needs_key else R.string.error_bad_url
            _state.update { it.copy(error = uiContext().getString(message)) }
            return
        }
        _state.update {
            it.copy(
                busy = true,
                error = null,
                output = null,
                hooksOutput = null,
                loggedIndices = emptySet(),
                chosenHook = null,
            )
        }
        viewModelScope.launch {
            runCatching {
                container.engine.run(
                    workflow = workflow,
                    inputs = current.inputs,
                    context = container.userContext(),
                    config = config,
                )
            }.onSuccess { output ->
                _state.update {
                    it.copy(
                        busy = false,
                        output = output,
                        hooksOutput = if (workflow.postPipeline) output else null,
                        hooksVisible = workflow.postPipeline,
                    )
                }
            }.onFailure { error ->
                _state.update { it.copy(busy = false, error = errorText(error)) }
            }
        }
    }

    fun chooseHook(block: ResultBlock) {
        val current = _state.value
        val workflow = current.workflow ?: return
        if (workflow != WorkflowId.POST) return
        val config = container.settings.llmConfig()
        if (!config.isUsable) {
            _state.update { it.copy(error = uiContext().getString(R.string.workflow_needs_key)) }
            return
        }
        _state.update { it.copy(busy = true, error = null, loggedIndices = emptySet()) }
        viewModelScope.launch {
            runCatching {
                container.engine.writePost(
                    idea = current.inputs["idea"].orEmpty(),
                    hookLabel = block.label,
                    hookLine = block.body,
                    context = container.userContext(),
                    config = config,
                )
            }.onSuccess { output ->
                _state.update {
                    it.copy(
                        busy = false,
                        output = output,
                        hooksVisible = false,
                        chosenHook = block,
                    )
                }
            }.onFailure { error ->
                _state.update { it.copy(busy = false, error = errorText(error)) }
            }
        }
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
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun authorName(): String = container.settings.settings.value.name

    fun clearResult() = _state.update {
        it.copy(
            output = null,
            hooksOutput = null,
            error = null,
            hooksVisible = false,
            chosenHook = null,
            loggedIndices = emptySet(),
        )
    }

    private fun errorText(error: Throwable): String = when (error) {
        is LlmException -> ErrorMessages.llm(uiContext(), error)
        else -> uiContext().getString(R.string.error_unknown, error.message.orEmpty())
    }

    private fun uiContext(): android.content.Context =
        LocaleHelper.localized(app(), container.settings.settings.value.language)

    private fun app(): Application = getApplication()
}
