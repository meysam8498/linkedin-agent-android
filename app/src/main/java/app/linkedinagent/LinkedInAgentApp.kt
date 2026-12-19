package app.linkedinagent

import android.app.Application

class LinkedInAgentApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
