package app.linkedinagent.ui

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Wraps the Activity context in the saved language and sets the layout direction. */
object LocaleHelper {

    fun wrap(context: Context, language: String): Context {
        val locale = Locale(language)
        Locale.setDefault(locale)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return context.createConfigurationContext(configuration)
    }

    fun currentLanguage(context: Context): String =
        context.resources.configuration.locales[0].language

    /** A context for UI strings outside Compose, using the saved language without touching the default. */
    fun localized(context: Context, language: String): Context {
        val locale = Locale(language)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return context.createConfigurationContext(configuration)
    }
}
