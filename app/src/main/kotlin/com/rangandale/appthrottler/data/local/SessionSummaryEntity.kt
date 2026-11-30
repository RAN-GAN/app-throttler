package com.rangandale.appthrottler.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "session_summaries")
data class SessionSummaryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val profileName: String,
    val bytesUp: Long,
    val bytesDown: Long,
    val blockedAttempts: Long,
    val errorCount: Long,
    val appTotalsJson: String,
    val topHostsJson: String,
)
