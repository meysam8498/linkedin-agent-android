package app.linkedinagent.desktop

import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/** Small desktop platform helpers: clipboard, browser and file dialogs. */
object Platform {
    fun copyToClipboard(text: String): Boolean = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }.isSuccess

    fun openInBrowser(url: String): Boolean = runCatching {
        if (!Desktop.isDesktopSupported()) return false
        val desktop = Desktop.getDesktop()
        if (!desktop.isSupported(Desktop.Action.BROWSE)) return false
        desktop.browse(URI(url))
        true
    }.getOrDefault(false)

    private fun onSwingThread(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) block() else SwingUtilities.invokeAndWait(block)
    }

    /** Shows a save dialog on the Swing thread. Null when the user cancels. */
    fun saveTextFile(defaultName: String, content: String): File? {
        var result: File? = null
        var failure: Throwable? = null
        onSwingThread {
            runCatching {
                val chooser = JFileChooser().apply {
                    dialogTitle = "Save"
                    selectedFile = File(defaultName)
                }
                if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return@runCatching
                val file = chooser.selectedFile ?: return@runCatching
                file.writeText(content)
                result = file
            }.onFailure { failure = it }
        }
        failure?.let { throw it }
        return result
    }

    /** Shows a save dialog and writes raw bytes, for example a PDF. Null when the user cancels. */
    fun saveBytesFile(defaultName: String, bytes: ByteArray): File? {
        var result: File? = null
        var failure: Throwable? = null
        onSwingThread {
            runCatching {
                val chooser = JFileChooser().apply {
                    dialogTitle = "Save"
                    selectedFile = File(defaultName)
                }
                if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return@runCatching
                val file = chooser.selectedFile ?: return@runCatching
                file.writeBytes(bytes)
                result = file
            }.onFailure { failure = it }
        }
        failure?.let { throw it }
        return result
    }

    /** Shows an open dialog and returns the file name and text. Null when the user cancels. */
    fun openTextFile(): Pair<String, String>? {
        var result: Pair<String, String>? = null
        var failure: Throwable? = null
        onSwingThread {
            runCatching {
                val chooser = JFileChooser()
                if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return@runCatching
                val file = chooser.selectedFile ?: return@runCatching
                result = file.name to file.readText()
            }.onFailure { failure = it }
        }
        failure?.let { throw it }
        return result
    }
}
