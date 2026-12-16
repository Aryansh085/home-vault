package com.example.homevault.data

import com.example.homevault.util.AppConfig
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Colour themes. Stored by name. WALLPAPER uses Android 12+ dynamic colour. */
enum class ThemeColor(val label: String) {
    TEAL("Teal"), OCEAN("Ocean"), FOREST("Forest"), TERRACOTTA("Terracotta"), PLUM("Plum"), GRAPHITE("Graphite"), WALLPAPER("Wallpaper"),
}

/**
 * Set by a restore (see BackupManager), so that after the restart the app can suggest turning on
 * weekly backups: that setting lives in the old phone's keystore and doesn't travel in the backup.
 */
const val PREF_RESTORED_AT = "restored_at"

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("homevault", Context.MODE_PRIVATE)

    /** Days-before defaults per kind of event. Seeded from the old single setting if there was one. */
    private val _leadDays = MutableStateFlow(
        DueKind.entries.associateWith { kind ->
            sp.getInt(KEY_LEAD + "_" + kind.name, sp.getInt(KEY_LEAD, kind.defaultLead))
        },
    )
    val leadDays: StateFlow<Map<DueKind, Int>> = _leadDays

    /** How many days ahead to remind for this event: its own override, else its kind's default. Null = off. */
    fun leadFor(event: DueEvent): Int? = leadFor(event.kind, event.remindDays)

    fun leadFor(kind: DueKind, override: Int?): Int? = when (override) {
        null -> _leadDays.value.getValue(kind)
        REMIND_OFF -> null
        else -> override
    }

    fun setLeadDays(kind: DueKind, days: Int) {
        sp.edit().putInt(KEY_LEAD + "_" + kind.name, days).apply()
        _leadDays.value = _leadDays.value + (kind to days)
    }

    private val _reminderTime = MutableStateFlow(sp.getInt(KEY_HOUR, AppConfig.DEFAULT_REMINDER_HOUR) to sp.getInt(KEY_MINUTE, AppConfig.DEFAULT_REMINDER_MINUTE))
    /** Time of day (hour, minute) the daily check posts notifications. */
    val reminderTime: StateFlow<Pair<Int, Int>> = _reminderTime

    fun setReminderTime(hour: Int, minute: Int) {
        sp.edit().putInt(KEY_HOUR, hour).putInt(KEY_MINUTE, minute).apply()
        _reminderTime.value = hour to minute
    }

    private val _taskLead = MutableStateFlow(sp.getInt(KEY_TASK_LEAD, AppConfig.DEFAULT_TASK_REMIND_MINUTES))
    /** Minutes before a planner task's start time to remind, unless the task sets its own. */
    val taskLead: StateFlow<Int> = _taskLead

    fun setTaskLead(minutes: Int) {
        sp.edit().putInt(KEY_TASK_LEAD, minutes).apply()
        _taskLead.value = minutes
    }

    private val _done = MutableStateFlow(sp.getStringSet(KEY_DONE, emptySet())!!.toSet())
    /** Event keys the user marked as handled: no more alerts for that date. */
    val done: StateFlow<Set<String>> = _done

    private val _snoozed = MutableStateFlow(
        sp.getStringSet(KEY_SNOOZE, emptySet())!!.mapNotNull { e ->
            e.substringAfterLast('|').toLongOrNull()?.let { e.substringBeforeLast('|') to it }
        }.toMap(),
    )
    /** Event key → time (epoch millis) the snooze ends. */
    val snoozed: StateFlow<Map<String, Long>> = _snoozed

    fun markDone(key: String) {
        _done.value = _done.value + key
        _snoozed.value = _snoozed.value - key
        saveAlertState()
    }

    fun snooze(key: String, until: Long) {
        _snoozed.value = _snoozed.value + (key to until)
        saveAlertState()
    }

    fun clearSnooze(key: String) {
        _snoozed.value = _snoozed.value - key
        saveAlertState()
    }

    /** Drops done/snoozed state for events that no longer exist, so the sets stay small. */
    fun forgetExcept(liveKeys: Set<String>) {
        _done.value = _done.value.filterTo(mutableSetOf()) { it in liveKeys }
        _snoozed.value = _snoozed.value.filterKeys { it in liveKeys }
        saveAlertState()
    }

    private fun saveAlertState() {
        sp.edit()
            .putStringSet(KEY_DONE, _done.value)
            .putStringSet(KEY_SNOOZE, _snoozed.value.map { (k, t) -> "$k|$t" }.toSet())
            .apply()
    }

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

    private val _largeText = MutableStateFlow(sp.getBoolean(KEY_LARGE_TEXT, false))
    /** All text in the app 15% bigger, on top of the phone's own font size. */
    val largeText: StateFlow<Boolean> = _largeText

    fun setLargeText(on: Boolean) {
        sp.edit().putBoolean(KEY_LARGE_TEXT, on).apply()
        _largeText.value = on
    }

    fun setPureBlack(on: Boolean) {
        sp.edit().putBoolean(KEY_BLACK, on).apply()
        _pureBlack.value = on
    }

    fun setRemindersOn(on: Boolean) {
        sp.edit().putBoolean(KEY_ON, on).apply()
        _remindersOn.value = on
    }

    /** Reminders already shown, as "<event key>|<stage>", so each stage fires once per event. */
    var notified: Set<String>
        get() = sp.getStringSet(KEY_NOTIFIED, emptySet())!!.toSet()
        set(value) = sp.edit().putStringSet(KEY_NOTIFIED, value).apply()

    private val _restoreOfferDismissed = MutableStateFlow(sp.getBoolean(KEY_RESTORE_OFFER_DISMISSED, false))
    /** The user said "Not now" to restoring a backup on a fresh install. */
    val restoreOfferDismissed: StateFlow<Boolean> = _restoreOfferDismissed

    fun dismissRestoreOffer() {
        sp.edit().putBoolean(KEY_RESTORE_OFFER_DISMISSED, true).apply()
        _restoreOfferDismissed.value = true
    }

    private val _restoredAt = MutableStateFlow(sp.getLong(PREF_RESTORED_AT, 0L).takeIf { it > 0 })
    /** When this phone's data was restored from a backup, until the follow-up prompt is dealt with. */
    val restoredAt: StateFlow<Long?> = _restoredAt

    fun clearRestored() {
        sp.edit().remove(PREF_RESTORED_AT).apply()
        _restoredAt.value = null
    }

    /** Odometer reading requests already sent, as "<item id>|<yyyy-MM>": at most one a month each. */
    var odometerAsked: Set<String>
        get() = sp.getStringSet(KEY_ODO_ASKED, emptySet())!!.toSet()
        set(value) = sp.edit().putStringSet(KEY_ODO_ASKED, value).apply()

    private companion object {
        const val KEY_TASK_LEAD = "task_lead_minutes"
        const val KEY_ODO_ASKED = "odometer_asked"
        const val KEY_RESTORE_OFFER_DISMISSED = "restore_offer_dismissed"
        const val KEY_LEAD = "lead_days"
        const val KEY_ON = "reminders_on"
        const val KEY_NOTIFIED = "notified"
        const val KEY_HOUR = "remind_hour"
        const val KEY_MINUTE = "remind_minute"
        const val KEY_DONE = "alerts_done"
        const val KEY_SNOOZE = "alerts_snoozed"
        const val KEY_MODE = "theme_mode"
        const val KEY_COLOR = "theme_color"
        const val KEY_BLACK = "pure_black"
        const val KEY_LARGE_TEXT = "large_text"

        inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}
