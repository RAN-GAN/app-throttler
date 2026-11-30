package com.rangandale.appthrottler.domain.model

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Test

class ScenarioTest {

    @Test
    fun `totalSeconds multiplies step sum by effectiveLoopCount`() {
        val base = BuiltInScenarios.elevator
        assertEquals(50, base.totalSeconds)
        assertEquals(150, base.copy(loopCount = 3).totalSeconds)
    }

    @Test
    fun `legacy json without loopCount defaults to one loop`() {
        val legacyJson = """{"name":"Legacy","steps":[{"label":"4G","params":{"downloadSpeedKbps":1000,"uploadSpeedKbps":500,"latencyMs":0,"jitterMs":0,"packetLossPercent":0.0},"seconds":15}]}"""
        val decoded = Gson().fromJson(legacyJson, Scenario::class.java)
        assertEquals(1, decoded.effectiveLoopCount)
        assertEquals(15, decoded.totalSeconds)
    }
}
