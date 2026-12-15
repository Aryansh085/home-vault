package com.example.homevault.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Colour themes. Stored by name. WALLPAPER uses Android 12+ dynamic colour. */
enum class ThemeColor(val label: String) {
    TEAL("Teal"), OCEAN("Ocean"), FOREST("Forest"), TERRACOTTA("Terracotta"), PLUM("Plum"), GRAPHITE("Graphite"), WALLPAPER("Wallpaper"),
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("homevault", Context.MODE_PRIVATE)

    private val _leadDays = MutableStateFlow(sp.getInt(KEY_LEAD, 30))
    /** How many days ahead of a due date the first reminder fires. */
    val leadDays: StateFlow<Int> = _leadDays

    private val _remindersOn = MutableStateFlow(sp.getBoolean(KEY_ON, true))
    val remindersOn: StateFlow<Boolean> = _remindersOn

    private val _themeMode = MutableStateFlow(enumOr(sp.getString(KEY_MODE, null), ThemeMode.SYSTEM))
    val themeMode: StateFlow<ThemeMode> = _themeMode

    private val _themeColor = MutableStateFlow(enumOr(sp.getString(KEY_COLOR, null), ThemeColor.TEAL))
    val themeColor: StateFlow<ThemeColor> = _themeColor

    private val _pureBlack = MutableStateFlow(sp.getBoolean(KEY_BLACK, false))
    /** Dark mode with true-black backgrounds (saves battery on OLED screens). */
    val pureBlack: StateFlow<Boolean> = _pureBlack

    fun setThemeMode(mode: ThemeMode) {
        sp.edit().putString(KEY_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setThemeColor(color: ThemeColor) {
        sp.edit().putString(KEY_COLOR, color.name).apply()
        _themeColor.value = color
    }

    fun setPureBlack(on: Boolean) {
        sp.edit().putBoolean(KEY_BLACK, on).apply()
        _pureBlack.value = on
    }

    fun setLeadDays(days: Int) {
        sp.edit().putInt(KEY_LEAD, days).apply()
        _leadDays.value = days
    }

    fun setRemindersOn(on: Boolean) {
        sp.edit().putBoolean(KEY_ON, on).apply()
        _remindersOn.value = on
    }

    /** Reminders already shown, as "<event key>|<stage>", so each stage fires once per event. */
    var notified: Set<String>
        get() = sp.getStringSet(KEY_NOTIFIED, emptySet())!!.toSet()
        set(value) = sp.edit().putStringSet(KEY_NOTIFIED, value).apply()

    private companion object {
        const val KEY_LEAD = "lead_days"
        const val KEY_ON = "reminders_on"
        const val KEY_NOTIFIED = "notified"
        const val KEY_MODE = "theme_mode"
        const val KEY_COLOR = "theme_color"
        const val KEY_BLACK = "pure_black"

        inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}
