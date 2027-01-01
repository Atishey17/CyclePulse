package com.cyclepulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyclepulse.app.BuildConfig
import com.cyclepulse.app.ui.MainViewModel
import com.cyclepulse.app.ui.theme.AccentAmber
import com.cyclepulse.app.ui.theme.AccentCyan
import com.cyclepulse.app.ui.theme.AccentGreen
import com.cyclepulse.app.ui.theme.AccentRed
import com.cyclepulse.app.ui.theme.BgDark
import com.cyclepulse.app.ui.theme.SurfaceDark
import com.cyclepulse.app.ui.theme.SurfaceElevated
import com.cyclepulse.app.ui.theme.TextPrimary
import com.cyclepulse.app.ui.theme.TextSecondary
import com.cyclepulse.app.update.UpdateState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val current by vm.settings.collectAsState()
    val updateState by vm.updateState.collectAsState()

    var useTarget by remember(current) { mutableStateOf(current.targetSpeedKmh != null) }
    var targetSpeed by remember(current) { mutableFloatStateOf((current.targetSpeedKmh ?: 18.0).toFloat()) }
    var minStopSec by remember(current) { mutableFloatStateOf(current.minStopDurationSec.toFloat()) }
    var dropPct by remember(current) { mutableFloatStateOf((current.dropDeltaRatio * 100).toFloat()) }
    var surgePct by remember(current) { mutableFloatStateOf((current.surgeDeltaRatio * 100).toFloat()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Text("Ride Detection Settings", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Use Target Speed Override", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(
                                "OFF = auto-uses each ride's average moving speed as baseline",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Switch(checked = useTarget, onCheckedChange = { useTarget = it })
                    }
                    if (useTarget) {
                        Spacer(Modifier.height(10.dp))
                        Text("Target Speed: %.1f km/h".format(targetSpeed), color = AccentCyan, fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = targetSpeed,
                            onValueChange = { targetSpeed = it },
                            valueRange = 8f..35f
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Minimum Water Break / Stop: ${minStopSec.roundToInt()} sec",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = minStopSec,
                        onValueChange = { minStopSec = it },
                        valueRange = 10f..90f
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Speed Drop Sensitivity: ${dropPct.roundToInt()}% below baseline",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = dropPct,
                        onValueChange = { dropPct = it },
                        valueRange = 10f..35f
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Speed Surge Sensitivity: ${surgePct.roundToInt()}% above baseline",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = surgePct,
                        onValueChange = { surgePct = it },
                        valueRange = 10f..35f
                    )
                }
            }

            // App Updates Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "App Updates",
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                        Text(
                            "v${BuildConfig.VERSION_NAME}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    when (val st = updateState) {
                        UpdateState.Idle -> {
                            Text(
                                "Check GitHub Releases for a newer version of CyclePulse.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        UpdateState.Checking -> {
                            Text("Checking for updates...", color = AccentCyan, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = AccentCyan,
                                trackColor = SurfaceElevated
                            )
                        }
                        UpdateState.UpToDate -> {
                            Text(
                                "You're on the latest version (v${BuildConfig.VERSION_NAME}).",
                                color = AccentGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        UpdateState.NotConfigured -> {
                            Text(
                                "Update URL is not configured yet.",
                                color = AccentAmber,
                                fontSize = 12.sp
                            )
                        }
                        is UpdateState.Available -> {
                            Text(
                                "New update available: v${st.info.versionName}",
                                color = AccentCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (st.info.releaseNotes.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(st.info.releaseNotes, color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                        is UpdateState.Downloading -> {
                            Text(
                                "Downloading v${st.info.versionName}... ${st.progressPct}%",
                                color = AccentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { st.progressPct / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = AccentCyan,
                                trackColor = SurfaceElevated
                            )
                        }
                        is UpdateState.ReadyToInstall -> {
                            Text(
                                "v${st.info.versionName} is downloaded and ready to install.",
                                color = AccentGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        is UpdateState.Error -> {
                            Text(st.message, color = AccentRed, fontSize = 12.sp)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    when (val st = updateState) {
                        is UpdateState.Available -> {
                            Button(
                                onClick = { vm.startUpdateDownload(st.info) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                            ) {
                                Text("Update Now", color = Color(0xFF06202A), fontWeight = FontWeight.Bold)
                            }
                        }
                        is UpdateState.ReadyToInstall -> {
                            Button(
                                onClick = { vm.installDownloadedUpdate(st.apkFile) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
                            ) {
                                Text("Install Update", color = Color(0xFF052E1E), fontWeight = FontWeight.Bold)
                            }
                        }
                        UpdateState.Checking, is UpdateState.Downloading -> Unit
                        else -> {
                            OutlinedButton(
                                onClick = { vm.checkForUpdatesManually() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    "Check for Updates",
                                    color = AccentCyan,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                vm.saveSettings(
                    useTargetSpeed = useTarget,
                    targetSpeedKmh = targetSpeed.toDouble(),
                    minStopSec = minStopSec.roundToInt().toLong(),
                    dropPct = dropPct.roundToInt(),
                    surgePct = surgePct.roundToInt()
                )
                onBack()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
        ) {
            Text(
                "Save Settings",
                color = Color(0xFF06202A),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}
