package com.rangandale.appthrottler.domain.model

/** Per-app byte totals recorded for a completed VPN session. */
data class SessionAppTotal(
    val uid: Int,
    val packageName: String?,
    val label: String,
    val bytesUp: Long,
    val bytesDown: Long,
) {
    val totalBytes: Long get() = bytesUp + bytesDown
}

/** Per-host traffic summary recorded for a completed VPN session. */
data class SessionHostTotal(
    val host: String,
    val bytesUp: Long,
    val bytesDown: Long,
    val flowCount: Int,
    val blockedAttempts: Int,
) {
    val totalBytes: Long get() = bytesUp + bytesDown
}

/** Aggregated summary of a single VPN run. Never contains packet payloads. */
data class SessionSummary(
    val id: Long = 0,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val profileName: String,
    val bytesUp: Long,
    val bytesDown: Long,
    val blockedAttempts: Long,
    val errorCount: Long,
    val appTotals: List<SessionAppTotal> = emptyList(),
    val topHosts: List<SessionHostTotal> = emptyList(),
) {
    val durationMs: Long get() = (endTimeMs - startTimeMs).coerceAtLeast(0L)
    val totalBytes: Long get() = bytesUp + bytesDown
}
