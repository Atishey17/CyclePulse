package com.cyclepulse.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cyclepulse.app.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import com.cyclepulse.app.data.RideEntity
import com.cyclepulse.app.tracking.GpsPhase
import com.cyclepulse.app.tracking.GpsStatusSnapshot
import com.cyclepulse.app.tracking.RideTrackingService
import com.cyclepulse.app.update.UpdateState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.rounded.SystemUpdate
import com.cyclepulse.app.ui.MainViewModel
import com.cyclepulse.app.ui.components.FormatUtils
import com.cyclepulse.app.ui.theme.AccentAmber
import com.cyclepulse.app.ui.theme.AccentBlue
import com.cyclepulse.app.ui.theme.AccentCyan
import com.cyclepulse.app.ui.theme.AccentGreen
import com.cyclepulse.app.ui.theme.AccentRed
import com.cyclepulse.app.ui.theme.BgDark
import com.cyclepulse.app.ui.theme.BorderDark
import com.cyclepulse.app.ui.theme.SurfaceDark
import com.cyclepulse.app.ui.theme.SurfaceElevated
import com.cyclepulse.app.ui.theme.TextPrimary
import com.cyclepulse.app.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onStartLiveRide: () -> Unit,
    onOpenRide: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val rides by vm.rides.collectAsState()
    val live by vm.liveState.collectAsState()
    val gps by vm.gpsStatus.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val settings by vm.settings.collectAsState()

    var pendingStartRide by remember { mutableStateOf(false) }
    var askedPermissionOnOpen by rememberSaveable { mutableStateOf(false) }
    var showPermissionDeniedDialog by remember { mutableStateOf(false) }
    var permissionPermanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val fineGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineGranted || coarseGranted) {
            showPermissionDeniedDialog = false
            permissionPermanentlyDenied = false
            if (pendingStartRide) {
                pendingStartRide = false
                vm.stopGpsWarmup()
                RideTrackingService.sendAction(context, RideTrackingService.ACTION_START)
                onStartLiveRide()
            } else {
                vm.startGpsWarmup()
            }
        } else {
            pendingStartRide = false
            val activity = context as? Activity
            val canShowRationale = activity != null && (
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION) ||
                    ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_COARSE_LOCATION)
                )
            permissionPermanentlyDenied = !canShowRationale
            showPermissionDeniedDialog = true
            vm.startGpsWarmup() // updates status to PERMISSION_NEEDED
        }
    }

    fun locationPermissions(includeNotifications: Boolean): Array<String> = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (includeNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    // Start searching for GPS as soon as the app opens (or returns to foreground).
    DisposableEffect(lifecycleOwner, live.isTracking) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!live.isTracking) vm.startGpsWarmup()
                }
                Lifecycle.Event.ON_STOP -> {
                    vm.stopGpsWarmup()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (!live.isTracking) {
            vm.startGpsWarmup()
        } else {
            vm.stopGpsWarmup()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.stopGpsWarmup()
        }
    }

    // Request location permission once on launch if not already granted so GPS warmup begins right away.
    LaunchedEffect(Unit) {
        vm.checkForUpdatesOnOpen()
        if (!askedPermissionOnOpen && !vm.hasLocationPermission()) {
            askedPermissionOnOpen = true
            pendingStartRide = false
            permissionLauncher.launch(locationPermissions(includeNotifications = false))
        }
    }

    fun launchRide() {
        if (live.isTracking) {
            onStartLiveRide()
            return
        }
        pendingStartRide = true
        permissionLauncher.launch(locationPermissions(includeNotifications = true))
    }

    fun openAppSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    fun onGpsPillClick() {
        when (gps.phase) {
            GpsPhase.PERMISSION_NEEDED -> {
                showPermissionDeniedDialog = true
            }
            GpsPhase.GPS_DISABLED -> {
                try {
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                } catch (_: Exception) {
                }
            }
            else -> vm.startGpsWarmup()
        }
    }

    if (showPermissionDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedDialog = false },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            icon = {
                Icon(
                    Icons.Rounded.LocationOff,
                    contentDescription = null,
                    tint = AccentAmber,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text("Location Permission Needed", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Without location access, these CyclePulse features will not work:",
                        color = TextPrimary,
                        fontSize = 13.sp
                    )
                    Text("• Live GPS tracking, distance, and speedometer", fontSize = 13.sp)
                    Text("• Route map recording and color-coded speed path", fontSize = 13.sp)
                    Text("• Automatic 1 km splits, water breaks, speed drops, and surges", fontSize = 13.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "You can still explore Demo Ride and view previously saved rides.",
                        color = AccentCyan,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDeniedDialog = false
                        if (permissionPermanentlyDenied) {
                            openAppSettings()
                        } else {
                            pendingStartRide = false
                            permissionLauncher.launch(locationPermissions(includeNotifications = false))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                ) {
                    Text(
                        if (permissionPermanentlyDenied) "Open Settings" else "Grant Permission",
                        color = Color(0xFF06202A),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDeniedDialog = false }) {
                    Text("Not Now", color = TextSecondary)
                }
            }
        )
    }

    val latestRide = rides.firstOrNull()
    val previousRides = if (rides.size > 1) rides.drop(1) else emptyList()
    val hasCompletedRealRide = rides.any { !it.isDemo }
    val hasDemoRide = rides.any { it.isDemo }
    var selectedPeriod by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }

    LaunchedEffect(hasCompletedRealRide, hasDemoRide) {
        if (hasCompletedRealRide && hasDemoRide) {
            vm.deleteDemoRides()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))

        // Top App Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_cyclepulse_logo),
                    contentDescription = "CyclePulse logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "CyclePulse",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val modeText = if (settings.targetSpeedKmh != null) {
                        "Target %.1f km/h".format(settings.targetSpeedKmh)
                    } else {
                        "Auto baseline mode"
                    }
                    Text(modeText, color = TextSecondary, fontSize = 11.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                GpsStatusPill(gps = gps, isTracking = live.isTracking, onClick = ::onGpsPillClick)
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (!live.isTracking && (gps.phase == GpsPhase.PERMISSION_NEEDED || gps.phase == GpsPhase.GPS_DISABLED)) {
            val isPerm = gps.phase == GpsPhase.PERMISSION_NEEDED
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = ::onGpsPillClick),
                shape = RoundedCornerShape(12.dp),
                color = (if (isPerm) AccentAmber else AccentRed).copy(alpha = 0.14f),
                border = BorderStroke(1.dp, (if (isPerm) AccentAmber else AccentRed).copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isPerm) Icons.Rounded.LocationOff else Icons.Rounded.GpsOff,
                            contentDescription = null,
                            tint = if (isPerm) AccentAmber else AccentRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isPerm) {
                                "Location denied: live tracking, map & splits are disabled."
                            } else {
                                "Location is turned off. Tap to enable GPS."
                            },
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isPerm) "Fix" else "Enable",
                        color = if (isPerm) AccentAmber else AccentRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // In-app update banner (shown only when a newer version is available/downloading/ready)
        when (val st = updateState) {
            is UpdateState.Available -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = AccentCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Update Available: v${st.info.versionName}",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                if (st.info.releaseNotes.isNotBlank()) {
                                    Text(st.info.releaseNotes, color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                            TextButton(onClick = { vm.dismissUpdate() }) {
                                Text("Later", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { vm.startUpdateDownload(st.info) },
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                        ) {
                            Text("Update Now", color = Color(0xFF06202A), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
            is UpdateState.Downloading -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Downloading v${st.info.versionName}... ${st.progressPct}%",
                            color = TextPrimary,
                            fontSize = 13.sp,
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
                }
            }
            is UpdateState.ReadyToInstall -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = AccentGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "v${st.info.versionName} downloaded!",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Button(
                            onClick = { vm.installDownloadedUpdate(st.apkFile) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
                        ) {
                            Text("Install", color = Color(0xFF052E1E), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
            else -> Unit
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Latest Ride Card right at the top
            item(key = "latest_ride") {
                if (latestRide != null) {
                    LatestRideHeroCard(
                        ride = latestRide,
                        onClick = { onOpenRide(latestRide.id) }
                    )
                } else {
                    EmptyLatestRideCard()
                }
            }

            // Primary Action Row
            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = ::launchRide,
                        modifier = Modifier
                            .weight(if (hasCompletedRealRide) 1f else 1.4f)
                            .height(54.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF06202A)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (live.isTracking) "Resume Live Ride" else "Start Ride",
                            color = Color(0xFF06202A),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                    if (!hasCompletedRealRide) {
                        OutlinedButton(
                            onClick = { vm.createDemoRide(onOpenRide) },
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BorderDark)
                        ) {
                            Text(
                                "Demo Ride",
                                color = AccentCyan,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            // Weekly / Monthly / Total riding & resting stats
            item(key = "stats") {
                PeriodStatsCard(
                    rides = rides,
                    selectedPeriod = selectedPeriod,
                    onSelectPeriod = { selectedPeriod = it },
                    onOpenRide = onOpenRide
                )
            }

            // Previous / All Rides list
            if (previousRides.isNotEmpty()) {
                item(key = "previous_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Previous Rides",
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${previousRides.size} older",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                items(previousRides, key = { it.id }) { ride ->
                    RideHistoryCard(ride = ride, onClick = { onOpenRide(ride.id) })
                }
            } else if (rides.size == 1) {
                item(key = "only_one_ride_note") {
                    Text(
                        "Only 1 ride recorded so far — it's featured above.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GpsStatusPill(
    gps: GpsStatusSnapshot,
    isTracking: Boolean,
    onClick: () -> Unit
) {
    val label: String
    val color: Color
    val icon: ImageVector
    val shouldPulse: Boolean

    when {
        isTracking -> {
            label = "GPS Live"
            color = AccentGreen
            icon = Icons.Rounded.GpsFixed
            shouldPulse = false
        }
        gps.phase == GpsPhase.LOCKED -> {
            val acc = gps.accuracyM
            label = if (acc != null) "GPS ±%.0fm".format(acc) else "GPS Ready"
            color = AccentGreen
            icon = Icons.Rounded.GpsFixed
            shouldPulse = false
        }
        gps.phase == GpsPhase.APPROX_LOCKED -> {
            val acc = gps.accuracyM
            label = if (acc != null) "Near ±%.0fm".format(acc) else "Refining GPS…"
            color = AccentCyan
            icon = Icons.Rounded.GpsNotFixed
            shouldPulse = true
        }
        gps.phase == GpsPhase.SEARCHING -> {
            label = "Finding GPS…"
            color = AccentAmber
            icon = Icons.Rounded.GpsNotFixed
            shouldPulse = true
        }
        gps.phase == GpsPhase.GPS_DISABLED -> {
            label = "GPS Off"
            color = AccentRed
            icon = Icons.Rounded.GpsOff
            shouldPulse = false
        }
        else -> {
            label = "Allow GPS"
            color = AccentCyan
            icon = Icons.Rounded.GpsNotFixed
            shouldPulse = false
        }
    }

    val pulseAlpha = if (shouldPulse) {
        val transition = rememberInfiniteTransition(label = "gps_pulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse
            ),
            label = "gps_alpha"
        ).value
    } else {
        1f
    }

    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .alpha(pulseAlpha),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                color = color,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LatestRideHeroCard(ride: RideEntity, onClick: () -> Unit) {
    val scoreColor = if (ride.performanceScore >= 75) AccentGreen else AccentAmber
    val heroGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF152540),
            SurfaceDark
        )
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroGradient)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AccentCyan.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "LATEST RIDE",
                            color = AccentCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                    if (ride.isDemo) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceElevated)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "DEMO",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(scoreColor.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        "${ride.performanceScore} pts",
                        color = scoreColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        ride.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        FormatUtils.formatDateTime(ride.startTimeMs),
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Text(
                    FormatUtils.formatDistanceKm(ride.totalDistanceMeters),
                    color = TextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 26.sp
                )
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = BorderDark.copy(alpha = 0.7f))
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HeroMetric("AVG SPEED", FormatUtils.formatSpeed(ride.avgMovingSpeedKmh), AccentCyan)
                HeroMetric("MOVING TIME", FormatUtils.formatDurationMs(ride.movingTimeMs), TextPrimary)
                HeroMetric("BEST 1 KM", FormatUtils.formatSplitSec(ride.bestKmSplitSec), AccentGreen)
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TinyChip(Icons.Rounded.WaterDrop, "${ride.stopCount} breaks", AccentBlue)
                    TinyChip(Icons.Rounded.Speed, "${ride.dropCount} drops", AccentAmber)
                    TinyChip(Icons.Rounded.DirectionsBike, "${ride.surgeCount} surges", AccentGreen)
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = "Open ride summary",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyLatestRideCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, BorderDark.copy(alpha = 0.8f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AccentCyan.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    "READY TO RIDE",
                    color = AccentCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "No rides recorded yet",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "GPS starts locking automatically while you get ready. Tap Start Ride outdoors, or try Demo Ride to explore splits, map, and events.",
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            label,
            color = TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            color = color,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private enum class StatsPeriod(val label: String) {
    WEEK("Weekly"),
    MONTH("Monthly"),
    TOTAL("Total")
}

@Composable
private fun PeriodStatsCard(
    rides: List<RideEntity>,
    selectedPeriod: StatsPeriod,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onOpenRide: (Long) -> Unit
) {
    var showMonthlyCalendar by rememberSaveable { mutableStateOf(false) }
    var monthOffset by rememberSaveable { mutableStateOf(0) }
    var selectedDateKey by rememberSaveable { mutableStateOf<String?>(null) }

    val dayKeyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val monthTitleFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val selectedDateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    val displayedMonthCal = remember(monthOffset) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, monthOffset)
        }
    }

    val ridesByDateKey = remember(rides) {
        rides.groupBy { dayKeyFmt.format(it.startTimeMs) }
    }

    val periodStartMs = remember(selectedPeriod, monthOffset) {
        when (selectedPeriod) {
            StatsPeriod.WEEK -> {
                Calendar.getInstance().apply {
                    firstDayOfWeek = Calendar.MONDAY
                    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            StatsPeriod.MONTH -> displayedMonthCal.timeInMillis
            StatsPeriod.TOTAL -> 0L
        }
    }

    val periodEndMs = remember(selectedPeriod, monthOffset) {
        if (selectedPeriod == StatsPeriod.MONTH) {
            (displayedMonthCal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
        } else {
            Long.MAX_VALUE
        }
    }

    val filtered = remember(rides, periodStartMs, periodEndMs) {
        if (periodStartMs == 0L) rides
        else rides.filter { it.startTimeMs in periodStartMs until periodEndMs }
    }

    val totalRiddenMs = filtered.sumOf { it.movingTimeMs }
    val totalRestingMs = filtered.sumOf { it.stoppedTimeMs }
    val totalKm = filtered.sumOf { it.totalDistanceMeters } / 1000.0
    val avgScore = if (filtered.isNotEmpty()) filtered.map { it.performanceScore }.average().toInt() else 0

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BorderDark.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Period switcher tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BgDark)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatsPeriod.entries.forEach { period ->
                    val isSelected = period == selectedPeriod
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) SurfaceElevated else Color.Transparent)
                            .clickable {
                                onSelectPeriod(period)
                                if (period != StatsPeriod.MONTH) {
                                    showMonthlyCalendar = false
                                    selectedDateKey = null
                                }
                            }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            period.label,
                            color = if (isSelected) AccentCyan else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Time ridden vs time resting
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentGreen.copy(alpha = 0.10f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column {
                        Text(
                            "TIME RIDDEN",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            FormatUtils.formatDurationCompact(totalRiddenMs),
                            color = AccentGreen,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentBlue.copy(alpha = 0.10f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column {
                        Text(
                            "TIME RESTING",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            FormatUtils.formatDurationCompact(totalRestingMs),
                            color = AccentBlue,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = BorderDark.copy(alpha = 0.5f))
            Spacer(Modifier.height(10.dp))

            // Distance, rides count & avg score
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniStat("RIDES", "${filtered.size}", TextPrimary)
                MiniStat("DISTANCE", "%.1f km".format(totalKm), AccentCyan)
                MiniStat("AVG SCORE", if (avgScore > 0) "$avgScore" else "--", AccentAmber)
            }

            // Expandable monthly calendar button
            if (selectedPeriod == StatsPeriod.MONTH) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showMonthlyCalendar = !showMonthlyCalendar },
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceElevated.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, BorderDark.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (showMonthlyCalendar) "Hide Date Calendar" else "Expand by Date (${monthTitleFmt.format(displayedMonthCal.time)})",
                                color = AccentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            if (showMonthlyCalendar) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (showMonthlyCalendar) {
                    Spacer(Modifier.height(10.dp))
                    // Month navigation header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                monthOffset -= 1
                                selectedDateKey = null
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous month",
                                tint = TextPrimary
                            )
                        }
                        Text(
                            monthTitleFmt.format(displayedMonthCal.time),
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = {
                                if (monthOffset < 0) {
                                    monthOffset += 1
                                    selectedDateKey = null
                                }
                            },
                            enabled = monthOffset < 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next month",
                                tint = if (monthOffset < 0) TextPrimary else TextSecondary.copy(alpha = 0.3f)
                            )
                        }
                    }

                    // Day-of-week headers
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(d, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))

                    val daysInMonth = displayedMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    val firstDayOfWeekRaw = displayedMonthCal.get(Calendar.DAY_OF_WEEK) // Sun=1..Sat=7
                    val leadingBlanks = (firstDayOfWeekRaw + 5) % 7 // Mon=0..Sun=6
                    val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
                    val todayKey = remember { dayKeyFmt.format(Calendar.getInstance().time) }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (week in 0 until totalCells / 7) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (dow in 0 until 7) {
                                    val cellIndex = week * 7 + dow
                                    val dayNum = cellIndex - leadingBlanks + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val cellCal = (displayedMonthCal.clone() as Calendar).apply {
                                            set(Calendar.DAY_OF_MONTH, dayNum)
                                        }
                                        val key = dayKeyFmt.format(cellCal.time)
                                        val hasRides = ridesByDateKey.containsKey(key)
                                        val isSelected = selectedDateKey == key
                                        val isToday = key == todayKey

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    when {
                                                        isSelected -> AccentCyan
                                                        hasRides -> AccentGreen.copy(alpha = 0.16f)
                                                        isToday -> SurfaceElevated
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .clickable {
                                                    selectedDateKey = if (isSelected) null else key
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    "$dayNum",
                                                    color = when {
                                                        isSelected -> Color(0xFF06202A)
                                                        hasRides -> TextPrimary
                                                        else -> TextSecondary
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = if (hasRides || isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                                                )
                                                if (hasRides && !isSelected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(4.dp)
                                                            .clip(CircleShape)
                                                            .background(AccentGreen)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f).height(34.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Selected date's history
                    val activeKey = selectedDateKey
                    if (activeKey != null) {
                        val dayRides = ridesByDateKey[activeKey].orEmpty()
                        val displayDate = remember(activeKey) {
                            try {
                                val parsed = dayKeyFmt.parse(activeKey)
                                if (parsed != null) selectedDateFmt.format(parsed) else activeKey
                            } catch (_: Exception) {
                                activeKey
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = BorderDark.copy(alpha = 0.5f))
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                displayDate,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${dayRides.size} ride${if (dayRides.size == 1) "" else "s"}",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (dayRides.isEmpty()) {
                            Text(
                                "No rides recorded on this date.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                dayRides.forEach { ride ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenRide(ride.id) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = BgDark,
                                        border = BorderStroke(1.dp, BorderDark.copy(alpha = 0.6f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    if (ride.isDemo) "${ride.title} (Demo)" else ride.title,
                                                    color = TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${FormatUtils.formatDistanceKm(ride.totalDistanceMeters)} • ${FormatUtils.formatDurationCompact(ride.movingTimeMs)} ridden • ${FormatUtils.formatDurationCompact(ride.stoppedTimeMs)} rest",
                                                    color = TextSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Icon(
                                                Icons.Rounded.ChevronRight,
                                                contentDescription = "Open ride",
                                                tint = AccentCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            label,
            color = TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.height(2.dp))
        Text(value, color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RideHistoryCard(ride: RideEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BorderDark.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (ride.isDemo) "${ride.title} (Demo)" else ride.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(FormatUtils.formatDateTime(ride.startTimeMs), color = TextSecondary, fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        "${ride.performanceScore} pts",
                        color = if (ride.performanceScore >= 75) AccentGreen else AccentAmber,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    FormatUtils.formatDistanceKm(ride.totalDistanceMeters),
                    color = AccentCyan,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(FormatUtils.formatSpeed(ride.avgMovingSpeedKmh), color = TextPrimary, fontSize = 13.sp)
                Text("1km ${FormatUtils.formatSplitSec(ride.bestKmSplitSec)}", color = AccentGreen, fontSize = 13.sp)
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TinyChip(Icons.Rounded.WaterDrop, "${ride.stopCount} breaks", AccentBlue)
                TinyChip(Icons.Rounded.Speed, "${ride.dropCount} drops", AccentAmber)
                TinyChip(Icons.Rounded.DirectionsBike, "${ride.surgeCount} surges", AccentGreen)
            }
        }
    }
}

@Composable
private fun TinyChip(
    icon: ImageVector,
    text: String,
    color: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = TextSecondary, fontSize = 11.sp)
    }
}
