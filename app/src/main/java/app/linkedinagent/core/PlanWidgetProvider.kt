package app.linkedinagent.core

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.linkedinagent.R
import app.linkedinagent.data.DraftRepository
import app.linkedinagent.data.SettingsRepository
import app.linkedinagent.ui.LocaleHelper
import app.linkedinagent.ui.MainActivity
import app.linkedinagent.workflow.WorkflowId

/** Home-screen widget with a short preview of the last weekly plan. Tap opens the app. */
class PlanWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) update(context, appWidgetManager, id)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PlanWidgetProvider::class.java))
            for (id in ids) update(context, manager, id)
        }

        private fun update(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val language = SettingsRepository.readLanguage(context)
            val localized = LocaleHelper.localized(context, language)
            val draft = DraftRepository(context).load(WorkflowId.PLAN)
            val output = draft?.output
            val preview = buildString {
                output?.summary?.takeIf { it.isNotBlank() }?.let { appendLine(it.trim().take(120)) }
                val block = output?.blocks?.firstOrNull()
                val body = block?.body?.trim().orEmpty()
                if (body.isNotBlank()) append(body.take(260))
            }.trim()
            val views = RemoteViews(context.packageName, R.layout.widget_plan)
            views.setTextViewText(R.id.widget_title, localized.getString(R.string.widget_title))
            views.setTextViewText(
                R.id.widget_body,
                preview.ifBlank { localized.getString(R.string.widget_empty) },
            )
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            views.setOnClickPendingIntent(R.id.widget_body, open)
            manager.updateAppWidget(widgetId, views)
        }
    }
}
