package app.linkedinagent.workflow

import androidx.annotation.StringRes
import app.linkedinagent.R

/**
 * One input field of a workflow. [promptLabel] is always English because it is sent to the model;
 * [labelRes] and [hintRes] are the localized UI strings.
 */
data class InputField(
    val key: String,
    @StringRes val labelRes: Int,
    @StringRes val hintRes: Int? = null,
    val promptLabel: String,
    val required: Boolean = true,
    val lines: Int = 5,
)

/**
 * The eleven skills of github.com/pedrambuilds/linkedin-agent-skill.
 *
 * HUMAN is local: it runs the humanizer on the phone and sends nothing anywhere.
 * POST uses two LLM calls, matching the repo's workflow: three hooks first, then one post.
 * canLog is true where the repo writes to log.md after the user approves a draft.
 */
enum class WorkflowId(
    val skillDir: String?,
    @StringRes val nameRes: Int,
    @StringRes val descRes: Int,
    val fields: List<InputField>,
    val local: Boolean = false,
    val postPipeline: Boolean = false,
    val canLog: Boolean = false,
    val usesHooks: Boolean = false,
    val usesRubric: Boolean = false,
) {
    POST(
        skillDir = "li-post",
        nameRes = R.string.wf_post_name,
        descRes = R.string.wf_post_desc,
        fields = listOf(
            InputField("idea", R.string.f_post_idea, R.string.f_post_idea_hint, "The idea and the true thing behind it", lines = 6),
        ),
        postPipeline = true,
        canLog = true,
        usesHooks = true,
    ),
    COMMENT(
        skillDir = "li-comment",
        nameRes = R.string.wf_comment_name,
        descRes = R.string.wf_comment_desc,
        fields = listOf(
            InputField("post", R.string.f_comment_post, null, "The other person's post text", lines = 8),
            InputField("author", R.string.f_comment_author, null, "The author's name and role", required = false, lines = 2),
        ),
    ),
    REPLY(
        skillDir = "li-reply",
        nameRes = R.string.wf_reply_name,
        descRes = R.string.wf_reply_desc,
        fields = listOf(
            InputField("comments", R.string.f_reply_comments, null, "The comments on the user's post, with names and roles", lines = 10),
            InputField("post", R.string.f_reply_post, null, "The user's post text", required = false, lines = 4),
        ),
    ),
    PROFILE(
        skillDir = "li-profile",
        nameRes = R.string.wf_profile_name,
        descRes = R.string.wf_profile_desc,
        fields = listOf(
            InputField("headline", R.string.f_profile_headline, null, "Current profile headline", lines = 2),
            InputField("about", R.string.f_profile_about, null, "Current about section", lines = 8),
            InputField("current_role", R.string.f_profile_current_role, null, "Current role entry: title, company, listed duties", lines = 5),
            InputField("previous_role", R.string.f_profile_previous_role, null, "Previous role entry", required = false, lines = 4),
            InputField("extras", R.string.f_profile_extras, null, "Banner, featured section and recommendations", required = false, lines = 3),
        ),
        usesRubric = true,
    ),
    PLAN(
        skillDir = "li-plan",
        nameRes = R.string.wf_plan_name,
        descRes = R.string.wf_plan_desc,
        fields = listOf(
            InputField("offer", R.string.f_plan_offer, null, "What the user sells and to whom", lines = 3),
            InputField("topics", R.string.f_plan_topics, null, "The three or four topics the user wants to be known for", lines = 3),
            InputField("events", R.string.f_plan_events, null, "What happened this week: real events, numbers, mistakes", lines = 6),
            InputField("people", R.string.f_plan_people, null, "People and companies the user wants noticing them", required = false, lines = 5),
        ),
        usesHooks = true,
    ),
    HUMAN(
        skillDir = "li-human",
        nameRes = R.string.wf_human_name,
        descRes = R.string.wf_human_desc,
        fields = listOf(
            InputField("text", R.string.f_human_text, null, "The text to clean and score", lines = 12),
        ),
        local = true,
    ),
    CAROUSEL(
        skillDir = "li-carousel",
        nameRes = R.string.wf_carousel_name,
        descRes = R.string.wf_carousel_desc,
        fields = listOf(
            InputField("idea", R.string.f_carousel_idea, null, "The idea or the steps, in order", lines = 8),
            InputField("audience", R.string.f_carousel_audience, null, "Who the carousel is for", required = false, lines = 2),
        ),
        canLog = true,
    ),
    REPURPOSE(
        skillDir = "li-repurpose",
        nameRes = R.string.wf_repurpose_name,
        descRes = R.string.wf_repurpose_desc,
        fields = listOf(
            InputField("source", R.string.f_repurpose_source, null, "The full source text", lines = 14),
            InputField("kind", R.string.f_repurpose_kind, null, "The source type and length", required = false, lines = 2),
        ),
        usesHooks = true,
        canLog = true,
    ),
    DM(
        skillDir = "li-dm",
        nameRes = R.string.wf_dm_name,
        descRes = R.string.wf_dm_desc,
        fields = listOf(
            InputField("who", R.string.f_dm_who, null, "The person: name, role, company", lines = 2),
            InputField("why", R.string.f_dm_why, null, "The real reason to write today", lines = 3),
            InputField("goal", R.string.f_dm_goal, null, "What the user wants in the end", lines = 2),
        ),
    ),
    INBOX(
        skillDir = "li-inbox",
        nameRes = R.string.wf_inbox_name,
        descRes = R.string.wf_inbox_desc,
        fields = listOf(
            InputField("messages", R.string.f_inbox_messages, null, "The pasted messages, with sender names", lines = 14),
        ),
    ),
    AUDIT(
        skillDir = "li-audit",
        nameRes = R.string.wf_audit_name,
        descRes = R.string.wf_audit_desc,
        fields = listOf(
            InputField("data", R.string.f_audit_data, null, "The posts with impressions, reactions, comments and reposts", lines = 12),
            InputField("followers", R.string.f_audit_followers, null, "The user's follower count", required = false, lines = 2),
        ),
    ),
    ;

    val skillMarkdown: String by lazy { app.linkedinagent.core.RepoAssets.skillMarkdown(skillDir!!) }

    companion object {
        fun fromKey(key: String?): WorkflowId? = entries.firstOrNull { it.name == key }
    }
}
