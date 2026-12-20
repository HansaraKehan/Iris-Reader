package com.pagewise.reader.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** SharedPreferences wrapper whose properties are Compose state, so the UI reacts to changes. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("pagewise", Context.MODE_PRIVATE)

    private inner class P<T : Any>(val key: String, val def: T) : ReadWriteProperty<Any?, T> {
        private val st = mutableStateOf(read())

        @Suppress("UNCHECKED_CAST")
        private fun read(): T = when (def) {
            is String -> sp.getString(key, def) as T
            is Int -> sp.getInt(key, def) as T
            is Boolean -> sp.getBoolean(key, def) as T
            is Float -> sp.getFloat(key, def) as T
            else -> def
        }

        override fun getValue(thisRef: Any?, property: KProperty<*>): T = st.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            st.value = value
            sp.edit().apply {
                when (value) {
                    is String -> putString(key, value)
                    is Int -> putInt(key, value)
                    is Boolean -> putBoolean(key, value)
                    is Float -> putFloat(key, value)
                }
            }.apply()
        }
    }

    private fun <T : Any> p(key: String, def: T) = P(key, def)

    fun all(): Map<String, Any?> = sp.all
    /** Writes backed-up settings to storage. They take effect the next time the app starts. */
    fun restore(o: org.json.JSONObject) {
        val e = sp.edit()
        o.keys().forEach { k ->
            if (k == "backupTree") return@forEach
            val d = o.optJSONObject(k) ?: return@forEach
            when (d.optString("t")) {
                "s" -> e.putString(k, d.getString("v")); "b" -> e.putBoolean(k, d.getBoolean("v"))
                "i" -> e.putInt(k, d.getInt("v")); "f" -> e.putFloat(k, d.getDouble("v").toFloat()); "l" -> e.putLong(k, d.getLong("v"))
            }
        }
        e.apply()
    }
    var backupTree: String by p("backupTree", "")      // folder chosen for the hidden backup file
    var backupTime: Long get() = sp.getLong("backupTime", 0L); set(v) { sp.edit().putLong("backupTime", v).apply() }

    // App look
    var accent: String by p("accent", "teal")         // see ACCENTS in ui/Theme.kt
    var themeMode: String by p("themeMode", "system") // system | light | dark

    // Reading
    var theme: String by p("theme", "auto")           // auto light sepia dark oled amber night charcoal
    var font: String by p("font", "serif")            // serif sans mono system
    var fontSize: Int by p("fontSize", 100)           // percent
    var lineHeight: Float by p("lineHeight", 1.5f)
    var margin: Int by p("margin", 22)                // dp side margin
    var texture: String by p("texture", "paper")      // none paper linen parchment tex:<file>
    var textureStrength: Float by p("texStrength", 0.5f)
    var pagedMode: Boolean by p("paged", true)        // default: one column, page flipping
    var brightness: Float by p("brightness", -1f)     // -1 = system
    var keepScreenOn: Boolean by p("keepOn", true)
    var showFooter: Boolean by p("footer", true)
    var tapZones: Boolean by p("tapZones", true)
    var justify: Boolean by p("justify", true)
    var pageAnim: String by p("pageAnim", "curl")     // curl slide cover fade none
    var pageAnimMs: Int by p("pageAnimMs", 320)
    var pinchZoom: Boolean by p("pinchZoom", true)
    var holdAction: String by p("holdAction", "dictionary") // dictionary | menu
    var dim: Float by p("dim", 0f)
    var volumeKeys: Boolean by p("volumeKeys", true)
    var pdfOriginal: Boolean by p("pdfOriginal", false) // false = reflow text pages, true = original page images

    // Dictionary
    var lookupMode: String by p("lookupMode", "builtin") // builtin | external
    var dictA: String by p("dictA", "")
    var dictB: String by p("dictB", "")
    var extAppA: String by p("extA", "")
    var extAppB: String by p("extB", "")
    var panelHeightPct: Int by p("panelPct", 42)
    var popupWidthPct: Int by p("popupWidth", 96)
    var popupScale: Int by p("popupScale", 100)        // percent text zoom, set by pinching the popup
    var popupTheme: String by p("popupTheme", "reader") // reader | auto | light | dark | sepia | black
    var popupContrast: Int by p("popupContrast", 60)   // 0..100, how far text is pushed toward black/white
    var popupBg: String by p("popupBg", "default")      // default | white | cream | mist | graphite | black

    // Goals / pet / notifications
    var dailyGoalMin: Int by p("goalMin", 20)
    var pet: String by p("pet", "cat")
    var notifEnabled: Boolean by p("notif", false)
    var notifHours: Int by p("notifHours", 3)
    var notifCursor: Int by p("notifCursor", 0)
    var widgetFontSp: Int by p("widgetFont", 13)

    fun getString(key: String, def: String = ""): String = sp.getString(key, def) ?: def
}
