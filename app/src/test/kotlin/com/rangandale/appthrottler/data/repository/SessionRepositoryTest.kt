package com.rangandale.appthrottler.data.repository

import com.rangandale.appthrottler.domain.model.SessionAppTotal
import com.rangandale.appthrottler.domain.model.SessionHostTotal
import com.rangandale.appthrottler.domain.model.SessionSummary
import com.rangandale.appthrottler.vpn.flow.FlowRegistry
import com.rangandale.appthrottler.vpn.flow.FlowSnapshot
import com.rangandale.appthrottler.vpn.flow.FlowState
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionRepositoryTest {

    @Test
    fun `buildSummary aggregates hosts, limits topHosts to 20, and sorts appTotals`() {
        val flows = (1..25).map { idx ->
            FlowSnapshot(
                id = idx.toLong(),
                protocol = 6,
                uid = 1000,
                localPort = 10_000 + idx,
                remoteIp = 0x08080800L + idx,
                remotePort = 443,
                hostname = if (idx == 25) null else "host-$idx.example.com",
                state = if (idx == 24) FlowState.BLOCKED else FlowState.CLOSED,
                bytesUp = idx * 10L,
                bytesDown = idx * 100L,
                startMs = 1_000L,
                endMs = 2_000L,
                attempts = if (idx == 24) 3 else 1,
            )
        } + listOf(
            // Duplicate host to verify aggregation
            FlowSnapshot(
                id = 99L,
                protocol = 6,
                uid = 1000,
                localPort = 12_000,
                remoteIp = 0x08080801L,
                remotePort = 443,
                hostname = "host-1.example.com",
                state = FlowState.CLOSED,
                bytesUp = 5_000L,
                bytesDown = 10_000L,
                startMs = 1_000L,
                endMs = 2_000L,
                attempts = 1,
            ),
        )

        val apps = listOf(
            SessionAppTotal(1001, "com.small", "Small", bytesUp = 100, bytesDown = 200),
            SessionAppTotal(1002, "com.big", "Big", bytesUp = 500, bytesDown = 2_000),
        )

        val summary = SessionRepository.buildSummary(
            startTimeMs = 1_000L,
            endTimeMs = 11_000L,
            profileName = "Slow 3G",
            bytesUp = 8_000L,
            bytesDown = 40_000L,
            blockedAttempts = 3L,
            errorCount = 1L,
            appTotals = apps,
            flows = flows,
        )

        assertEquals(10_000L, summary.durationMs)
        assertEquals("Slow 3G", summary.profileName)
        assertEquals(20, summary.topHosts.size)
        // host-1.example.com had 110 + 15000 = 15110 total bytes -> #1
        assertEquals("host-1.example.com", summary.topHosts.first().host)
        assertEquals(15_110L, summary.topHosts.first().totalBytes)
        assertEquals(2, summary.topHosts.first().flowCount)
        // IP fallback for null hostname (idx=25 -> 0x08080819 = 8.8.8.25, 2750 bytes -> #2)
        assertEquals("8.8.8.25", summary.topHosts[1].host)
        // App totals sorted descending
        assertEquals(listOf("com.big", "com.small"), summary.appTotals.map { it.packageName })
    }

    @Test
    fun `compareSessions computes metric deltas and classifies host changes`() {
        val baseline = SessionSummary(
            id = 1L,
            startTimeMs = 1_000L,
            endTimeMs = 11_000L,
            profileName = "Wi-Fi",
            bytesUp = 1_000L,
            bytesDown = 5_000L,
            blockedAttempts = 2L,
            errorCount = 1L,
            topHosts = listOf(
                SessionHostTotal("api.example.com", bytesUp = 200, bytesDown = 1_800, flowCount = 2, blockedAttempts = 0),
                SessionHostTotal("old.example.com", bytesUp = 100, bytesDown = 400, flowCount = 1, blockedAttempts = 0),
                SessionHostTotal("same.example.com", bytesUp = 50, bytesDown = 50, flowCount = 1, blockedAttempts = 0),
            ),
        )
        val current = SessionSummary(
            id = 2L,
            startTimeMs = 20_000L,
            endTimeMs = 35_000L,
            profileName = "Slow 3G",
            bytesUp = 1_500L,
            bytesDown = 3_500L,
            blockedAttempts = 5L,
            errorCount = 0L,
            topHosts = listOf(
                SessionHostTotal("api.example.com", bytesUp = 300, bytesDown = 2_700, flowCount = 3, blockedAttempts = 0),
                SessionHostTotal("new.example.com", bytesUp = 400, bytesDown = 600, flowCount = 2, blockedAttempts = 0),
                SessionHostTotal("same.example.com", bytesUp = 50, bytesDown = 50, flowCount = 1, blockedAttempts = 0),
            ),
        )

        val comparison = SessionRepository.compareSessions(baseline, current)

        assertEquals(5_000L, comparison.durationDeltaMs)
        assertEquals(-1_500L, comparison.bytesDownDelta)
        assertEquals(500L, comparison.bytesUpDelta)
        assertEquals(-1_000L, comparison.totalBytesDelta)
        assertEquals(3L, comparison.blockedDelta)
        assertEquals(-1L, comparison.errorDelta)

        val byHost = comparison.hostChanges.associateBy { it.host }
        assertEquals(HostChangeStatus.CHANGED, byHost["api.example.com"]?.status)
        assertEquals(1_000L, byHost["api.example.com"]?.bytesDelta)
        assertEquals(HostChangeStatus.NEW, byHost["new.example.com"]?.status)
        assertEquals(1_000L, byHost["new.example.com"]?.bytesDelta)
        assertEquals(HostChangeStatus.REMOVED, byHost["old.example.com"]?.status)
        assertEquals(-500L, byHost["old.example.com"]?.bytesDelta)
        assertEquals(HostChangeStatus.UNCHANGED, byHost["same.example.com"]?.status)
        assertEquals(0L, byHost["same.example.com"]?.bytesDelta)
    }

    @Test
    fun `FlowRegistry tracks failed flows and resets cleanly`() {
        FlowRegistry.reset()
        val f1 = FlowRegistry.open(6, 1000, 1111, 0x01010101L, 443)
        val f2 = FlowRegistry.open(6, 1000, 1112, 0x01010101L, 443)
        FlowRegistry.close(f1, FlowState.FAILED)
        FlowRegistry.close(f2, FlowState.CLOSED)
        assertEquals(1L, FlowRegistry.totalFailedFlows)

        FlowRegistry.reset()
        assertEquals(0L, FlowRegistry.totalFailedFlows)
    }
}
