package com.tasbeeh.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "adhkar")
data class DhikrEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val text: String,
    val targetCount: Int = 33,
    val currentCount: Int = 0,
    val totalCount: Long = 0L,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val dhikrId: Long,
    val dhikrText: String,
    val count: Int,
    val dateStr: String,
    val startedAt: Long,
    val endedAt: Long,
    val durationMs: Long = 0L
)

@Entity(tableName = "daily_stats")
data class DailyStatEntity(
    @PrimaryKey
    val dateStr: String,
    val totalCount: Int = 0,
    val sessionsCount: Int = 0
)
