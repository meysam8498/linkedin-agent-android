package app.linkedinagent.workflow

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/**
 * Turns the weekly plan text into calendar events you can add to your own calendar.
 * It reads the day and time lines from the plan (for example "TUE 8:00 RESULT #17 Time Anchor").
 * Nothing is sent anywhere and nothing is posted to LinkedIn.
 */
object PlanCalendar {

    data class PlanEvent(
        val dayIndex: Int,
        val start: String,
        val minutes: Int,
        val summary: String,
        val description: String,
    )

    private val DAY = Regex(
        """^\s*(MON(?:DAY)?|TUE(?:SDAY)?|WED(?:NESDAY)?|THU(?:RSDAY)?|FRI(?:DAY)?|SAT(?:URDAY)?|SUN(?:DAY)?)\b[:\-\u2013\u2014]?\s*(.*)$""",
        RegexOption.IGNORE_CASE,
    )
    private val TIME = Regex("""\b(\d{1,2}):(\d{2})\b""")
    private val KIND = Regex("""^([A-Z][A-Z-]{2,})\b""")

    private val DAY_ORDER = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

    /** Parses every day line from the blocks. Falls back to the summary and raw text. */
    fun events(output: WorkflowOutput, author: String = ""): List<PlanEvent> {
        val lines = output.blocks.flatMap { it.displayBody.lineSequence().toList() }
            .ifEmpty { (output.summary + "\n" + output.raw).lineSequence().toList() }
        return parseLines(lines, author)
    }

    fun parseLines(lines: List<String>, author: String = ""): List<PlanEvent> {
        val events = mutableListOf<PlanEvent>()
        for (rawLine in lines) {
            val match = DAY.matchEntire(rawLine.trim()) ?: continue
            val day = DAY_ORDER.indexOf(match.groupValues[1].take(3).uppercase())
            if (day < 0) continue
            var rest = match.groupValues[2].trim()
            if (rest.isEmpty()) continue
            val timeMatch = TIME.find(rest)
            var start = "08:00"
            if (timeMatch != null) {
                val hour = timeMatch.groupValues[1].toIntOrNull() ?: 8
                val minute = timeMatch.groupValues[2].toIntOrNull() ?: 0
                if (hour in 0..23 && minute in 0..59) {
                    start = "%02d:%02d".format(hour, minute)
                    rest = rest.removeRange(timeMatch.range).trim()
                }
            }
            val isCommentRound = rest.contains("comment", ignoreCase = true)
            val kind = if (isCommentRound) null else KIND.find(rest)?.groupValues?.get(1)
            val summary = when {
                isCommentRound -> "LinkedIn comment round"
                kind != null -> "LinkedIn post: $kind"
                else -> "LinkedIn post"
            }
            val minutes = when {
                isCommentRound -> 20
                kind != null || timeMatch != null -> 45
                else -> 45
            }
            val description = buildString {
                append(rawLine.trim())
                if (author.isNotBlank()) {
                    append("\n")
                    append("Plan for ")
                    append(author)
                }
            }
            events += PlanEvent(day, start, minutes, summary, description)
        }
        return events
    }

    /** Monday of the week to plan for: today when today is Monday, otherwise the next Monday. */
    fun weekStart(today: LocalDate): LocalDate =
        if (today.dayOfWeek == DayOfWeek.MONDAY) today else today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))

    /** Builds an iCalendar (.ics) file with one event per plan line. Empty when no day line is found. */
    fun ics(
        output: WorkflowOutput,
        author: String = "",
        weekStart: LocalDate = weekStart(LocalDate.now()),
        now: Instant = Instant.now(),
    ): String {
        val events = events(output, author)
        if (events.isEmpty()) return ""
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC)
            .format(now)
        return buildString {
            appendLine("BEGIN:VCALENDAR")
            appendLine("VERSION:2.0")
            appendLine("PRODID:-//LinkedIn Agent//Weekly Plan//EN")
            appendLine("CALSCALE:GREGORIAN")
            appendLine("METHOD:PUBLISH")
            events.forEachIndexed { index, event ->
                val date = weekStart.plusDays(event.dayIndex.toLong())
                val dateText = date.format(DateTimeFormatter.BASIC_ISO_DATE)
                val startTime = LocalTime.parse(event.start)
                val end = startTime.plusMinutes(event.minutes.toLong())
                val startText = dateText + "T" + startTime.format(DateTimeFormatter.ofPattern("HHmmss"))
                val endText = date.format(DateTimeFormatter.BASIC_ISO_DATE) + "T" + end.format(DateTimeFormatter.ofPattern("HHmmss"))
                appendLine("BEGIN:VEVENT")
                appendLine("UID:linkedin-plan-$dateText-$index@linkedin-agent")
                appendLine("DTSTAMP:$stamp")
                appendLine("DTSTART:$startText")
                appendLine("DTEND:$endText")
                appendLine("SUMMARY:" + escape(event.summary))
                appendLine("DESCRIPTION:" + escape(event.description))
                appendLine("END:VEVENT")
            }
            appendLine("END:VCALENDAR")
        }.replace("\r\n", "\n").replace("\n", "\r\n")
    }

    private fun escape(text: String): String = text
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace("\r", "\\n")
}
