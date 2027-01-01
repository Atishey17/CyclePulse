package com.cyclepulse.app.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class GpsPhase {
    PERMISSION_NEEDED,
    GPS_DISABLED,
    SEARCHING,
    APPROX_LOCKED, // Network/fused fix acquired while waiting for satellite GPS
    LOCKED         // High-accuracy GPS fix acquired
}

data class GpsStatusSnapshot(
    val phase: GpsPhase = GpsPhase.SEARCHING,
    val accuracyM: Float? = null,
    val lastFixTimeMs: Long? = null,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val provider: String? = null
)

/**
 * Starts acquiring location as soon as the app opens.
 * Uses GPS_PROVIDER plus FUSED/NETWORK assist so the app gets a fast initial
 * fix even indoors, then upgrades automatically to satellite GPS precision.
 */
class GpsWarmupManager(context: Context) : LocationListener {
    private val appContext = context.applicationContext
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _status = MutableStateFlow(GpsStatusSnapshot())
    val status: StateFlow<GpsStatusSnapshot> = _status.asStateFlow()

    private var isListening = false
    private var bestAccuracyM: Float = Float.MAX_VALUE

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(): Boolean {
        return try {
            val gps = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val net = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            val fused = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER)
            } else false
            gps || net || fused
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasLocationPermission()) {
            _status.value = GpsStatusSnapshot(phase = GpsPhase.PERMISSION_NEEDED)
            stop()
            return
        }
        if (!isLocationEnabled()) {
            _status.value = GpsStatusSnapshot(phase = GpsPhase.GPS_DISABLED)
            stop()
            return
        }
        if (isListening) return

        bestAccuracyM = Float.MAX_VALUE

        // Seed immediately from the best recent cached location across providers.
        val cached = pickBestRecentLastKnown()
        if (cached != null) {
            applyLocation(cached)
        } else {
            _status.value = GpsStatusSnapshot(phase = GpsPhase.SEARCHING)
        }

        val providers = buildList {
            if (locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                locationManager.allProviders.contains(LocationManager.FUSED_PROVIDER)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (locationManager.allProviders.contains(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }

        var subscribedAny = false
        for (provider in providers) {
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.requestLocationUpdates(
                        provider,
                        1000L,
                        0f,
                        this,
                        Looper.getMainLooper()
                    )
                    subscribedAny = true
                }
            } catch (_: Exception) {
            }
        }

        if (subscribedAny) {
            isListening = true
        } else {
            _status.value = GpsStatusSnapshot(phase = GpsPhase.GPS_DISABLED)
        }
    }

    @SuppressLint("MissingPermission")
    private fun pickBestRecentLastKnown(): Location? {
        val now = System.currentTimeMillis()
        val candidates = mutableListOf<Location>()
        val names = buildList {
            add(LocationManager.GPS_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
        }
        for (name in names) {
            try {
                val loc = locationManager.getLastKnownLocation(name) ?: continue
                if ((now - loc.time) <= FRESH_FIX_MAX_AGE_MS) {
                    candidates.add(loc)
                }
            } catch (_: Exception) {
            }
        }
        return candidates.minByOrNull { if (it.hasAccuracy()) it.accuracy else 999f }
    }

    fun stop() {
        if (!isListening) return
        try {
            locationManager.removeUpdates(this)
        } catch (_: Exception) {
        }
        isListening = false
    }

    override fun onLocationChanged(location: Location) {
        applyLocation(location)
    }

    private fun applyLocation(location: Location) {
        val acc = if (location.hasAccuracy()) location.accuracy else null
        val isSatellite = location.provider == LocationManager.GPS_PROVIDER
        val isGoodGps = (isSatellite && (acc == null || acc <= MAX_GPS_ACCURACY_M)) ||
            (acc != null && acc <= 20f)

        // Never downgrade a fresh high-accuracy GPS fix to a coarser network fix.
        val current = _status.value
        val currentIsFreshGps = current.phase == GpsPhase.LOCKED &&
            current.lastFixTimeMs != null &&
            (System.currentTimeMillis() - current.lastFixTimeMs) < 15_000L
        if (currentIsFreshGps && !isGoodGps) {
            return
        }

        if (acc != null && acc < bestAccuracyM) {
            bestAccuracyM = acc
        }

        _status.value = GpsStatusSnapshot(
            phase = if (isGoodGps) GpsPhase.LOCKED else GpsPhase.APPROX_LOCKED,
            accuracyM = acc,
            lastFixTimeMs = if (location.time > 0) location.time else System.currentTimeMillis(),
            lastLatitude = location.latitude,
            lastLongitude = location.longitude,
            provider = location.provider
        )
    }

    override fun onProviderEnabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER ||
            provider == LocationManager.NETWORK_PROVIDER
        ) {
            start()
        }
    }

    override fun onProviderDisabled(provider: String) {
        if (!isLocationEnabled()) {
            _status.value = GpsStatusSnapshot(phase = GpsPhase.GPS_DISABLED)
            stop()
        }
    }

    companion object {
        private const val MAX_GPS_ACCURACY_M = 35f
        private const val FRESH_FIX_MAX_AGE_MS = 120_000L
    }
}
