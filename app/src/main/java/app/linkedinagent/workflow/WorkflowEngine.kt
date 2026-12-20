package app.linkedinagent.workflow

import app.linkedinagent.core.Humanizer
import app.linkedinagent.core.RepoAssets
import app.linkedinagent.core.TokenSaver
import app.linkedinagent.net.LlmClient
import app.linkedinagent.net.LlmConfig
import app.linkedinagent.net.LlmException
import app.linkedinagent.net.LlmPresets

/**
 * Runs the repo's workflow. LLM calls are isolated behind [LlmClient]; the humanizer always
 * runs on the device, on every draft, before the user sees it.
 */
class WorkflowEngine(
    private val llm: LlmClient,
    private val prompts: PromptBuilder = PromptBuilder(),
    /** Text for the footer when a keyless provider was rate limited and another one answered. */
    private val fallbackNote: (from: String, to: String) -> String = { from, to ->
        "Used $to after $from was rate limited."
    },
) {

    /**
     * [onDelta] gets each new piece of raw model text while the call is running.
     * The parsed, humanized result still comes back at the end.
     */
    suspend fun run(
        workflow: WorkflowId,
        inputs: Map<String, String>,
        context: UserContext,
        config: LlmConfig,
        extra: Map<String, String> = emptyMap(),
        onDelta: (String) -> Unit = {},
    ): WorkflowOutput {
        if (workflow.local) return runLocalHumanizer(inputs["text"].orEmpty())
        if (workflow.postPipeline) {
            return runHooks(inputs["idea"].orEmpty(), context, config, onDelta)
        }
        val userPrompt = prompts.userPrompt(labelInputs(workflow, inputs), extra)
        val reply = send(prompts.systemPrompt(workflow, context), userPrompt, config, onDelta)
        return appendNote(humanizeDrafts(ResultParser.parse(reply.text)), reply.note)
    }

    /** Step 3 of li-post: three hooks from the 21 formulas. */
    suspend fun runHooks(
        idea: String,
        context: UserContext,
        config: LlmConfig,
        onDelta: (String) -> Unit = {},
    ): WorkflowOutput {
        val user = hooksUserPrompt(idea)
        val reply = send(prompts.hooksSystemPrompt(context), user, config, onDelta)
        return appendNote(ResultParser.parse(reply.text), reply.note)
    }

    /** Step 4 of li-post, using the hook the user picked. */
    suspend fun writePost(
        idea: String,
        hookLabel: String,
        hookLine: String,
        context: UserContext,
        config: LlmConfig,
        onDelta: (String) -> Unit = {},
    ): WorkflowOutput {
        val user = writePostUserPrompt(idea, hookLabel, hookLine)
        val reply = send(prompts.writePostSystemPrompt(context), user, config, onDelta)
        return appendNote(humanizeDrafts(ResultParser.parse(reply.text)), reply.note)
    }

    /** The HUMAN workflow: local clean and score, no network. */
    fun runLocalHumanizer(text: String): WorkflowOutput {
        if (text.isBlank()) return WorkflowOutput()
        val cleaned = humanize(text)
        return WorkflowOutput(
            summary = "",
            blocks = listOf(
                ResultBlock(
                    label = "",
                    body = text.trim(),
                    draft = true,
                    humanized = cleaned,
                ),
            ),
        )
    }

    /**
     * The repo's voice trick: fill voice-template.md from three posts the user wrote.
     * The result is saved as voice.md and read by every workflow.
     */
    suspend fun generateVoiceFile(
        posts: List<String>,
        context: UserContext,
        config: LlmConfig,
        onDelta: (String) -> Unit = {},
    ): String {
        val template = RepoAssets.voiceTemplate()
        val system = """
            You fill in the LinkedIn voice file used by the li-* skills from github.com/pedrambuilds/linkedin-agent-skill.
            Use only what the user's own posts show. Never invent beliefs, clients, numbers or results.
            Return the filled markdown only: no code fences, no commentary.
            Keep the template's headings. Fill "My posts" with the user's posts.
            Add one short section called "## Notes for the skills" with 3 to 6 concrete writing rules you can see in these posts.
            The user's profile headline: ${context.headline}
            The user's current position: ${context.position}
            The voice file must be written in the same language as the user's posts.

            Template:
            $template
        """.trimIndent()
        val user = posts.mapIndexed { index, post -> "POST ${index + 1}\n$post" }.joinToString("\n\n")
        val raw = send(system, user, config, onDelta).text
        var cleaned = raw.trim()
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.substringAfter('\n', cleaned)
            if (cleaned.endsWith("```")) cleaned = cleaned.dropLast(3).trim()
        }
        return cleaned
    }

    private data class SendResult(val text: String, val note: String = "")

    /**
     * One place for every prompt. With token saving on, [TokenSaver] removes extra spaces,
     * hidden characters and exact repeats on the phone before the request leaves it.
     * When a keyless provider answers "rate limited", the other keyless presets are tried.
     */
    private suspend fun send(
        system: String,
        user: String,
        config: LlmConfig,
        onDelta: (String) -> Unit,
    ): SendResult {
        val (sys, usr) = if (config.saveTokens) {
            TokenSaver.compress(system).text to TokenSaver.compress(user).text
        } else {
            system to user
        }
        val first = runCatching { llm.completeStream(sys, usr, config, onDelta) }
        first.getOrNull()?.let { return SendResult(it) }
        val error = first.exceptionOrNull() ?: LlmException.Network
        if (error !is LlmException.RateLimited) throw error
        val currentName = LlmPresets.keylessName(config.baseUrl) ?: throw error
        var lastError: Throwable = error
        for (preset in LlmPresets.keylessFallbacks(config.baseUrl)) {
            val fallbackConfig = config.copy(
                baseUrl = preset.baseUrl,
                model = preset.model,
                apiKey = "",
                requiresKey = false,
            )
            val result = runCatching { llm.completeStream(sys, usr, fallbackConfig, onDelta) }
            if (result.isSuccess) {
                return SendResult(
                    text = result.getOrThrow(),
                    note = fallbackNote(currentName, preset.name),
                )
            }
            lastError = result.exceptionOrNull() ?: lastError
        }
        throw lastError
    }

    /** Rough token count for the prompts of [run], used for the large-prompt warning. */
    fun estimateRunTokens(
        workflow: WorkflowId,
        inputs: Map<String, String>,
        context: UserContext,
        saveTokens: Boolean,
    ): Int {
        if (workflow.local) return 0
        val system: String
        val user: String
        if (workflow.postPipeline) {
            system = prompts.hooksSystemPrompt(context)
            user = hooksUserPrompt(inputs["idea"].orEmpty())
        } else {
            system = prompts.systemPrompt(workflow, context)
            user = prompts.userPrompt(labelInputs(workflow, inputs))
        }
        return estimateTokens(system, user, saveTokens)
    }

    /** Rough token count for the step 4 post prompt, used for the large-prompt warning. */
    fun estimatePostTokens(
        idea: String,
        hookLabel: String,
        hookLine: String,
        context: UserContext,
        saveTokens: Boolean,
    ): Int = estimateTokens(
        prompts.writePostSystemPrompt(context),
        writePostUserPrompt(idea, hookLabel, hookLine),
        saveTokens,
    )

    private fun estimateTokens(system: String, user: String, saveTokens: Boolean): Int {
        val sys = if (saveTokens) TokenSaver.compress(system).text else system
        val usr = if (saveTokens) TokenSaver.compress(user).text else user
        // Small allowance for the message wrapper.
        return TokenSaver.estimateTokens(sys) + TokenSaver.estimateTokens(usr) + 32
    }

    private fun hooksUserPrompt(idea: String): String = prompts.userPrompt(
        mapOf("The idea and the true thing behind it" to idea),
        mapOf(
            "Reminder" to "If the idea is only a topic, say what is missing in the footer and ask one question. Do not invent the event, number or opinion.",
        ),
    )

    private fun writePostUserPrompt(idea: String, hookLabel: String, hookLine: String): String = prompts.userPrompt(
        mapOf("The idea and the true thing behind it" to idea),
        mapOf(
            "The hook the user picked" to "$hookLabel: $hookLine",
            "Reminder" to "Use only the user's real detail. If a number is missing, write [your number] and name it in the footer.",
        ),
    )

    private fun appendNote(output: WorkflowOutput, note: String): WorkflowOutput {
        if (note.isBlank()) return output
        val footer = listOf(output.footer.trim(), note).filter { it.isNotBlank() }.joinToString("\n")
        return output.copy(footer = footer)
    }

    /** Also used by the "test connection" button in Settings. */
    suspend fun testConnection(config: LlmConfig): String {
        val raw = llm.complete(
            system = "You are a connection test. Reply with the single word OK.",
            user = "Reply with OK.",
            config = config.copy(maxTokens = 20, temperature = 0.0),
        )
        return raw.trim()
    }

    /** Re-applies the local humanizer to drafts loaded from a saved draft. */
    fun restoreDrafts(output: WorkflowOutput): WorkflowOutput = humanizeDrafts(output)

    private fun humanizeDrafts(output: WorkflowOutput): WorkflowOutput = output.copy(
        blocks = output.blocks.map { block ->
            if (!block.draft) block else block.copy(humanized = humanize(block.body))
        },
    )

    private fun humanize(text: String): HumanizedDraft {
        val (cleaned, report) = Humanizer.clean(text)
        val finalText = cleaned.ifBlank { text.trim() }
        return HumanizedDraft(
            cleaned = finalText,
            report = report,
            before = Humanizer.score(text),
            after = Humanizer.score(finalText),
        )
    }

    private fun labelInputs(workflow: WorkflowId, inputs: Map<String, String>): Map<String, String> =
        workflow.fields.mapNotNull { field ->
            val value = inputs[field.key].orEmpty().trim()
            if (value.isEmpty()) null else field.promptLabel to value
        }.toMap()
}
