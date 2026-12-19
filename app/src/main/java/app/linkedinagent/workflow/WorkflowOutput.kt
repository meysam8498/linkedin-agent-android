package app.linkedinagent.workflow

import app.linkedinagent.core.CleanReport
import app.linkedinagent.core.HumanScore

data class HumanizedDraft(
    val cleaned: String,
    val report: CleanReport,
    val before: HumanScore,
    val after: HumanScore,
)

data class ResultBlock(
    val label: String,
    val title: String = "",
    val body: String,
    val draft: Boolean = true,
    val humanized: HumanizedDraft? = null,
) {
    val displayBody: String get() = humanized?.cleaned ?: body
    val characterCount: Int get() = displayBody.length
}

data class WorkflowOutput(
    val summary: String = "",
    val blocks: List<ResultBlock> = emptyList(),
    val footer: String = "",
    val raw: String = "",
)
