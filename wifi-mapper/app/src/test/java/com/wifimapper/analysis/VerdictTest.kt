package com.wifimapper.analysis

import com.wifimapper.data.Measurement
import com.wifimapper.data.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class VerdictTest {
    private fun spot(name: String, rssi: Int, dl: Double?, router: Boolean = false, freq: Int = 5180, x: Float = 0.5f) =
        Spot(name, name, x, 0.5f, router, Measurement(0, rssi, rssi - 2, rssi + 2, 400, freq, null, null, 20.0, 3.0, dl, dl?.div(2)))

    @Test fun signalBands() {
        assertEquals(5, Scoring.signalScore(-50))
        assertEquals(4, Scoring.signalScore(-60))
        assertEquals(3, Scoring.signalScore(-70))
        assertEquals(2, Scoring.signalScore(-75))
        assertEquals(1, Scoring.signalScore(-85))
    }

    @Test fun fastButSlowerThanRouterIsNotPenalised() {
        assertEquals(5, Scoring.speedScore(180.0, 400.0))
        assertEquals(1, Scoring.speedScore(20.0, 400.0))
    }

    @Test fun needsThreeSpots() {
        assertEquals(Answer.NEED_MORE_DATA, VerdictEngine.analyze(listOf(spot("Router", -40, 300.0, true))).answer)
    }

    @Test fun goodEverywhereMeansNo() {
        val v = VerdictEngine.analyze(listOf(spot("Router", -40, 300.0, true), spot("Bed", -58, 250.0), spot("Kitchen", -62, 200.0)))
        assertEquals(Answer.NO, v.answer)
    }

    @Test fun weakSignalRoomsMeansYesWithPlacement() {
        val v = VerdictEngine.analyze(
            listOf(
                spot("Router", -40, 300.0, true, x = 0.1f),
                spot("Hall", -62, 220.0, x = 0.5f),
                spot("Bed", -80, 15.0, freq = 2437, x = 0.9f),
                spot("Study", -77, 30.0, x = 0.85f),
            ),
        )
        assertEquals(Answer.YES, v.answer)
        assertNotNull(v.placement)
        assertEquals(0.5f, v.placement!!.first, 0.001f)
    }

    @Test fun slowWithGoodSignalMeansMaybe() {
        val v = VerdictEngine.analyze(listOf(spot("Router", -40, 300.0, true), spot("Bed", -55, 300.0), spot("Kitchen", -60, 20.0, freq = 2437)))
        assertEquals(Answer.MAYBE, v.answer)
    }
}
