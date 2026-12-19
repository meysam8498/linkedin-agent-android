package app.linkedinagent.workflow

import app.linkedinagent.core.Humanizer
import app.linkedinagent.core.RepoAssets
import app.linkedinagent.core.TokenSaver
import app.linkedinagent.net.LlmClient
import app.linkedinagent.net.LlmConfig

/**
 * Runs the repo's workflow. LLM calls are isolated behind [LlmClient]; the humanizer always
 * runs on the device, on every draft, before the user sees it.
 */
class WorkflowEngine(
    private val llm: LlmClient,
    private val prompts: PromptBuilder = PromptBuilder(),
) {

    suspend fun run(
        workflow: WorkflowId,
        inputs: Map<String, String>,
        context: UserContext,
        config: LlmConfig,
        extra: Map<String, String> = emptyMap(),
    ): WorkflowOutput {
        if (workflow.local) return runLocalHumanizer(inputs["text"].orEmpty())
        if (workflow.postPipeline) {
            return runHooks(inputs["idea"].orEmpty(), context, config)
        }
        val userPrompt = prompts.userPrompt(labelInputs(workflow, inputs), extra)
        val raw = send(prompts.systemPrompt(workflow, context), userPrompt, config)
        return humanizeDrafts(ResultParser.parse(raw))
    }

    /** Step 3 of li-post: three hooks from the 21 formulas. */
    suspend fun runHooks(idea: String, context: UserContext, config: LlmConfig): WorkflowOutput {
        val user = prompts.userPrompt(
            mapOf("The idea and the true thing behind it" to idea),
            mapOf(
                "Reminder" to "If the idea is only a topic, say what is missing in the footer and ask one question. Do not invent the event, number or opinion.",
            ),
        )
        val raw = send(prompts.hooksSystemPrompt(context), user, config)
        return ResultParser.parse(raw)
    }

    /** Step 4 of li-post, using the hook the user picked. */
    suspend fun writePost(
        idea: String,
        hookLabel: String,
        hookLine: String,
        context: UserContext,
        config: LlmConfig,
    ): WorkflowOutput {
        val user = prompts.userPrompt(
            mapOf("The idea and the true thing behind it" to idea),
            mapOf(
                "The hook the user picked" to "$hookLabel: $hookLine",
                "Reminder" to "Use only the user's real detail. If a number is missing, write [your number] and name it in the footer.",
            ),
        )
        val raw = send(prompts.writePostSystemPrompt(context), user, config)
        return humanizeDrafts(ResultParser.parse(raw))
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
        val raw = send(system, user, config)
        var cleaned = raw.trim()
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.substringAfter('\n', cleaned)
            if (cleaned.endsWith("```")) cleaned = cleaned.dropLast(3).trim()
        }
        return cleaned
    }

    /**
     * One place for every prompt. With token saving on, [TokenSaver] removes extra spaces,
     * hidden characters and exact repeats on the phone before the request leaves it.
     */
    private suspend fun send(system: String, user: String, config: LlmConfig): String {
        if (!config.saveTokens) return llm.complete(system, user, config)
        return llm.complete(
            TokenSaver.compress(system).text,
            TokenSaver.compress(user).text,
            config,
        )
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
