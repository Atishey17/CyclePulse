package com.cyclepulse.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class RideEventType {
    WATER_BREAK,
    SPEED_DROP,
    SPEED_SURGE
}

@Entity(tableName = "rides")
data class RideEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val totalDistanceMeters: Double,
    val movingTimeMs: Long,
    val stoppedTimeMs: Long,
    val avgMovingSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val bestKmSplitSec: Double,
    val performanceScore: Int,
    val targetSpeedKmh: Double?,
    val baselineUsedKmh: Double,
    val stopCount: Int,
    val dropCount: Int,
    val surgeCount: Int,
    val consistencyPct: Int,
    val isDemo: Boolean = false
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = RideEntity::class,
            parentColumns = ["id"],
            childColumns = ["rideId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("rideId")]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rideId: Long,
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double,
    val speedKmh: Double,
    val cumulativeDistanceM: Double,
    val accuracyM: Float
)

@Entity(
    tableName = "ride_events",
    foreignKeys = [
        ForeignKey(
            entity = RideEntity::class,
            parentColumns = ["id"],
            childColumns = ["rideId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("rideId")]
)
data class RideEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rideId: Long,
    val type: String, // RideEventType.name
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSec: Long,
    val startDistanceM: Double,
    val endDistanceM: Double,
    val latitude: Double,
    val longitude: Double,
    val avgSpeedKmh: Double,
    val peakSpeedKmh: Double,
    val note: String
)

@Entity(
    tableName = "km_splits",
    foreignKeys = [
        ForeignKey(
            entity = RideEntity::class,
            parentColumns = ["id"],
            childColumns = ["rideId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("rideId")]
)
data class KmSplitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rideId: Long,
    val kmNumber: Int,
    val durationSec: Double,
    val avgSpeedKmh: Double,
    val movingTimeSec: Double,
    val stoppedTimeSec: Double,
    val isPartial: Boolean = false,
    val distanceMeters: Double = 1000.0
)

/** Raw GPS sample captured during a ride before saving to Room. */
data class RawTrackPoint(
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double = 0.0,
    val speedKmh: Double,
    val accuracyM: Float = 5f
)

data class AnalyzerSettings(
    val targetSpeedKmh: Double? = null,      // Optional user override; null = auto baseline
    val stopSpeedThresholdKmh: Double = 2.0, // Below this = stopped
    val minStopDurationSec: Long = 15L,      // Minimum stop duration to log as a water break / stop
    val dropDeltaRatio: Double = 0.18,       // >18% below baseline = speed drop
    val surgeDeltaRatio: Double = 0.18,      // >18% above baseline = speed surge
    val minSegmentDurationSec: Long = 10L    // Avoid noisy 1-2s spikes
)

data class AnalyzedRide(
    val ride: RideEntity,
    val trackPoints: List<TrackPointEntity>,
    val events: List<RideEventEntity>,
    val kmSplits: List<KmSplitEntity>,
    val performanceLabel: String,
    val performanceTips: List<String>
)
