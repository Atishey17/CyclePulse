package com.cyclepulse.app.analysis

import com.cyclepulse.app.data.RawTrackPoint
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates a realistic ~4.2 km cycling loop with:
 * - Steady cruise (~19 km/h)
 * - A 45-second water break stop around ~1.6 km
 * - A noticeable speed drop (~12 km/h uphill/headwind) around ~2.4 km
 * - A strong speed surge (~27 km/h sprint) around ~3.3 km
 * Great for previewing the map, 1 km splits, charts, and performance score indoors.
 */
object DemoRideGenerator {

    fun generateLoop(
        startLat: Double = 28.6139,
        startLon: Double = 77.2090,
        startTimeMs: Long = System.currentTimeMillis() - 16 * 60 * 1000L
    ): List<RawTrackPoint> {
        val points = mutableListOf<RawTrackPoint>()
        var tMs = startTimeMs
        var lat = startLat
        var lon = startLon
        var distM = 0.0
        val totalSeconds = 860 // ~14m 20s ride

        // Heading evolves gently to draw a scenic loop
        for (sec in 0..totalSeconds step 2) {
            val speedKmh = when {
                // Water break stop around 1.6 km
                distM in 1550.0..1620.0 && tMs - startTimeMs < 360_000L -> 0.4
                // Speed drop (couldn't keep constant speed)
                distM in 2250.0..2750.0 -> 11.8 + sin(sec * 0.12) * 0.9
                // Speed surge (sprint / downhill)
                distM in 3100.0..3650.0 -> 26.8 + sin(sec * 0.15) * 1.1
                // Normal cruise
                else -> 19.2 + sin(sec * 0.08) * 1.2
            }

            val headingRad = (sec.toDouble() / totalSeconds.toDouble()) * (2.0 * Math.PI)
            val stepM = (speedKmh / 3.6) * 2.0
            val dLat = (stepM * cos(headingRad)) / 111_320.0
            val dLon = (stepM * sin(headingRad)) / (111_320.0 * cos(Math.toRadians(lat)))

            lat += dLat
            lon += dLon
            distM += stepM

            points.add(
                RawTrackPoint(
                    timestampMs = tMs,
                    latitude = lat,
                    longitude = lon,
                    altitudeM = 215.0 + sin(headingRad) * 12.0,
                    speedKmh = speedKmh.coerceAtLeast(0.0),
                    accuracyM = 4.0f
                )
            )
            tMs += 2000L
        }
        return points
    }
}
