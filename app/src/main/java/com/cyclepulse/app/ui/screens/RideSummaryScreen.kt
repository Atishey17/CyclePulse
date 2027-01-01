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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cyclepulse.app.data.RideEventEntity
import com.cyclepulse.app.data.RideEventType
import com.cyclepulse.app.ui.MainViewModel
import com.cyclepulse.app.ui.components.FormatUtils
import com.cyclepulse.app.ui.components.RouteMapView
import com.cyclepulse.app.ui.components.SpeedChart
import com.cyclepulse.app.ui.theme.AccentAmber
import com.cyclepulse.app.ui.theme.AccentBlue
import com.cyclepulse.app.ui.theme.AccentCyan
import com.cyclepulse.app.ui.theme.AccentGreen
import com.cyclepulse.app.ui.theme.AccentRed
import com.cyclepulse.app.ui.theme.BgDark
import com.cyclepulse.app.ui.theme.BorderDark
import com.cyclepulse.app.ui.theme.SurfaceDark
import com.cyclepulse.app.ui.theme.TextPrimary
import com.cyclepulse.app.ui.theme.TextSecondary

@Composable
fun RideSummaryScreen(
    rideId: Long,
    vm: MainViewModel,
    onBack: () -> Unit
) {
    LaunchedEffect(rideId) { vm.loadRide(rideId) }
    val analyzed by vm.selectedRide.collectAsState()
    var isMapFullScreen by remember { mutableStateOf(false) }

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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Text("Ride Breakdown", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = {
                vm.deleteRide(rideId)
                onBack()
            }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete ride", tint = AccentRed)
            }
        }

        val data = analyzed
        if (data == null || data.ride.id != rideId) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading ride analytics...", color = TextSecondary)
            }
            return@Column
        }

        val ride = data.ride
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Performance Score Hero Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(data.performanceLabel, color = AccentGreen, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(FormatUtils.formatDateTime(ride.startTimeMs), color = TextSecondary, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Baseline: %.1f km/h %s".format(
                                    ride.baselineUsedKmh,
                                    if (ride.targetSpeedKmh != null) "(Target)" else "(Auto Avg)"
                                ),
                                color = AccentAmber,
                                fontSize = 12.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(AccentGreen.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${ride.performanceScore}", color = AccentGreen, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                                Text("/100", color = TextSecondary, fontSize = 10.sp)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SummaryStat("DISTANCE", FormatUtils.formatDistanceKm(ride.totalDistanceMeters), AccentCyan)
                        SummaryStat("AVG SPEED", FormatUtils.formatSpeed(ride.avgMovingSpeedKmh), TextPrimary)
                        SummaryStat("CONSISTENCY", "${ride.consistencyPct}%", AccentAmber)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SummaryStat("MOVING", FormatUtils.formatDurationMs(ride.movingTimeMs), AccentGreen)
                        SummaryStat("STOPPED", FormatUtils.formatDurationMs(ride.stoppedTimeMs), AccentBlue)
                        SummaryStat("BEST 1 KM", FormatUtils.formatSplitSec(ride.bestKmSplitSec), AccentCyan)
                    }

                    if (data.performanceTips.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = BorderDark)
                        Spacer(Modifier.height(8.dp))
                        data.performanceTips.forEach { tip ->
                            Text("• $tip", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }

            // Interactive OpenStreetMap Route
            Text("Route Map (Color-Coded by Speed)", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Box(modifier = Modifier.fillMaxWidth()) {
                RouteMapView(
                    trackPoints = data.trackPoints,
                    events = data.events,
                    baselineKmh = ride.baselineUsedKmh
                )
                IconButton(
                    onClick = { isMapFullScreen = true },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(BgDark.copy(alpha = 0.78f))
                ) {
                    Icon(
                        Icons.Rounded.OpenInFull,
                        contentDescription = "Expand map",
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (isMapFullScreen) {
                Dialog(
                    onDismissRequest = { isMapFullScreen = false },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(BgDark)
                    ) {
                        RouteMapView(
                            trackPoints = data.trackPoints,
                            events = data.events,
                            baselineKmh = ride.baselineUsedKmh,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Floating top bar
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = BgDark.copy(alpha = 0.88f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        ride.title,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        "${FormatUtils.formatDistanceKm(ride.totalDistanceMeters)} • ${FormatUtils.formatSpeed(ride.avgMovingSpeedKmh)} avg",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                IconButton(
                                    onClick = { isMapFullScreen = false },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceDark)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close full screen map",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        // Floating bottom legend
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 20.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = BgDark.copy(alpha = 0.88f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                LegendDot("Steady", AccentCyan)
                                LegendDot("Surge", AccentGreen)
                                LegendDot("Drop", AccentAmber)
                                LegendDot("Stop", AccentRed)
                                LegendDot("Water", AccentBlue)
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LegendDot("Steady", AccentCyan)
                LegendDot("Surge", AccentGreen)
                LegendDot("Drop", AccentAmber)
                LegendDot("Stop", AccentRed)
                LegendDot("Water Break", AccentBlue)
            }

            // Speed Chart
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Speed Profile vs Baseline", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    SpeedChart(points = data.trackPoints, baselineKmh = ride.baselineUsedKmh)
                }
            }

            // 1 KM Splits Table
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("1 km Split Times", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    if (data.kmSplits.isEmpty()) {
                        Text("Ride at least 100 m to generate splits.", color = TextSecondary, fontSize = 13.sp)
                    } else {
                        data.kmSplits.forEach { split ->
                            val label = if (split.isPartial) {
                                "KM ${split.kmNumber} (%.2f km)".format(split.distanceMeters / 1000.0)
                            } else {
                                "KM ${split.kmNumber}"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, color = TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                Text(FormatUtils.formatSplitSec(split.durationSec), color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(FormatUtils.formatSpeed(split.avgSpeedKmh), color = TextSecondary, fontSize = 13.sp)
                            }
                            HorizontalDivider(color = BorderDark.copy(alpha = 0.5f))
                        }
                    }
                }
            }

            // Events: Water Breaks, Speed Drops, Speed Surges
            EventSection(
                title = "Water Breaks & Stops (${ride.stopCount})",
                emptyText = "No extended stops detected.",
                events = data.events.filter { it.type == RideEventType.WATER_BREAK.name },
                accent = AccentBlue,
                icon = Icons.Rounded.WaterDrop
            )
            EventSection(
                title = "Couldn't Keep Constant Speed (${ride.dropCount})",
                emptyText = "No significant speed drops detected — nice steady riding!",
                events = data.events.filter { it.type == RideEventType.SPEED_DROP.name },
                accent = AccentAmber,
                icon = Icons.Rounded.TrendingDown
            )
            EventSection(
                title = "Speed Surges (${ride.surgeCount})",
                emptyText = "No extended surges above baseline detected.",
                events = data.events.filter { it.type == RideEventType.SPEED_SURGE.name },
                accent = AccentGreen,
                icon = Icons.Rounded.TrendingUp
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color) {
    Column {
        Text(label, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, color = TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun EventSection(
    title: String,
    emptyText: String,
    events: List<RideEventEntity>,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Spacer(Modifier.height(8.dp))
            if (events.isEmpty()) {
                Text(emptyText, color = TextSecondary, fontSize = 12.sp)
            } else {
                events.forEach { ev ->
                    Text("• ${ev.note} (${ev.durationSec}s)", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                }
            }
        }
    }
}
