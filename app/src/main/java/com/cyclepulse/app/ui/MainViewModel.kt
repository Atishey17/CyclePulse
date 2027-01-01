package com.cyclepulse.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cyclepulse.app.analysis.DemoRideGenerator
import com.cyclepulse.app.analysis.RideAnalyzer
import com.cyclepulse.app.data.AnalyzedRide
import com.cyclepulse.app.data.AnalyzerSettings
import com.cyclepulse.app.data.RideEntity
import com.cyclepulse.app.data.RideRepository
import com.cyclepulse.app.tracking.GpsStatusSnapshot
import com.cyclepulse.app.tracking.GpsWarmupManager
import com.cyclepulse.app.tracking.LiveRideSnapshot
import com.cyclepulse.app.tracking.LiveRideState
import com.cyclepulse.app.update.AppUpdateInfo
import com.cyclepulse.app.update.AppUpdater
import com.cyclepulse.app.update.UpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = RideRepository(application)
    private val gpsWarmup = GpsWarmupManager(application)
    private val appUpdater = AppUpdater(application)

    val rides: StateFlow<List<RideEntity>> = repository.rides
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveState: StateFlow<LiveRideSnapshot> = LiveRideState.state
    val gpsStatus: StateFlow<GpsStatusSnapshot> = gpsWarmup.status
    val updateState: StateFlow<UpdateState> = appUpdater.state

    private var didAutoCheckUpdates = false

    private val _selectedRide = MutableStateFlow<AnalyzedRide?>(null)
    val selectedRide: StateFlow<AnalyzedRide?> = _selectedRide.asStateFlow()

    private val _settings = MutableStateFlow(repository.getSettings())
    val settings: StateFlow<AnalyzerSettings> = _settings.asStateFlow()

    fun hasLocationPermission(): Boolean = gpsWarmup.hasLocationPermission()

    fun startGpsWarmup() {
        if (!liveState.value.isTracking) {
            gpsWarmup.start()
        }
    }

    fun stopGpsWarmup() {
        gpsWarmup.stop()
    }

    fun checkForUpdatesOnOpen() {
        if (didAutoCheckUpdates) return
        didAutoCheckUpdates = true
        viewModelScope.launch {
            appUpdater.checkForUpdates(silent = true)
        }
    }

    fun checkForUpdatesManually() {
        viewModelScope.launch {
            appUpdater.checkForUpdates(silent = false)
        }
    }

    fun startUpdateDownload(info: AppUpdateInfo) {
        viewModelScope.launch {
            appUpdater.downloadAndInstall(info)
        }
    }

    fun installDownloadedUpdate(apkFile: java.io.File) {
        appUpdater.launchInstaller(apkFile)
    }

    fun dismissUpdate() {
        appUpdater.dismiss()
    }

    override fun onCleared() {
        gpsWarmup.stop()
        super.onCleared()
    }

    fun loadRide(rideId: Long) {
        viewModelScope.launch {
            _selectedRide.value = repository.loadFullRide(rideId)
        }
    }

    fun deleteRide(rideId: Long) {
        viewModelScope.launch {
            repository.deleteRide(rideId)
            if (_selectedRide.value?.ride?.id == rideId) {
                _selectedRide.value = null
            }
        }
    }

    fun deleteDemoRides() {
        viewModelScope.launch {
            repository.deleteDemoRides()
            if (_selectedRide.value?.ride?.isDemo == true) {
                _selectedRide.value = null
            }
        }
    }

    fun createDemoRide(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val demoPoints = DemoRideGenerator.generateLoop()
            val analyzed = RideAnalyzer.analyze(
                rawPoints = demoPoints,
                settings = repository.getSettings(),
                title = "Demo Loop Ride",
                isDemo = true
            )
            val id = repository.saveAnalyzedRide(analyzed)
            _selectedRide.value = repository.loadFullRide(id)
            onCreated(id)
        }
    }

    fun saveSettings(
        useTargetSpeed: Boolean,
        targetSpeedKmh: Double,
        minStopSec: Long,
        dropPct: Int,
        surgePct: Int
    ) {
        repository.saveSettings(useTargetSpeed, targetSpeedKmh, minStopSec, dropPct, surgePct)
        _settings.value = repository.getSettings()
    }
}
