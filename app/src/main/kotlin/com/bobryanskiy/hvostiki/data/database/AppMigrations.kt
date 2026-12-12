package com.bobryanskiy.hvostiki.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Политика: до первой публикации схема меняется свободно (debug wipe).
 * После первой публикации КАЖДОЕ изменение схемы = bump version + Migration здесь.
 * destructive fallback в release отсутствует намеренно: лучше краш миграции, чем потеря данных пользователя.
 */
object AppMigrations {
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE pets ADD COLUMN hunger_anchor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE pets ADD COLUMN energy_anchor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE pets ADD COLUMN cleanliness_anchor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE pets ADD COLUMN happiness_anchor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE pets ADD COLUMN died_at INTEGER")
        db.execSQL("ALTER TABLE pets ADD COLUMN remote_confirmed INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE pets SET remote_confirmed = 1 WHERE sync_status = 'SYNCED'")
        db.execSQL(
            "UPDATE pets SET hunger_anchor = updated_at, energy_anchor = updated_at, " +
                    "cleanliness_anchor = updated_at, happiness_anchor = updated_at"
        )
    }
}
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE pets ADD COLUMN version_ms INTEGER NOT NULL DEFAULT 0")
    }
}
val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
