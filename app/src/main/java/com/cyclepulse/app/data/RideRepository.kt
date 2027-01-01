package com.cyclepulse.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class RideRepository(context: Context) {
    private val dao = RideDatabase.getInstance(context).rideDao()
    private val prefs = context.getSharedPreferences("cyclepulse_prefs", Context.MODE_PRIVATE)

    val rides: Flow<List<RideEntity>> = dao.observeAllRides()

    suspend fun saveAnalyzedRide(analyzed: AnalyzedRide): Long = withContext(Dispatchers.IO) {
        val rideId = dao.insertRide(analyzed.ride)
        if (analyzed.trackPoints.isNotEmpty()) {
            dao.insertTrackPoints(analyzed.trackPoints.map { it.copy(rideId = rideId) })
        }
        if (analyzed.events.isNotEmpty()) {
            dao.insertEvents(analyzed.events.map { it.copy(rideId = rideId) })
        }
        if (analyzed.kmSplits.isNotEmpty()) {
            dao.insertKmSplits(analyzed.kmSplits.map { it.copy(rideId = rideId) })
        }
        if (!analyzed.ride.isDemo) {
            dao.deleteDemoRides()
        }
        rideId
    }

    suspend fun loadFullRide(rideId: Long): AnalyzedRide? = withContext(Dispatchers.IO) {
        val ride = dao.getRideById(rideId) ?: return@withContext null
        val points = dao.getTrackPoints(rideId)
        val events = dao.getRideEvents(rideId)
        val splits = dao.getKmSplits(rideId)
        val label = when {
            ride.performanceScore >= 88 -> "Peak Ride"
            ride.performanceScore >= 75 -> "Strong Ride"
            ride.performanceScore >= 60 -> "Solid Effort"
            ride.performanceScore >= 45 -> "Warm-Up Pace"
            else -> "Recovery Spin"
        }
        val tips = mutableListOf<String>()
        if (ride.targetSpeedKmh != null && ride.targetSpeedKmh > 1.0) {
            val diff = ride.avgMovingSpeedKmh - ride.targetSpeedKmh
            if (diff >= 0) tips.add("Beat your %.1f km/h target by %.1f km/h.".format(ride.targetSpeedKmh, diff))
            else tips.add("Averaged %.1f km/h below your %.1f km/h target.".format(-diff, ride.targetSpeedKmh))
        }
        if (ride.consistencyPct >= 78) {
            tips.add("Great pacing consistency (${ride.consistencyPct}%).")
        } else if (ride.dropCount >= 2) {
            tips.add("${ride.dropCount} speed-drop zones detected — check red/amber markers on the map.")
        }
        if (ride.surgeCount >= 1) {
            tips.add("${ride.surgeCount} speed surge segment(s) recorded above baseline.")
        }
        if (ride.bestKmSplitSec > 0) {
            val m = (ride.bestKmSplitSec / 60).toInt()
            val s = (ride.bestKmSplitSec % 60).toInt()
            tips.add("Fastest 1 km split: %d:%02d min.".format(m, s))
        }
        if (ride.stopCount > 0) {
            tips.add("Detected ${ride.stopCount} water break / stop(s).")
        }
        AnalyzedRide(ride, points, events, splits, label, tips)
    }

    suspend fun deleteRide(rideId: Long) = withContext(Dispatchers.IO) {
        dao.deleteRide(rideId)
    }

    suspend fun deleteDemoRides() = withContext(Dispatchers.IO) {
        dao.deleteDemoRides()
    }

    fun getSettings(): AnalyzerSettings {
        val useTarget = prefs.getBoolean("use_target_speed", false)
        val target = prefs.getFloat("target_speed_kmh", 18.0f).toDouble()
        val minStop = prefs.getLong("min_stop_sec", 15L)
        val dropPct = prefs.getInt("drop_pct", 18)
        val surgePct = prefs.getInt("surge_pct", 18)
        return AnalyzerSettings(
            targetSpeedKmh = if (useTarget) target else null,
            stopSpeedThresholdKmh = 2.0,
            minStopDurationSec = minStop,
            dropDeltaRatio = dropPct / 100.0,
            surgeDeltaRatio = surgePct / 100.0,
            minSegmentDurationSec = 10L
        )
    }

    fun saveSettings(
        useTargetSpeed: Boolean,
        targetSpeedKmh: Double,
        minStopSec: Long,
        dropPct: Int,
        surgePct: Int
    ) {
        prefs.edit()
            .putBoolean("use_target_speed", useTargetSpeed)
            .putFloat("target_speed_kmh", targetSpeedKmh.toFloat())
            .putLong("min_stop_sec", minStopSec)
            .putInt("drop_pct", dropPct)
            .putInt("surge_pct", surgePct)
            .apply()
    }
}
