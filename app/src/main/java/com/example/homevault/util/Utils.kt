package com.example.homevault.util

/**
 * The app's adjustable settings, in one place. Change a value here and rebuild: every screen and
 * background job that uses it follows.
 *
 * Settings the user can change in the app (reminder time, lead days, theme…) only start at these
 * defaults; after that the user's choice is kept on the phone.
 */
object AppConfig {

    // ---- My tasks -----------------------------------------------------------------------------

    /** How many days before and after today the calendar strip in My tasks shows. */
    const val TASK_STRIP_DAYS = 30

    /**
     * Tasks planned this many days ago or earlier are deleted automatically, done or not.
     * Keep it above [TASK_STRIP_DAYS] so nothing the strip shows is deleted.
     */
    const val TASK_KEEP_DAYS = 32

    /** Default minutes before a task starts to remind (user can change it in Settings). */
    const val DEFAULT_TASK_REMIND_MINUTES = 10

    // ---- Reminders ----------------------------------------------------------------------------

    /** Default time of day for warranty, renewal and expiry reminders (user can change it in Settings). */
    const val DEFAULT_REMINDER_HOUR = 9
    const val DEFAULT_REMINDER_MINUTE = 0

    // ---- Backup -------------------------------------------------------------------------------

    /** Days between automatic backups. */
    const val AUTO_BACKUP_EVERY_DAYS = 7L

    /**
     * Files in the vault that no record refers to (a photo taken for an item that was never saved…) are
     * deleted at start-up once they are this many days old.
     */
    const val VAULT_ORPHAN_DAYS = 7L

    /** How many automatic backups to keep in the folder; older ones are deleted. */
    const val AUTO_BACKUP_KEEP = 3

    /** "every week" or "every 3 days", for the backup screens. */
    val autoBackupInterval: String
        get() = when (AUTO_BACKUP_EVERY_DAYS) {
            1L -> "every day"
            7L -> "every week"
            14L -> "every two weeks"
            else -> "every $AUTO_BACKUP_EVERY_DAYS days"
        }

    // ---- App lock -----------------------------------------------------------------------------

    /** The "Lock after" choices in Settings: milliseconds away from the app, and their label. */
    val AUTO_LOCK_CHOICES: List<Pair<Long, String>> = listOf(
        0L to "Immediately",
        60_000L to "1 minute",
        300_000L to "5 minutes",
    )

    /**
     * Opening the camera, a file picker or a viewer from inside the app doesn't lock it on return, if the
     * app is left within this long of asking (so a hand-off that never happened can't excuse a later exit)…
     */
    const val EXPECT_RETURN_WINDOW_MS = 5_000L

    /** …and the user is back within this long. Longer away than this, the normal "Lock after" applies. */
    const val EXPECTED_AWAY_MAX_MS = 10 * 60_000L

    // ---- Display ------------------------------------------------------------------------------

    /** How much bigger text gets with Settings → Appearance → Larger text (1.15 = 15% larger). */
    const val LARGE_TEXT_SCALE = 1.15f

    /** Height of the big coloured tiles on Home, in dp. */
    const val HOME_TILE_HEIGHT_DP = 84

    /** How far a photo can be pinched in, and how far a double tap zooms. */
    const val PHOTO_MAX_ZOOM = 6f
    const val PHOTO_DOUBLE_TAP_ZOOM = 2.5f

    /** How many earlier names ("Papa", "Hall"…) to offer as quick picks in forms. */
    const val MAX_SUGGESTIONS = 8

    // ---- Sharing ------------------------------------------------------------------------------

    /** Pages copied from each attached PDF into a "Share all details" PDF. */
    const val SHARE_PDF_MAX_PAGES = 20
}
