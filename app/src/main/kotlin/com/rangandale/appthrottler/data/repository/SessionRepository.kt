package com.rangandale.appthrottler.data.repository

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.rangandale.appthrottler.data.local.SessionSummaryDao
import com.rangandale.appthrottler.data.local.SessionSummaryEntity
import com.rangandale.appthrottler.domain.model.SessionAppTotal
import com.rangandale.appthrottler.domain.model.SessionHostTotal
import com.rangandale.appthrottler.domain.model.SessionSummary
import com.rangandale.appthrottler.vpn.flow.FlowSnapshot
import com.rangandale.appthrottler.vpn.flow.FlowState
import com.rangandale.appthrottler.vpn.forward.IpPacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class HostChangeStatus { NEW, REMOVED, CHANGED, UNCHANGED }

data class HostDelta(
    val host: String,
    val baselineBytes: Long,
    val currentBytes: Long,
    val bytesDelta: Long,
    val status: HostChangeStatus,
)

data class SessionComparison(
    val baseline: SessionSummary,
    val current: SessionSummary,
    val durationDeltaMs: Long,
    val bytesDownDelta: Long,
    val bytesUpDelta: Long,
    val totalBytesDelta: Long,
    val blockedDelta: Long,
    val errorDelta: Long,
    val hostChanges: List<HostDelta>,
)

@Singleton
class SessionRepository @Inject constructor(
    private val dao: SessionSummaryDao,
    private val gson: Gson,
) {
    // Application-lifetime scope so a save triggered during Service teardown is not cancelled by onDestroy.
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val appTotalsType = object : TypeToken<List<SessionAppTotal>>() {}.type
    private val topHostsType = object : TypeToken<List<SessionHostTotal>>() {}.type

    fun observeRecentSessions(limit: Int = MAX_HISTORY_COUNT): Flow<List<SessionSummary>> =
        dao.observeRecent(limit).map { entities -> entities.map(::toDomain) }

    suspend fun save(summary: SessionSummary): Long = dao.insert(toEntity(summary))

    fun saveAsync(summary: SessionSummary) {
        writeScope.launch {
            dao.insert(toEntity(summary))
        }
    }

    suspend fun deleteSession(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.deleteAll()

    private fun toEntity(summary: SessionSummary): SessionSummaryEntity = SessionSummaryEntity(
        id = summary.id,
        startTimeMs = summary.startTimeMs,
        endTimeMs = summary.endTimeMs,
        profileName = summary.profileName,
        bytesUp = summary.bytesUp,
        bytesDown = summary.bytesDown,
        blockedAttempts = summary.blockedAttempts,
        errorCount = summary.errorCount,
        appTotalsJson = gson.toJson(summary.appTotals),
        topHostsJson = gson.toJson(summary.topHosts),
    )

    private fun toDomain(entity: SessionSummaryEntity): SessionSummary = SessionSummary(
        id = entity.id,
        startTimeMs = entity.startTimeMs,
        endTimeMs = entity.endTimeMs,
        profileName = entity.profileName,
        bytesUp = entity.bytesUp,
        bytesDown = entity.bytesDown,
        blockedAttempts = entity.blockedAttempts,
        errorCount = entity.errorCount,
        appTotals = decodeList(entity.appTotalsJson, appTotalsType),
        topHosts = decodeList(entity.topHostsJson, topHostsType),
    )

    private fun <T> decodeList(json: String, type: java.lang.reflect.Type): List<T> {
        if (json.isBlank()) return emptyList()
        return try {
            gson.fromJson<List<T>>(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val MAX_HISTORY_COUNT = 50
        const val TOP_HOSTS_LIMIT = 20

        fun buildSummary(
            startTimeMs: Long,
            endTimeMs: Long,
            profileName: String,
            bytesUp: Long,
            bytesDown: Long,
            blockedAttempts: Long,
            errorCount: Long,
            appTotals: List<SessionAppTotal>,
            flows: List<FlowSnapshot>,
        ): SessionSummary {
            val hostAgg = HashMap<String, MutableHostAcc>()
            for (flow in flows) {
                val host = flow.hostname?.takeIf { it.isNotBlank() }
                    ?: IpPacket.addressOf(flow.remoteIp).hostAddress.orEmpty()
                val acc = hostAgg.getOrPut(host) { MutableHostAcc() }
                acc.bytesUp += flow.bytesUp
                acc.bytesDown += flow.bytesDown
                acc.flowCount += 1
                if (flow.state == FlowState.BLOCKED) {
                    acc.blockedAttempts += flow.attempts
                }
            }
            val topHosts = hostAgg.entries
                .map { (host, acc) ->
                    SessionHostTotal(
                        host = host,
                        bytesUp = acc.bytesUp,
                        bytesDown = acc.bytesDown,
                        flowCount = acc.flowCount,
                        blockedAttempts = acc.blockedAttempts,
                    )
                }
                .sortedWith(
                    compareByDescending<SessionHostTotal> { it.totalBytes }
                        .thenByDescending { it.flowCount + it.blockedAttempts },
                )
                .take(TOP_HOSTS_LIMIT)

            return SessionSummary(
                startTimeMs = startTimeMs,
                endTimeMs = endTimeMs.coerceAtLeast(startTimeMs),
                profileName = profileName,
                bytesUp = bytesUp,
                bytesDown = bytesDown,
                blockedAttempts = blockedAttempts,
                errorCount = errorCount,
                appTotals = appTotals.sortedByDescending { it.totalBytes },
                topHosts = topHosts,
            )
        }

        fun compareSessions(baseline: SessionSummary, current: SessionSummary): SessionComparison {
            val baseHosts = baseline.topHosts.associateBy { it.host }
            val currHosts = current.topHosts.associateBy { it.host }
            val allHostNames = (baseHosts.keys + currHosts.keys).distinct()

            val hostChanges = allHostNames.map { host ->
                val base = baseHosts[host]
                val curr = currHosts[host]
                val baseBytes = base?.totalBytes ?: 0L
                val currBytes = curr?.totalBytes ?: 0L
                val delta = currBytes - baseBytes
                val status = when {
                    base == null -> HostChangeStatus.NEW
                    curr == null -> HostChangeStatus.REMOVED
                    delta != 0L -> HostChangeStatus.CHANGED
                    else -> HostChangeStatus.UNCHANGED
                }
                HostDelta(
                    host = host,
                    baselineBytes = baseBytes,
                    currentBytes = currBytes,
                    bytesDelta = delta,
                    status = status,
                )
            }.sortedWith(
                compareByDescending<HostDelta> { abs(it.bytesDelta) }
                    .thenByDescending { maxOf(it.baselineBytes, it.currentBytes) },
            )

            return SessionComparison(
                baseline = baseline,
                current = current,
                durationDeltaMs = current.durationMs - baseline.durationMs,
                bytesDownDelta = current.bytesDown - baseline.bytesDown,
                bytesUpDelta = current.bytesUp - baseline.bytesUp,
                totalBytesDelta = current.totalBytes - baseline.totalBytes,
                blockedDelta = current.blockedAttempts - baseline.blockedAttempts,
                errorDelta = current.errorCount - baseline.errorCount,
                hostChanges = hostChanges,
            )
        }

        private class MutableHostAcc(
            var bytesUp: Long = 0L,
            var bytesDown: Long = 0L,
            var flowCount: Int = 0,
            var blockedAttempts: Int = 0,
        )
    }
}
