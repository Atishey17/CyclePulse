package com.cyclepulse.app.analysis

import com.cyclepulse.app.data.AnalyzerSettings
import com.cyclepulse.app.data.AnalyzedRide
import com.cyclepulse.app.data.KmSplitEntity
import com.cyclepulse.app.data.RawTrackPoint
import com.cyclepulse.app.data.RideEntity
import com.cyclepulse.app.data.RideEventEntity
import com.cyclepulse.app.data.RideEventType
import com.cyclepulse.app.data.TrackPointEntity
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Core cycling analytics engine:
 * - Filters GPS jitter and computes cumulative distance
 * - Computes exact 1 km splits (with linear interpolation across km boundaries)
 * - Detects Water Breaks / Stops (speed < threshold for >= minStopDurationSec)
 * - Detects Speed Drops ("couldn't keep constant speed") and Speed Surges ("increased speed")
 *   using either the user's Target Speed override or auto-computed ride moving average
 * - Computes a transparent 0-100 Performance Score & coaching tips
 */
object RideAnalyzer {

    fun analyze(
        rawPoints: List<RawTrackPoint>,
        settings: AnalyzerSettings = AnalyzerSettings(),
        title: String = "Cycling Ride",
        isDemo: Boolean = false
    ): AnalyzedRide {
        if (rawPoints.isEmpty()) {
            val now = System.currentTimeMillis()
            val emptyRide = RideEntity(
                title = title,
                startTimeMs = now,
                endTimeMs = now,
                totalDistanceMeters = 0.0,
                movingTimeMs = 0L,
                stoppedTimeMs = 0L,
                avgMovingSpeedKmh = 0.0,
                maxSpeedKmh = 0.0,
                bestKmSplitSec = 0.0,
                performanceScore = 0,
                targetSpeedKmh = settings.targetSpeedKmh,
                baselineUsedKmh = 0.0,
                stopCount = 0,
                dropCount = 0,
                surgeCount = 0,
                consistencyPct = 0,
                isDemo = isDemo
            )
            return AnalyzedRide(emptyRide, emptyList(), emptyList(), emptyList(), "No Data", listOf("Record a longer GPS ride to see stats."))
        }

        val sorted = rawPoints.sortedBy { it.timestampMs }
        val trackPoints = ArrayList<TrackPointEntity>(sorted.size)
        var cumulativeM = 0.0
        var movingTimeMs = 0L
        var stoppedTimeMs = 0L
        var maxSpeedKmh = 0.0

        for (i in sorted.indices) {
            val cur = sorted[i]
            val speed = cur.speedKmh.coerceAtLeast(0.0)
            if (i > 0) {
                val prev = sorted[i - 1]
                val dtMs = (cur.timestampMs - prev.timestampMs).coerceAtLeast(0L)
                val segDist = GeoMath.distanceMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)

                // Guard against wild GPS teleports (> 75 km/h implied speed)
                val impliedSpeedKmh = if (dtMs > 0) (segDist / (dtMs / 1000.0)) * 3.6 else 0.0
                val isStopped = speed < settings.stopSpeedThresholdKmh && prev.speedKmh < settings.stopSpeedThresholdKmh

                if (!isStopped && impliedSpeedKmh <= 75.0 && segDist >= 0.5) {
                    cumulativeM += segDist
                }
                if (speed < settings.stopSpeedThresholdKmh) {
                    stoppedTimeMs += dtMs
                } else {
                    movingTimeMs += dtMs
                }
            }
            if (speed > maxSpeedKmh) maxSpeedKmh = speed

            trackPoints.add(
                TrackPointEntity(
                    rideId = 0,
                    timestampMs = cur.timestampMs,
                    latitude = cur.latitude,
                    longitude = cur.longitude,
                    altitudeM = cur.altitudeM,
                    speedKmh = speed,
                    cumulativeDistanceM = cumulativeM,
                    accuracyM = cur.accuracyM
                )
            )
        }

        val startTimeMs = trackPoints.first().timestampMs
        val endTimeMs = trackPoints.last().timestampMs
        val avgMovingSpeedKmh = if (movingTimeMs > 0) {
            (cumulativeM / (movingTimeMs / 1000.0)) * 3.6
        } else {
            0.0
        }

        // Choose baseline speed: optional user target override, else ride moving average
        val baselineKmh = settings.targetSpeedKmh?.takeIf { it > 1.0 } ?: avgMovingSpeedKmh

        // Smooth speeds lightly (3-point moving average) for event detection to avoid GPS flicker
        val smoothedSpeeds = DoubleArray(trackPoints.size) { i ->
            val from = max(0, i - 1)
            val to = min(trackPoints.lastIndex, i + 1)
            var sum = 0.0
            for (j in from..to) sum += trackPoints[j].speedKmh
            sum / (to - from + 1)
        }

        // Detect Water Breaks / Stops, Speed Drops, and Speed Surges
        val events = mutableListOf<RideEventEntity>()
        events.addAll(detectStops(trackPoints, settings))
        if (baselineKmh >= 4.0) {
            events.addAll(detectSpeedSegments(trackPoints, smoothedSpeeds, baselineKmh, settings))
        }
        events.sortBy { it.startTimeMs }

        // Compute 1 km splits
        val kmSplits = computeKmSplits(trackPoints, settings.stopSpeedThresholdKmh)
        val bestKmSplitSec = kmSplits
            .filter { !it.isPartial && it.durationSec > 0 }
            .minOfOrNull { it.durationSec } ?: 0.0

        // Speed consistency (based on coefficient of variation of moving speeds)
        val movingSpeeds = trackPoints.map { it.speedKmh }.filter { it >= settings.stopSpeedThresholdKmh }
        val consistencyPct = computeConsistencyPct(movingSpeeds, baselineKmh)

        val stopCount = events.count { it.type == RideEventType.WATER_BREAK.name }
        val dropCount = events.count { it.type == RideEventType.SPEED_DROP.name }
        val surgeCount = events.count { it.type == RideEventType.SPEED_SURGE.name }

        val score = computePerformanceScore(
            avgMovingSpeedKmh = avgMovingSpeedKmh,
            baselineKmh = baselineKmh,
            targetSpeedKmh = settings.targetSpeedKmh,
            consistencyPct = consistencyPct,
            movingTimeMs = movingTimeMs,
            stoppedTimeMs = stoppedTimeMs,
            dropCount = dropCount,
            surgeCount = surgeCount,
            distanceM = cumulativeM
        )

        val label = when {
            score >= 88 -> "Peak Ride"
            score >= 75 -> "Strong Ride"
            score >= 60 -> "Solid Effort"
            score >= 45 -> "Warm-Up Pace"
            else -> "Recovery Spin"
        }

        val tips = buildTips(
            stopCount = stopCount,
            dropCount = dropCount,
            surgeCount = surgeCount,
            consistencyPct = consistencyPct,
            bestKmSplitSec = bestKmSplitSec,
            targetSpeedKmh = settings.targetSpeedKmh,
            avgMovingSpeedKmh = avgMovingSpeedKmh
        )

        val ride = RideEntity(
            title = title,
            startTimeMs = startTimeMs,
            endTimeMs = endTimeMs,
            totalDistanceMeters = cumulativeM,
            movingTimeMs = movingTimeMs,
            stoppedTimeMs = stoppedTimeMs,
            avgMovingSpeedKmh = avgMovingSpeedKmh,
            maxSpeedKmh = maxSpeedKmh,
            bestKmSplitSec = bestKmSplitSec,
            performanceScore = score,
            targetSpeedKmh = settings.targetSpeedKmh,
            baselineUsedKmh = baselineKmh,
            stopCount = stopCount,
            dropCount = dropCount,
            surgeCount = surgeCount,
            consistencyPct = consistencyPct,
            isDemo = isDemo
        )

        return AnalyzedRide(
            ride = ride,
            trackPoints = trackPoints,
            events = events,
            kmSplits = kmSplits,
            performanceLabel = label,
            performanceTips = tips
        )
    }

    private fun detectStops(
        points: List<TrackPointEntity>,
        settings: AnalyzerSettings
    ): List<RideEventEntity> {
        val result = mutableListOf<RideEventEntity>()
        var stopStartIdx: Int? = null

        fun flushStop(endIdx: Int) {
            val sIdx = stopStartIdx ?: return
            val start = points[sIdx]
            val end = points[endIdx]
            val durationSec = (end.timestampMs - start.timestampMs) / 1000L
            if (durationSec >= settings.minStopDurationSec) {
                val mins = durationSec / 60
                val secs = durationSec % 60
                val durText = if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
                val kmMark = "%.2f".format(start.cumulativeDistanceM / 1000.0)
                result.add(
                    RideEventEntity(
                        rideId = 0,
                        type = RideEventType.WATER_BREAK.name,
                        startTimeMs = start.timestampMs,
                        endTimeMs = end.timestampMs,
                        durationSec = durationSec,
                        startDistanceM = start.cumulativeDistanceM,
                        endDistanceM = end.cumulativeDistanceM,
                        latitude = start.latitude,
                        longitude = start.longitude,
                        avgSpeedKmh = 0.0,
                        peakSpeedKmh = 0.0,
                        note = "Water break / stop for $durText at $kmMark km"
                    )
                )
            }
            stopStartIdx = null
        }

        for (i in points.indices) {
            if (points[i].speedKmh < settings.stopSpeedThresholdKmh) {
                if (stopStartIdx == null) stopStartIdx = i
            } else {
                flushStop(i)
            }
        }
        if (stopStartIdx != null) {
            flushStop(points.lastIndex)
        }
        return result
    }

    private fun detectSpeedSegments(
        points: List<TrackPointEntity>,
        smoothed: DoubleArray,
        baselineKmh: Double,
        settings: AnalyzerSettings
    ): List<RideEventEntity> {
        val dropThreshold = baselineKmh * (1.0 - settings.dropDeltaRatio)
        val surgeThreshold = baselineKmh * (1.0 + settings.surgeDeltaRatio)
        val events = mutableListOf<RideEventEntity>()

        var currentType: RideEventType? = null
        var segStartIdx = 0

        fun flushSegment(endIdx: Int) {
            val type = currentType ?: return
            val s = points[segStartIdx]
            val e = points[endIdx]
            val durationSec = (e.timestampMs - s.timestampMs) / 1000L
            if (durationSec >= settings.minSegmentDurationSec) {
                val slice = points.subList(segStartIdx, endIdx + 1)
                val avgSpd = slice.map { it.speedKmh }.average()
                val peakSpd = if (type == RideEventType.SPEED_SURGE) {
                    slice.maxOf { it.speedKmh }
                } else {
                    slice.minOf { it.speedKmh }
                }
                val mid = slice[slice.size / 2]
                val kmStart = "%.2f".format(s.cumulativeDistanceM / 1000.0)
                val kmEnd = "%.2f".format(e.cumulativeDistanceM / 1000.0)
                val note = if (type == RideEventType.SPEED_SURGE) {
                    "Speed surge to %.1f km/h (avg %.1f) • $kmStart–$kmEnd km".format(peakSpd, avgSpd)
                } else {
                    "Speed dropped to %.1f km/h (avg %.1f) • $kmStart–$kmEnd km".format(peakSpd, avgSpd)
                }
                events.add(
                    RideEventEntity(
                        rideId = 0,
                        type = type.name,
                        startTimeMs = s.timestampMs,
                        endTimeMs = e.timestampMs,
                        durationSec = durationSec,
                        startDistanceM = s.cumulativeDistanceM,
                        endDistanceM = e.cumulativeDistanceM,
                        latitude = mid.latitude,
                        longitude = mid.longitude,
                        avgSpeedKmh = avgSpd,
                        peakSpeedKmh = peakSpd,
                        note = note
                    )
                )
            }
            currentType = null
        }

        for (i in points.indices) {
            val spd = smoothed[i]
            val nextType: RideEventType? = when {
                spd < settings.stopSpeedThresholdKmh -> null
                spd <= dropThreshold -> RideEventType.SPEED_DROP
                spd >= surgeThreshold -> RideEventType.SPEED_SURGE
                else -> null
            }

            if (nextType != currentType) {
                if (currentType != null) flushSegment(max(segStartIdx, i - 1))
                if (nextType != null) {
                    currentType = nextType
                    segStartIdx = i
                }
            }
        }
        if (currentType != null) {
            flushSegment(points.lastIndex)
        }
        return events
    }

    private fun computeKmSplits(
        points: List<TrackPointEntity>,
        stopThresholdKmh: Double
    ): List<KmSplitEntity> {
        if (points.size < 2 || points.last().cumulativeDistanceM < 50.0) return emptyList()

        val splits = mutableListOf<KmSplitEntity>()
        var nextKm = 1
        var splitStartTimeMs = points.first().timestampMs
        var splitStartDistM = 0.0
        var splitMovingMs = 0L
        var splitStoppedMs = 0L

        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val segDist = (cur.cumulativeDistanceM - prev.cumulativeDistanceM).coerceAtLeast(0.0)
            val segDtMs = (cur.timestampMs - prev.timestampMs).coerceAtLeast(0L)
            val isStopped = cur.speedKmh < stopThresholdKmh

            var consumedDist = 0.0
            var consumedMs = 0L

            while (prev.cumulativeDistanceM + segDist >= nextKm * 1000.0 && segDist > 0.0) {
                val targetDist = nextKm * 1000.0
                val distToBoundary = (targetDist - prev.cumulativeDistanceM).coerceAtLeast(0.0)
                val frac = (distToBoundary / segDist).coerceIn(0.0, 1.0)
                val boundaryTimeMs = prev.timestampMs + (segDtMs * frac).toLong()
                val sliceMs = (boundaryTimeMs - (prev.timestampMs + consumedMs)).coerceAtLeast(0L)
                val sliceDist = (targetDist - (prev.cumulativeDistanceM + consumedDist)).coerceAtLeast(0.0)

                if (isStopped) splitStoppedMs += sliceMs else splitMovingMs += sliceMs

                val totalSec = ((boundaryTimeMs - splitStartTimeMs).coerceAtLeast(1L)) / 1000.0
                val avgSpeedKmh = (1000.0 / totalSec) * 3.6
                splits.add(
                    KmSplitEntity(
                        rideId = 0,
                        kmNumber = nextKm,
                        durationSec = totalSec,
                        avgSpeedKmh = avgSpeedKmh,
                        movingTimeSec = splitMovingMs / 1000.0,
                        stoppedTimeSec = splitStoppedMs / 1000.0,
                        isPartial = false,
                        distanceMeters = 1000.0
                    )
                )

                splitStartTimeMs = boundaryTimeMs
                splitStartDistM = targetDist
                splitMovingMs = 0L
                splitStoppedMs = 0L
                consumedDist += sliceDist
                consumedMs += sliceMs
                nextKm++
            }

            val remMs = (segDtMs - consumedMs).coerceAtLeast(0L)
            if (isStopped) splitStoppedMs += remMs else splitMovingMs += remMs
        }

        // Trailing partial km (if >= 100 m)
        val remainingDist = points.last().cumulativeDistanceM - splitStartDistM
        if (remainingDist >= 100.0) {
            val totalSec = ((points.last().timestampMs - splitStartTimeMs).coerceAtLeast(1L)) / 1000.0
            val avgSpeedKmh = (remainingDist / totalSec) * 3.6
            splits.add(
                KmSplitEntity(
                    rideId = 0,
                    kmNumber = nextKm,
                    durationSec = totalSec,
                    avgSpeedKmh = avgSpeedKmh,
                    movingTimeSec = splitMovingMs / 1000.0,
                    stoppedTimeSec = splitStoppedMs / 1000.0,
                    isPartial = true,
                    distanceMeters = remainingDist
                )
            )
        }

        return splits
    }

    private fun computeConsistencyPct(movingSpeeds: List<Double>, baselineKmh: Double): Int {
        if (movingSpeeds.size < 3 || baselineKmh < 1.0) return 0
        val mean = movingSpeeds.average()
        val variance = movingSpeeds.map { (it - mean) * (it - mean) }.average()
        val stdDev = sqrt(variance)
        val cv = stdDev / baselineKmh
        return ((1.0 - (cv / 0.45)).coerceIn(0.0, 1.0) * 100.0).roundToInt()
    }

    private fun computePerformanceScore(
        avgMovingSpeedKmh: Double,
        baselineKmh: Double,
        targetSpeedKmh: Double?,
        consistencyPct: Int,
        movingTimeMs: Long,
        stoppedTimeMs: Long,
        dropCount: Int,
        surgeCount: Int,
        distanceM: Double
    ): Int {
        if (distanceM < 100.0 || movingTimeMs < 10_000L) return 0

        // 1. Pace vs target (or healthy cycling reference 18 km/h) - 35 pts
        val paceRef = targetSpeedKmh?.takeIf { it > 1.0 } ?: 18.0
        val paceScore = ((avgMovingSpeedKmh / paceRef).coerceIn(0.2, 1.15) / 1.0 * 35.0).coerceAtMost(35.0)

        // 2. Speed consistency - 35 pts
        val consistencyScore = (consistencyPct / 100.0) * 35.0

        // 3. Moving ratio (time riding vs stopped) - 20 pts
        val totalMs = (movingTimeMs + stoppedTimeMs).coerceAtLeast(1L)
        val movingRatio = movingTimeMs.toDouble() / totalMs.toDouble()
        val movingScore = movingRatio * 20.0

        // 4. Surge bonus / drop penalty - 10 pts
        val effortScore = (5.0 + surgeCount * 2.0 - dropCount * 1.2).coerceIn(0.0, 10.0)

        val total = paceScore + consistencyScore + movingScore + effortScore
        return total.roundToInt().coerceIn(0, 100)
    }

    private fun buildTips(
        stopCount: Int,
        dropCount: Int,
        surgeCount: Int,
        consistencyPct: Int,
        bestKmSplitSec: Double,
        targetSpeedKmh: Double?,
        avgMovingSpeedKmh: Double
    ): List<String> {
        val tips = mutableListOf<String>()
        if (targetSpeedKmh != null && targetSpeedKmh > 1.0) {
            val diff = avgMovingSpeedKmh - targetSpeedKmh
            if (diff >= 0) {
                tips.add("You beat your %.1f km/h target by %.1f km/h.".format(targetSpeedKmh, diff))
            } else {
                tips.add("Avg moving speed was %.1f km/h below your %.1f km/h target.".format(-diff, targetSpeedKmh))
            }
        }
        if (consistencyPct >= 78) {
            tips.add("Great pacing! You kept a very steady speed ($consistencyPct% consistency).")
        } else if (dropCount >= 2) {
            tips.add("You had $dropCount speed-drop zones. Check those map markers for hills or headwinds.")
        }
        if (surgeCount >= 1) {
            tips.add("Nice push! $surgeCount speed surge segment(s) recorded above baseline.")
        }
        if (bestKmSplitSec > 0) {
            val m = (bestKmSplitSec / 60).toInt()
            val s = (bestKmSplitSec % 60).toInt()
            tips.add("Fastest 1 km split: %d:%02d min.".format(m, s))
        }
        if (stopCount > 0) {
            tips.add("Logged $stopCount water break / stop(s) automatically.")
        }
        if (tips.isEmpty()) {
            tips.add("Keep riding to unlock personalized pacing insights.")
        }
        return tips
    }
}
