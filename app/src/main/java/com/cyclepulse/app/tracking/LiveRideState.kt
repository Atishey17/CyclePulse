package com.cyclepulse.app.tracking

import com.cyclepulse.app.data.RawTrackPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveRideSnapshot(
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val isManualWaterBreak: Boolean = false,
    val currentSpeedKmh: Double = 0.0,
    val avgMovingSpeedKmh: Double = 0.0,
    val totalDistanceM: Double = 0.0,
    val elapsedMs: Long = 0L,
    val movingTimeMs: Long = 0L,
    val stoppedTimeMs: Long = 0L,
    val currentKmElapsedSec: Double = 0.0,
    val lastKmSplitSec: Double = 0.0,
    val completedKmCount: Int = 0,
    val waterBreakCount: Int = 0,
    val speedStatus: String = "READY", // READY, STEADY, SURGE, DROP, STOPPED, WATER BREAK
    val gpsAccuracyM: Float = 0f,
    val livePoints: List<RawTrackPoint> = emptyList()
)

object LiveRideState {
    private val _state = MutableStateFlow(LiveRideSnapshot())
    val state: StateFlow<LiveRideSnapshot> = _state.asStateFlow()

    fun update(transform: (LiveRideSnapshot) -> LiveRideSnapshot) {
        _state.value = transform(_state.value)
    }

    fun reset() {
        _state.value = LiveRideSnapshot()
    }
}
