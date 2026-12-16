package com.example.homevault.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Item::class, ItemDocument::class, Amc::class, ServiceRecord::class, Note::class, Task::class],
    version = 8,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun documentDao(): DocumentDao
    abstract fun amcDao(): AmcDao
    abstract fun serviceDao(): ServiceDao
    abstract fun noteDao(): NoteDao
    abstract fun taskDao(): TaskDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "homevault.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()

        /** v2: sum insured on items; odometer readings on service records. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN coverAmount REAL")
                db.execSQL("ALTER TABLE services ADD COLUMN odometerKm INTEGER")
                db.execSQL("ALTER TABLE services ADD COLUMN nextDueKm INTEGER")
            }
        }

        /** v4: private notes. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v5: latest odometer reading on vehicles, for distance-based service reminders. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN odometerKm INTEGER")
                db.execSQL("ALTER TABLE items ADD COLUMN odometerAt INTEGER")
            }
        }

        /** v6: planner tasks. */
        /** v7: fewer categories. Records in a retired one move to the one it was merged into. */
        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Category.entries.forEach { c ->
                    c.mergedInto?.let { db.execSQL("UPDATE items SET category = ? WHERE category = ?", arrayOf(it, c.name)) }
                }
            }
        }

        /** v8: Utilities & rent merged into Bills & subscriptions. Same rule as v7: every retired category moves. */
        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) = MIGRATION_6_7.migrate(db)
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                        "`notes` TEXT NOT NULL, `day` INTEGER NOT NULL, `timeMinutes` INTEGER, `remindMinutes` INTEGER, " +
                        "`done` INTEGER NOT NULL, `doneAt` INTEGER, `snoozeUntil` INTEGER, `remindedFor` INTEGER, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_day` ON `tasks` (`day`)")
            }
        }

        /** v3: per-record reminder overrides; notes. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN remindDays INTEGER")
                db.execSQL("ALTER TABLE amcs ADD COLUMN remindDays INTEGER")
                db.execSQL("ALTER TABLE services ADD COLUMN remindDays INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `body` TEXT NOT NULL, `pinned` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
                )
            }
        }
    }
}
