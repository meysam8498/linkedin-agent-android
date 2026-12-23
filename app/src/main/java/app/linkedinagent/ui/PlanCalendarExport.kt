package app.linkedinagent.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.linkedinagent.workflow.PlanCalendar
import app.linkedinagent.workflow.WorkflowOutput
import java.io.File

/** Writes the weekly plan as an .ics file and opens the Android share sheet. No network. */
object PlanCalendarExport {

    fun write(context: Context, output: WorkflowOutput, author: String): File? {
        val ics = PlanCalendar.ics(output, author)
        if (ics.isBlank()) return null
        val directory = File(context.cacheDir, "carousel").apply { mkdirs() }
        val file = File(directory, "linkedin-plan.ics")
        file.writeText(ics, Charsets.UTF_8)
        return file
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/calendar"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }
}
