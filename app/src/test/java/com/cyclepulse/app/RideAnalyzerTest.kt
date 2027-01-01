package com.cyclepulse.app

import com.cyclepulse.app.analysis.DemoRideGenerator
import com.cyclepulse.app.analysis.RideAnalyzer
import com.cyclepulse.app.data.AnalyzerSettings
import com.cyclepulse.app.data.RawTrackPoint
import com.cyclepulse.app.data.RideEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RideAnalyzerTest {

    @Test
    fun demoRideDetectsStopsDropsSurgesAndSplits() {
        val points = DemoRideGenerator.generateLoop()
        val result = RideAnalyzer.analyze(
            rawPoints = points,
            settings = AnalyzerSettings(
                targetSpeedKmh = null,
                minStopDurationSec = 15L,
                dropDeltaRatio = 0.18,
                surgeDeltaRatio = 0.18,
                minSegmentDurationSec = 10L
            ),
            title = "Test Loop",
            isDemo = true
        )

        assertTrue("Expected > 3 km total distance", result.ride.totalDistanceMeters > 3000.0)
        assertTrue("Expected >= 3 full 1km splits", result.kmSplits.count { !it.isPartial } >= 3)
        assertTrue("Expected at least 1 water break / stop", result.events.any { it.type == RideEventType.WATER_BREAK.name })
        assertTrue("Expected at least 1 speed drop", result.events.any { it.type == RideEventType.SPEED_DROP.name })
        assertTrue("Expected at least 1 speed surge", result.events.any { it.type == RideEventType.SPEED_SURGE.name })
        assertTrue("Performance score should be in 1..100", result.ride.performanceScore in 1..100)
    }

    @Test
    fun targetSpeedOverrideIsUsedAsBaseline() {
        val startMs = 1_000_000L
        val points = (0..120 step 2).map { sec ->
            // Straight line moving ~18 km/h (5 m/s)
            val distM = sec * 5.0
            val lat = 28.6139 + (distM / 111_320.0)
            RawTrackPoint(
                timestampMs = startMs + sec * 1000L,
                latitude = lat,
                longitude = 77.2090,
                speedKmh = 18.0
            )
        }
        val result = RideAnalyzer.analyze(
            rawPoints = points,
            settings = AnalyzerSettings(targetSpeedKmh = 25.0, dropDeltaRatio = 0.18)
        )

        assertEquals(25.0, result.ride.baselineUsedKmh, 0.01)
        assertTrue("Riding 18 km/h vs 25 km/h target should flag a speed drop", result.ride.dropCount >= 1)
    }
}
