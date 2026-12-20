package app.linkedinagent

import android.content.SharedPreferences
import app.linkedinagent.data.SecretStore
import app.linkedinagent.data.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class TokenUsageTest {

    private val prefs = FakePrefs()
    private val secrets = FakeSecretStore()
    private val settings = SettingsRepository(prefs, secrets)

    @Test
    fun `addTokens adds to the running total`() {
        assertEquals(0L, settings.settings.value.totalTokensEstimated)

        settings.addTokens(120)
        settings.addTokens(30)

        assertEquals(150L, settings.settings.value.totalTokensEstimated)
    }

    @Test
    fun `addTokens ignores zero and negative counts`() {
        settings.addTokens(50)
        settings.addTokens(0)
        settings.addTokens(-25)

        assertEquals(50L, settings.settings.value.totalTokensEstimated)
    }

    @Test
    fun `resetTokens sets the total to zero`() {
        settings.addTokens(200)

        settings.resetTokens()

        assertEquals(0L, settings.settings.value.totalTokensEstimated)
    }

    @Test
    fun `totalTokensEstimated loads the saved value`() {
        settings.addTokens(75)

        val reloaded = SettingsRepository(prefs, secrets)

        assertEquals(75L, reloaded.settings.value.totalTokensEstimated)
    }

    @Test
    fun `addTokens stores workflow and provider breakdowns`() {
        settings.addTokens(120, workflow = "POST", provider = "Groq")
        settings.addTokens(30, workflow = "COMMENT", provider = "Groq")
        settings.addTokens(50, workflow = "POST", provider = "LLM7")

        val value = settings.settings.value
        assertEquals(mapOf("POST" to 170L, "COMMENT" to 30L), value.tokensByWorkflow)
        assertEquals(mapOf("Groq" to 150L, "LLM7" to 50L), value.tokensByProvider)
    }

    @Test
    fun `resetTokens clears breakdowns`() {
        settings.addTokens(100, workflow = "POST", provider = "Groq")

        settings.resetTokens()

        assertEquals(0L, settings.settings.value.totalTokensEstimated)
        assertEquals(emptyMap<String, Long>(), settings.settings.value.tokensByWorkflow)
        assertEquals(emptyMap<String, Long>(), settings.settings.value.tokensByProvider)
    }

    @Test
    fun `reminder and crash settings reload from saved prefs`() {
        settings.setWeeklyReminder(true)
        settings.setCrashReporting(true, "https://key@example.com/1")

        val reloaded = SettingsRepository(prefs, secrets).settings.value

        assertEquals(true, reloaded.weeklyReminder)
        assertEquals(true, reloaded.crashOptIn)
        assertEquals("https://key@example.com/1", reloaded.crashDsn)
    }

    @Test
    fun `addTokens works again after resetTokens`() {
        settings.addTokens(80)
        settings.resetTokens()

        settings.addTokens(10)

        assertEquals(10L, settings.settings.value.totalTokensEstimated)
    }

    private class FakeSecretStore : SecretStore {
        private val values = mutableMapOf<String, String>()
        override fun put(key: String, value: String) { values[key] = value }
        override fun get(key: String): String? = values[key]
        override fun remove(key: String) { values.remove(key) }
    }

    private class FakePrefs : SharedPreferences {
        private val values = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = values.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = values[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            @Suppress("UNCHECKED_CAST")
            (values[key] as? MutableSet<String>) ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = values.containsKey(key)
        override fun edit(): SharedPreferences.Editor = FakeEditor()
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private inner class FakeEditor : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clear = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor =
                put(key, value)
            override fun putStringSet(key: String?, value: MutableSet<String>?): SharedPreferences.Editor =
                put(key, value)
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = put(key, value)
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = put(key, value)
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = put(key, value)
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = put(key, value)

            private fun put(key: String?, value: Any?): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun remove(key: String?): SharedPreferences.Editor {
                if (key != null) {
                    pending.remove(key)
                    removals.add(key)
                }
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                clear = true
                pending.clear()
                removals.clear()
                return this
            }

            override fun commit(): Boolean {
                if (clear) values.clear()
                removals.forEach { values.remove(it) }
                values.putAll(pending)
                return true
            }

            override fun apply() {
                commit()
            }
        }
    }
}
