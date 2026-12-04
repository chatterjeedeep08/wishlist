package com.wifimapper.ping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PingStatsTest {
    private fun samples(vararg ms: Double?) = ms.mapIndexed { i, v -> PingSample(i * 1000L, v, -55) }

    @Test fun lossAndOutage() {
        val s = PingStats.of(samples(10.0, null, null, null, 12.0, 11.0, null, 10.0, 10.0, 10.0), 1000)
        assertEquals(10, s.sent)
        assertEquals(6, s.received)
        assertEquals(40.0, s.lossPct, 0.01)
        assertEquals(3.0, s.longestOutageSec, 0.01)
        assertEquals(1, s.score)
    }

    @Test fun cleanLowLatencyScoresFive() {
        val s = PingStats.of(samples(*Array(100) { 5.0 + it % 3 }), 1000)
        assertEquals(0.0, s.lossPct, 0.0)
        assertEquals(5, s.score)
        assertEquals(0, s.spikes)
    }

    @Test fun spikesPushUpP95() {
        val values = Array<Double?>(100) { if (it % 10 == 0) 250.0 else 20.0 }
        val s = PingStats.of(samples(*values), 1000)
        assertEquals(10, s.spikes)
        assertEquals(250.0, s.p95Ms!!, 0.01)
        assertEquals(1, s.score) // p95 >= 200 ms
    }

    @Test fun emptyRun() {
        val s = PingStats.of(emptyList(), 1000)
        assertNull(s.score)
        assertNull(s.avgMs)
    }
}
