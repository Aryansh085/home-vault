package com.example.homevault.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Item::class, ItemDocument::class, Amc::class, ServiceRecord::class, Note::class],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun documentDao(): DocumentDao
    abstract fun amcDao(): AmcDao
    abstract fun serviceDao(): ServiceDao
    abstract fun noteDao(): NoteDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "homevault.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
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
