package app.linkedinagent.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.linkedinagent.data.SettingsRepository

/** Puts the weekly reminder back after the phone starts. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        if (SettingsRepository.readWeeklyReminder(context)) ReminderScheduler.schedule(context)
    }
}
