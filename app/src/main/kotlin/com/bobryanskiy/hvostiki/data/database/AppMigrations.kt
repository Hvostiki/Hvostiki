package com.bobryanskiy.hvostiki.data.database

import androidx.room.migration.Migration

/**
 * Политика: до первой публикации схема меняется свободно (debug wipe).
 * После первой публикации КАЖДОЕ изменение схемы = bump version + Migration здесь.
 * destructive fallback в release отсутствует намеренно: лучше краш миграции, чем потеря данных пользователя.
 */
object AppMigrations {
    val ALL: Array<Migration> = emptyArray()
}
