package com.example.homevault.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Item::class, ItemDocument::class, Amc::class, ServiceRecord::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun documentDao(): DocumentDao
    abstract fun amcDao(): AmcDao
    abstract fun serviceDao(): ServiceDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "homevault.db")
                .addMigrations(MIGRATION_1_2)
                .build()

        /** v2: sum insured on items; odometer readings on service records. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN coverAmount REAL")
                db.execSQL("ALTER TABLE services ADD COLUMN odometerKm INTEGER")
                db.execSQL("ALTER TABLE services ADD COLUMN nextDueKm INTEGER")
            }
        }
    }
}
