package app.linkedinagent

import android.app.Application

class LinkedInAgentApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        app.linkedinagent.core.CrashReporter.install(this)
    }
}
