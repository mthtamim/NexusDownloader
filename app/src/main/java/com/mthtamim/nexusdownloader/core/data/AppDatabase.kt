package com.mthtamim.nexusdownloader.core.data

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Room database (Room 2.8.5 — NOT Room 3.x, see Phase 1 decision).
 * Version 1: single table, no migration yet. Any schema change in a
 * later phase must add a real Migration, never a destructive fallback
 * on a shipped database.
 */
@Database(
    entities = [DownloadTask::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadTaskDao(): DownloadTaskDao
}
