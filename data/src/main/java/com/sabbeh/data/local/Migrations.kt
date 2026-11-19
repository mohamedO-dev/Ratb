package com.sabbeh.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE books ADD COLUMN titleNormalized TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL(
            "ALTER TABLE books ADD COLUMN authorNormalized TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL(
            "ALTER TABLE books ADD COLUMN descriptionNormalized TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL(
            "ALTER TABLE azkar ADD COLUMN translationNormalized TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL(
            "ALTER TABLE azkar ADD COLUMN categoryNormalized TEXT NOT NULL DEFAULT ''"
        )
    }
}
