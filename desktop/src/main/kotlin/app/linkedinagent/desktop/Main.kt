package app.linkedinagent.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() {
    val container = DesktopContainer()
    application {
        val windowState = rememberWindowState(size = DpSize(1180.dp, 880.dp))
        Window(
            onCloseRequest = ::exitApplication,
            title = "LinkedIn Agent",
            state = windowState,
        ) {
            DesktopApp(container)
        }
    }
}
