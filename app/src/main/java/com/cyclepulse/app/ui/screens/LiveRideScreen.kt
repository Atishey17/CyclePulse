package com.cyclepulse.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyclepulse.app.tracking.RideTrackingService
import com.cyclepulse.app.ui.MainViewModel
import com.cyclepulse.app.ui.components.FormatUtils
import com.cyclepulse.app.ui.theme.AccentAmber
import com.cyclepulse.app.ui.theme.AccentBlue
import com.cyclepulse.app.ui.theme.AccentCyan
import com.cyclepulse.app.ui.theme.AccentGreen
import com.cyclepulse.app.ui.theme.AccentRed
import com.cyclepulse.app.ui.theme.BgDark
import com.cyclepulse.app.ui.theme.SurfaceDark
import com.cyclepulse.app.ui.theme.TextPrimary
import com.cyclepulse.app.ui.theme.TextSecondary

@Composable
fun LiveRideScreen(
    vm: MainViewModel,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val live by vm.liveState.collectAsState()

    val statusColor = when (live.speedStatus) {
        "SURGE" -> AccentGreen
        "DROP" -> AccentAmber
        "WATER BREAK" -> AccentBlue
        "STOPPED", "PAUSED" -> AccentRed
        else -> AccentCyan
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))

        // Live status pill
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(statusColor.copy(alpha = 0.18f))
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            Text(
                live.speedStatus,
                color = statusColor,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        Spacer(Modifier.height(24.dp))

        // Giant handlebar-friendly speedometer
        Text(
            "%.1f".format(live.currentSpeedKmh),
            color = TextPrimary,
            fontSize = 86.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text("km/h", color = TextSecondary, fontSize = 18.sp)

        Spacer(Modifier.height(24.dp))

        // Metric grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiveStatCard("DISTANCE", FormatUtils.formatDistanceKm(live.totalDistanceM), AccentCyan, Modifier.weight(1f))
            LiveStatCard("AVG SPEED", FormatUtils.formatSpeed(live.avgMovingSpeedKmh), AccentGreen, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiveStatCard("MOVING TIME", FormatUtils.formatDurationMs(live.movingTimeMs), TextPrimary, Modifier.weight(1f))
            LiveStatCard("STOPPED", FormatUtils.formatDurationMs(live.stoppedTimeMs), AccentBlue, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiveStatCard(
                "CURRENT KM #${live.completedKmCount + 1}",
                FormatUtils.formatSplitSec(live.currentKmElapsedSec),
                AccentAmber,
                Modifier.weight(1f)
            )
            LiveStatCard(
                "LAST 1 KM SPLIT",
                FormatUtils.formatSplitSec(live.lastKmSplitSec),
                AccentGreen,
                Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            if (live.gpsAccuracyM > 0f) "GPS accuracy: ±%.0f m • Water breaks: %d".format(live.gpsAccuracyM, live.waterBreakCount)
            else "Waiting for GPS lock outdoors...",
            color = TextSecondary,
            fontSize = 12.sp
        )

        Spacer(Modifier.weight(1f))

        // One-tap Water Break button
        Button(
            onClick = { RideTrackingService.sendAction(context, RideTrackingService.ACTION_WATER_BREAK) },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (live.isManualWaterBreak) AccentGreen else AccentBlue
            )
        ) {
            Icon(Icons.Rounded.WaterDrop, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (live.isManualWaterBreak) "End Water Break & Ride" else "Water Break",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { RideTrackingService.sendAction(context, RideTrackingService.ACTION_PAUSE) },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    if (live.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = null,
                    tint = TextPrimary
                )
                Spacer(Modifier.width(6.dp))
                Text(if (live.isPaused) "Resume" else "Pause", color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = {
                    RideTrackingService.sendAction(context, RideTrackingService.ACTION_STOP_AND_SAVE)
                    onFinished()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Finish & Save", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun LiveStatCard(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = valueColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}
