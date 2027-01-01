package com.cyclepulse.app.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.cyclepulse.app.BuildConfig
import com.cyclepulse.app.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String = ""
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object NotConfigured : UpdateState
    data class Available(val info: AppUpdateInfo) : UpdateState
    data class Downloading(val info: AppUpdateInfo, val progressPct: Int) : UpdateState
    data class ReadyToInstall(val info: AppUpdateInfo, val apkFile: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Self-contained in-app updater:
 * 1. Fetches version.json from BuildConfig.UPDATE_MANIFEST_URL
 * 2. Compares versionCode with BuildConfig.VERSION_CODE
 * 3. Posts a system notification when a newer version is found
 * 4. Downloads the APK directly inside the app with progress
 * 5. Installs via FileProvider + Android package installer (no browser/store redirect)
 */
class AppUpdater(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("cyclepulse_updater", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    init {
        ensureNotificationChannel()
    }

    fun isConfigured(): Boolean = BuildConfig.UPDATE_MANIFEST_URL.isNotBlank()

    suspend fun checkForUpdates(silent: Boolean = false) = withContext(Dispatchers.IO) {
        val manifestUrl = BuildConfig.UPDATE_MANIFEST_URL.trim()
        if (manifestUrl.isEmpty()) {
            if (!silent) {
                _state.value = UpdateState.NotConfigured
            }
            return@withContext
        }

        if (!silent) {
            _state.value = UpdateState.Checking
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Cache-Control", "no-cache")
            }
            if (conn.responseCode !in 200..299) {
                if (!silent) _state.value = UpdateState.Error("Update server returned HTTP ${conn.responseCode}")
                return@withContext
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val remoteCode = json.getInt("versionCode")
            val remoteName = json.optString("versionName", remoteCode.toString())
            val apkUrl = json.getString("apkUrl")
            val notes = json.optString("releaseNotes", "")

            if (remoteCode > BuildConfig.VERSION_CODE && apkUrl.isNotBlank()) {
                val info = AppUpdateInfo(remoteCode, remoteName, apkUrl, notes)
                _state.value = UpdateState.Available(info)
                val lastNotified = prefs.getInt("last_notified_version_code", -1)
                if (lastNotified < remoteCode) {
                    showUpdateNotification(info)
                    prefs.edit().putInt("last_notified_version_code", remoteCode).apply()
                }
            } else if (!silent) {
                _state.value = UpdateState.UpToDate
            }
        } catch (e: Exception) {
            if (!silent) {
                _state.value = UpdateState.Error("Could not check for updates: ${e.message ?: "Network error"}")
            }
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadAndInstall(info: AppUpdateInfo) = withContext(Dispatchers.IO) {
        _state.value = UpdateState.Downloading(info, 0)
        val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val targetApk = File(updatesDir, "cyclepulse-v${info.versionCode}.apk")
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 30000
            }
            if (conn.responseCode !in 200..299) {
                _state.value = UpdateState.Error("Download failed (HTTP ${conn.responseCode})")
                return@withContext
            }

            val totalBytes = conn.contentLengthLong
            var downloadedBytes = 0L
            var lastPct = -1

            conn.inputStream.use { input ->
                FileOutputStream(targetApk).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                _state.value = UpdateState.Downloading(info, pct)
                            }
                        }
                    }
                    output.flush()
                }
            }

            _state.value = UpdateState.ReadyToInstall(info, targetApk)
            withContext(Dispatchers.Main) {
                launchInstaller(targetApk)
            }
        } catch (e: Exception) {
            _state.value = UpdateState.Error("Download failed: ${e.message ?: "Network error"}")
        } finally {
            conn?.disconnect()
        }
    }

    fun launchInstaller(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(permIntent)
            return
        }

        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(installIntent)
    }

    fun dismiss() {
        _state.value = UpdateState.Idle
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when a new CyclePulse update is ready to install"
            }
            val nm = appContext.getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun showUpdateNotification(info: AppUpdateInfo) {
        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_UPDATE, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            appContext,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val noteText = if (info.releaseNotes.isNotBlank()) {
            info.releaseNotes
        } else {
            "Tap to download and install CyclePulse v${info.versionName} right inside the app."
        }
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("CyclePulse v${info.versionName} is ready")
            .setContentText(noteText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(noteText))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        val nm = appContext.getSystemService(NotificationManager::class.java)
        try {
            nm?.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not yet granted on Android 13+
        }
    }

    companion object {
        const val CHANNEL_ID = "cyclepulse_updates_channel"
        const val NOTIFICATION_ID = 2001
        const val EXTRA_OPEN_UPDATE = "extra_open_update"
    }
}
