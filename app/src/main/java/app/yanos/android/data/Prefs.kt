package app.yanos.android.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Light, dark or as the system says. */
enum class ThemeMode(val key: String) {
    Light("light"), Dark("dark"), Auto("auto");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Auto
    }
}

/** The accent colours of the web app (acc-* in web/app.css); "" is the YanOS blue to violet. */
enum class Accent(val key: String, val from: Long, val to: Long) {
    Blue("", 0xFF3768FF, 0xFF7B5CFF),
    Sunset("sunset", 0xFFFF6A3D, 0xFFFF3D8B),
    Mint("mint", 0xFF12B886, 0xFF2FB3FF),
    Rose("rose", 0xFFE64980, 0xFFBE4BDB),
    Amber("amber", 0xFFF08C00, 0xFFE8590C);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Blue
    }
}

/** What this phone remembers about how YanOS looks. Kept on the device, as the web app keeps it in the browser. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("yanos", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(ThemeMode.of(sp.getString("theme", null)))
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _accent = MutableStateFlow(Accent.of(sp.getString("accent", null)))
    val accent: StateFlow<Accent> = _accent.asStateFlow()

    var lastUpdateCheck: Long
        get() = sp.getLong("upd_at", 0)
        set(v) = sp.edit().putLong("upd_at", v).apply()

    fun setTheme(t: ThemeMode) {
        _theme.value = t
        sp.edit().putString("theme", t.key).apply()
    }

    fun setAccent(a: Accent) {
        _accent.value = a
        sp.edit().putString("accent", a.key).apply()
    }
}
