package com.rangandale.appthrottler.presentation.viewmodel

import com.rangandale.appthrottler.vpn.flow.FlowState
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionsViewModelTest {

    @Test
    fun `csv export header and row include blockReason`() {
        assertTrue(ConnectionsViewModel.CSV_HEADER.trimEnd().endsWith(",blockReason"))

        val connection = ConnectionUi(
            id = 1L,
            uid = 1000,
            packageName = "com.example.app",
            appLabel = "Example",
            protocol = "TCP",
            destination = "ads.example.org",
            address = "93.184.216.34",
            port = 443,
            state = FlowState.BLOCKED,
            bytesUp = 0L,
            bytesDown = 0L,
            startMs = 1_700_000_000_000L,
            endMs = 1_700_000_001_000L,
            attempts = 1,
            blockReason = "Domain rule matched: example.org",
        )

        val row = ConnectionsViewModel.csvRow(connection)
        assertTrue(row.endsWith(",Domain rule matched: example.org"))
    }
}
