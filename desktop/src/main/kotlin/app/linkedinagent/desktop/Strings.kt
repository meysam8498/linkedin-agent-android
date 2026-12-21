package app.linkedinagent.desktop

import androidx.compose.runtime.staticCompositionLocalOf
import app.linkedinagent.R
import org.w3c.dom.Element
import java.io.InputStream
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Reads the Android string files directly, so all five languages stay in one place. */
class Strings(language: String) {

    private val values: Map<String, String> = load(language)

    /** Raw value for a key, or null when the key does not exist. */
    fun raw(key: String): String? = values[key]

    fun t(id: Int): String = values[R.names[id] ?: ""] ?: (R.names[id] ?: "")

    fun f(key: String, vararg args: Any): String = format(values[key] ?: key, args)

    fun f(id: Int, vararg args: Any): String = format(t(id), args)

    private fun format(pattern: String, args: Array<out Any>): String {
        if (args.isEmpty()) return pattern.replace("%%", "%")
        return runCatching { String.format(Locale.ROOT, pattern, *args) }.getOrDefault(pattern)
    }

    companion object {
        val LANGUAGES = listOf("en", "fa", "es", "ar", "fr")

        fun english(): Strings = Strings("en")

        private fun load(language: String): Map<String, String> {
            val base = parse("values/strings.xml")
            if (language == "en" || language !in LANGUAGES) return base
            return base + parse("values-$language/strings.xml")
        }

        private fun parse(path: String): Map<String, String> {
            val stream: InputStream = Strings::class.java.classLoader?.getResourceAsStream(path)
                ?: return emptyMap()
            val factory = DocumentBuilderFactory.newInstance().apply {
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            val document = stream.use { factory.newDocumentBuilder().parse(it) }
            val nodes = document.getElementsByTagName("string")
            val out = mutableMapOf<String, String>()
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as? Element ?: continue
                val name = element.getAttribute("name")
                if (name.isNotBlank()) out[name] = unescape(element.textContent.orEmpty())
            }
            return out
        }

        /** Android escapes apostrophes and quotes in XML. Undo that for display. */
        private fun unescape(text: String): String = text
            .replace("\\n", "\n")
            .replace("\\'", "'")
            .replace("\\\"", "\"")
    }
}

val LocalStrings = staticCompositionLocalOf { Strings.english() }
