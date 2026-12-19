package app.linkedinagent.workflow

/**
 * Builds the prompts for the repo's skills. Nothing is invented here: the system prompt
 * carries the skill's own SKILL.md text, the hook formulas or the profile rubric it refers to,
 * and the humanizer rules. The user's headline and current position are added to every call.
 */
class PromptBuilder(private val catalog: RepoCatalog = RepoCatalog()) {

    fun systemPrompt(
        workflow: WorkflowId,
        context: UserContext,
        extraInstruction: String = "",
    ): String = buildString {
        appendLine("You are running the LinkedIn agent skill \"/${workflow.skillDir}\" from github.com/pedrambuilds/linkedin-agent-skill.")
        appendLine("Follow the skill instructions below as the source of truth. Do not add features the skill does not describe.")
        appendLine()
        appendLine("## Skill instructions (${workflow.skillDir}/SKILL.md)")
        appendLine(workflow.skillMarkdown.trim())
        appendLine()

        if (workflow.usesHooks) {
            appendLine("## Hook formulas (hooks.json)")
            appendLine("Pick hooks by the idea, never by habit. Use a different formula each time.")
            appendLine(catalog.hookReference())
            appendLine()
        }
        if (workflow.usesRubric) {
            appendLine("## Profile score rubric (rubric.json, ${catalog.rubricTotal} points)")
            appendLine(catalog.rubricReference())
            appendLine()
        }

        appendLine("## The humanizer's rules (the app runs the humanizer on every draft after you write it)")
        appendLine("Do not use em dashes. Do not use curly quotes or hidden characters. Avoid the stock words and filler this skill lists.")
        appendLine("The app cleans and scores drafts on five checks: burstiness, specificity, slop density, fingerprint and voice.")
        appendLine("Hide nothing from the user: if a number is missing, write [your number].")
        appendLine()

        appendLine("## The user's professional context")
        appendLine("Name: ${context.name.ifBlank { "(not given)" }}")
        appendLine("Profile headline: ${context.headline.ifBlank { "(not given)" }}")
        appendLine("Current position: ${context.position.ifBlank { "(not given)" }}")
        appendLine("Write in this language: ${context.contentLanguage}.")
        appendLine("This context shapes tone, topics, targeting and wording in every output. Use it. Never invent experience, clients, numbers, quotes or results.")
        appendLine()

        if (context.voiceMarkdown.isNotBlank()) {
            appendLine("## The user's voice file (voice.md)")
            appendLine(context.voiceMarkdown.trim())
            appendLine()
        } else {
            appendLine("## Voice file")
            appendLine("The user has not built a voice file yet. Write plainly and professionally. Do not comment on the missing file.")
            appendLine()
        }

        if (context.recentLog.isNotBlank()) {
            appendLine("## Recent post log (log.md)")
            appendLine(context.recentLog.trim())
            appendLine("Do not repeat these posts or their hooks within two weeks.")
            appendLine()
        }

        if (extraInstruction.isNotBlank()) {
            appendLine("## Extra instruction for this call")
            appendLine(extraInstruction.trim())
            appendLine()
        }

        appendLine(OUTPUT_CONTRACT)
    }

    fun userPrompt(inputs: Map<String, String>, extra: Map<String, String> = emptyMap()): String = buildString {
        appendLine("## The user's input")
        for ((label, value) in inputs) {
            if (value.isBlank()) continue
            appendLine("### $label")
            appendLine(value.trim())
            appendLine()
        }
        if (extra.isNotEmpty()) {
            appendLine("## More context")
            for ((label, value) in extra) {
                if (value.isBlank()) continue
                appendLine("### $label")
                appendLine(value.trim())
                appendLine()
            }
        }
    }

    /** Step 3 of li-post: three hooks, no full post yet. */
    fun hooksSystemPrompt(context: UserContext): String = systemPrompt(
        workflow = WorkflowId.POST,
        context = context,
        extraInstruction = "Do only step 3 of the skill in this call. Choose three different hook formulas that fit the idea and write each as a finished first line. Do not write the post. " +
            "Return one block per hook: label is \"#<number> <formula name>\", body is the finished first line, draft is false. " +
            "Set summary to \"HOOKS\". Put the one-sentence recommendation in footer.",
    )

    /** Step 4 of li-post, with the hook the user picked. */
    fun writePostSystemPrompt(context: UserContext): String = systemPrompt(
        workflow = WorkflowId.POST,
        context = context,
        extraInstruction = "The user picked one hook. Do step 4 of the skill now: write the full post on that hook. Return one draft block: label is the hook number and name, title is empty, body is the post. " +
            "Follow steps 4 exactly: first line works alone, short paragraphs, one idea, 800 to 1300 characters, no links in the body, three hashtags at most, end on one question or one action. " +
            "Step 5 is done by the app's humanizer after your answer, so do not mention it in the post.",
    )

    companion object {
        val OUTPUT_CONTRACT = """
            ## Output format (required)
            Return only a JSON object. No markdown fences, no text before or after it.
            {
              "summary": "one short line shown above the blocks, e.g. counts or the score",
              "blocks": [
                {
                  "label": "1 to 4 words, e.g. LEAD, QUESTION, \"#17 Time Anchor\", Headline",
                  "title": "optional short title",
                  "body": "plain text, ready to copy, no markdown",
                  "draft": true
                }
              ],
              "footer": "optional closing line"
            }
            Rules for the JSON:
            - draft is true only for text the user will paste into LinkedIn, comment or send. The app humanizes draft blocks.
            - draft is false for analysis, score tables, counts, sort summaries and notes.
            - Every block body must stand on its own. Do not use markdown headings, bullets with *, or code fences.
            - Respect LinkedIn limits that apply: post 800 to 1300 characters, connection note under 200 characters, headline up to 220, about under 1500.
            - Never make up a number, client, result or quote. Write [your number] and name it in footer.
            - No em dashes, no stock AI words, no hidden or zero-width characters.
            - Match the skill's own output order, labels and rules. The summary line must contain the counts or scores the skill asks for.
        """.trimIndent()
    }
}
