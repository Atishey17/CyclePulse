package com.cyclepulse.app.tracking

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.cyclepulse.app.MainActivity
import com.cyclepulse.app.analysis.GeoMath
import com.cyclepulse.app.analysis.RideAnalyzer
import com.cyclepulse.app.data.RawTrackPoint
import com.cyclepulse.app.data.RideRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground GPS tracking service that keeps recording accurately even when
 * the phone screen is locked in your pocket or mounted on the handlebar.
 */
class RideTrackingService : Service(), LocationListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private lateinit var locationManager: LocationManager
    private lateinit var repository: RideRepository
    private var kmAnnouncer: KmVoiceAnnouncer? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val rawPoints = mutableListOf<RawTrackPoint>()
    private var startTimeMs = 0L
    private var cumulativeDistM = 0.0
    private var movingTimeMs = 0L
    private var stoppedTimeMs = 0L
    private var lastFixTimeMs = 0L
    private var lastLocation: Location? = null
    private var currentKmStartTimeMs = 0L
    private var nextKmMark = 1
    private var lastKmSplitSec = 0.0
    private var isPaused = false
    private var isManualWaterBreak = false
    private var waterBreakCount = 0

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        repository = RideRepository(this)
        kmAnnouncer = KmVoiceAnnouncer(this, serviceScope)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startTracking()
            ACTION_PAUSE -> togglePause()
            ACTION_WATER_BREAK -> toggleManualWaterBreak()
            ACTION_STOP_AND_SAVE -> stopAndSave()
            ACTION_DISCARD -> discardRide()
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startTracking() {
        rawPoints.clear()
        startTimeMs = System.currentTimeMillis()
        currentKmStartTimeMs = startTimeMs
        lastFixTimeMs = 0L
        lastLocation = null
        cumulativeDistM = 0.0
        movingTimeMs = 0L
        stoppedTimeMs = 0L
        nextKmMark = 1
        lastKmSplitSec = 0.0
        isPaused = false
        isManualWaterBreak = false
        waterBreakCount = 0

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CyclePulse::RideLock").apply {
            acquire(6 * 60 * 60 * 1000L) // max 6 hours safety timeout
        }

        val warmFix = try {
            locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        } catch (_: Exception) {
            null
        }
        val hasWarmFix = warmFix != null &&
            (System.currentTimeMillis() - warmFix.time) <= 30_000L &&
            (!warmFix.hasAccuracy() || warmFix.accuracy <= 35f)

        startForeground(
            NOTIFICATION_ID,
            buildNotification(if (hasWarmFix) "GPS locked — start pedaling!" else "Searching for GPS...")
        )
        LiveRideState.update {
            it.copy(
                isTracking = true,
                isPaused = false,
                isManualWaterBreak = false,
                speedStatus = if (hasWarmFix) "READY" else "SEARCHING GPS",
                gpsAccuracyM = if (hasWarmFix && warmFix!!.hasAccuracy()) warmFix.accuracy else 0f,
                livePoints = emptyList()
            )
        }

        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                1000L,
                1.0f,
                this,
                Looper.getMainLooper()
            )
        } catch (_: Exception) {
        }

        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (LiveRideState.state.value.isTracking) {
                val now = System.currentTimeMillis()
                LiveRideState.update {
                    it.copy(
                        elapsedMs = now - startTimeMs,
                        currentKmElapsedSec = ((now - currentKmStartTimeMs).coerceAtLeast(0L)) / 1000.0
                    )
                }
                delay(1000L)
            }
        }
    }

    private fun togglePause() {
        isPaused = !isPaused
        LiveRideState.update {
            it.copy(isPaused = isPaused, speedStatus = if (isPaused) "PAUSED" else "RESUMED")
        }
        updateNotification(if (isPaused) "Ride paused" else "Tracking ride...")
    }

    private fun toggleManualWaterBreak() {
        isManualWaterBreak = !isManualWaterBreak
        if (isManualWaterBreak) {
            waterBreakCount++
        }
        LiveRideState.update {
            it.copy(
                isManualWaterBreak = isManualWaterBreak,
                waterBreakCount = waterBreakCount,
                speedStatus = if (isManualWaterBreak) "WATER BREAK" else "RESUMED"
            )
        }
        updateNotification(if (isManualWaterBreak) "Water break active" else "Back on the road!")
    }

    private fun stopAndSave() {
        stopGpsAndTimer()
        val snapshotPoints = rawPoints.toList()
        val settings = repository.getSettings()
        LiveRideState.reset()

        serviceScope.launch(Dispatchers.IO) {
            if (snapshotPoints.size >= 2) {
                val analyzed = RideAnalyzer.analyze(
                    rawPoints = snapshotPoints,
                    settings = settings,
                    title = "Cycling Ride",
                    isDemo = false
                )
                repository.saveAnalyzedRide(analyzed)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun discardRide() {
        stopGpsAndTimer()
        rawPoints.clear()
        LiveRideState.reset()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopGpsAndTimer() {
        timerJob?.cancel()
        try {
            locationManager.removeUpdates(this)
        } catch (_: Exception) {
        }
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null
    }

    override fun onLocationChanged(location: Location) {
        if (isPaused) return
        if (location.hasAccuracy() && location.accuracy > 35f) return

        val now = if (location.time > 0) location.time else System.currentTimeMillis()
        val prev = lastLocation
        val dtMs = if (lastFixTimeMs > 0) (now - lastFixTimeMs).coerceAtLeast(0L) else 0L

        val speedKmh: Double = if (isManualWaterBreak) {
            0.0
        } else if (location.hasSpeed() && location.speed >= 0f) {
            (location.speed * 3.6).coerceAtLeast(0.0)
        } else if (prev != null && dtMs > 0) {
            val d = GeoMath.distanceMeters(prev.latitude, prev.longitude, location.latitude, location.longitude)
            (d / (dtMs / 1000.0)) * 3.6
        } else {
            0.0
        }

        if (prev != null && !isManualWaterBreak && dtMs > 0) {
            val segDist = GeoMath.distanceMeters(prev.latitude, prev.longitude, location.latitude, location.longitude)
            val impliedKmh = (segDist / (dtMs / 1000.0)) * 3.6
            if (speedKmh >= 2.0 && impliedKmh <= 75.0 && segDist >= 0.8) {
                cumulativeDistM += segDist
            }
            if (speedKmh < 2.0) stoppedTimeMs += dtMs else movingTimeMs += dtMs
        } else if (isManualWaterBreak && dtMs > 0) {
            stoppedTimeMs += dtMs
        }

        if (cumulativeDistM >= nextKmMark * 1000.0) {
            val completedKm = nextKmMark
            lastKmSplitSec = ((now - currentKmStartTimeMs).coerceAtLeast(1L)) / 1000.0
            currentKmStartTimeMs = now
            nextKmMark++
            kmAnnouncer?.announceKmCompleted(completedKm, lastKmSplitSec)
        }

        val point = RawTrackPoint(
            timestampMs = now,
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeM = location.altitude,
            speedKmh = speedKmh,
            accuracyM = if (location.hasAccuracy()) location.accuracy else 10f
        )
        rawPoints.add(point)
        lastLocation = location
        lastFixTimeMs = now

        val avgMovingKmh = if (movingTimeMs > 0) {
            (cumulativeDistM / (movingTimeMs / 1000.0)) * 3.6
        } else 0.0

        val settings = repository.getSettings()
        val baseline = settings.targetSpeedKmh?.takeIf { it > 1.0 } ?: avgMovingKmh
        val status = when {
            isManualWaterBreak -> "WATER BREAK"
            speedKmh < settings.stopSpeedThresholdKmh -> "STOPPED"
            baseline >= 4.0 && speedKmh >= baseline * (1.0 + settings.surgeDeltaRatio) -> "SURGE"
            baseline >= 4.0 && speedKmh <= baseline * (1.0 - settings.dropDeltaRatio) -> "DROP"
            else -> "STEADY"
        }

        LiveRideState.update {
            it.copy(
                currentSpeedKmh = speedKmh,
                avgMovingSpeedKmh = avgMovingKmh,
                totalDistanceM = cumulativeDistM,
                movingTimeMs = movingTimeMs,
                stoppedTimeMs = stoppedTimeMs,
                lastKmSplitSec = lastKmSplitSec,
                completedKmCount = nextKmMark - 1,
                speedStatus = status,
                gpsAccuracyM = point.accuracyM,
                livePoints = rawPoints.takeLast(120)
            )
        }

        val kmStr = "%.2f km".format(cumulativeDistM / 1000.0)
        val spdStr = "%.1f km/h".format(speedKmh)
        updateNotification("$kmStr • $spdStr • $status")
    }

    override fun onDestroy() {
        stopGpsAndTimer()
        kmAnnouncer?.release()
        kmAnnouncer = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active Cycling Ride",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Live GPS cycling telemetry notifications"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("CyclePulse Riding")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val CHANNEL_ID = "cyclepulse_ride_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.cyclepulse.app.START"
        const val ACTION_PAUSE = "com.cyclepulse.app.PAUSE"
        const val ACTION_WATER_BREAK = "com.cyclepulse.app.WATER_BREAK"
        const val ACTION_STOP_AND_SAVE = "com.cyclepulse.app.STOP_AND_SAVE"
        const val ACTION_DISCARD = "com.cyclepulse.app.DISCARD"

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, RideTrackingService::class.java).apply {
                this.action = action
            }
            if (action == ACTION_START && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
