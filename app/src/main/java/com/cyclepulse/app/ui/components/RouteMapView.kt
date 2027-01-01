package com.cyclepulse.app.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cyclepulse.app.data.RideEventEntity
import com.cyclepulse.app.data.RideEventType
import com.cyclepulse.app.data.TrackPointEntity
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/**
 * Interactive OpenStreetMap view (zero API key needed) showing:
 * - Route polyline color-coded by speed vs baseline:
 *     Green = Surge (above baseline)
 *     Cyan  = Steady (near baseline)
 *     Amber = Drop (below baseline)
 *     Red   = Stopped / Water break
 * - Tappable markers for every water break, speed drop, and speed surge
 */
@Composable
fun RouteMapView(
    trackPoints: List<TrackPointEntity>,
    events: List<RideEventEntity>,
    baselineKmh: Double,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(290.dp)
        .clip(RoundedCornerShape(16.dp))
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            MapView(ctx).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                controller.setZoom(15.0)
            }
        },
        update = { map ->
            map.overlays.clear()
            if (trackPoints.size < 2) {
                map.invalidate()
                return@AndroidView
            }

            val ref = if (baselineKmh > 2.0) baselineKmh else trackPoints.map { it.speedKmh }.average()
            val dropLine = ref * 0.82
            val surgeLine = ref * 1.18

            // Draw contiguous color-coded segments
            var currentColor = segmentColor(trackPoints.first().speedKmh, dropLine, surgeLine)
            var currentPts = mutableListOf(GeoPoint(trackPoints.first().latitude, trackPoints.first().longitude))

            for (i in 1 until trackPoints.size) {
                val p = trackPoints[i]
                val gp = GeoPoint(p.latitude, p.longitude)
                val col = segmentColor(p.speedKmh, dropLine, surgeLine)
                if (col == currentColor) {
                    currentPts.add(gp)
                } else {
                    currentPts.add(gp)
                    val line = Polyline().apply {
                        setPoints(currentPts)
                        outlinePaint.color = currentColor
                        outlinePaint.strokeWidth = 10f
                    }
                    map.overlays.add(line)
                    currentColor = col
                    currentPts = mutableListOf(gp)
                }
            }
            if (currentPts.size >= 2) {
                val line = Polyline().apply {
                    setPoints(currentPts)
                    outlinePaint.color = currentColor
                    outlinePaint.strokeWidth = 10f
                }
                map.overlays.add(line)
            }

            // Start & Finish markers
            map.overlays.add(createDotMarker(map, trackPoints.first().latitude, trackPoints.first().longitude, AndroidColor.parseColor("#22D3EE"), "Start"))
            map.overlays.add(createDotMarker(map, trackPoints.last().latitude, trackPoints.last().longitude, AndroidColor.parseColor("#F1F5F9"), "Finish"))

            // Event markers
            for (ev in events) {
                val (color, title) = when (ev.type) {
                    RideEventType.WATER_BREAK.name -> AndroidColor.parseColor("#60A5FA") to "Water Break / Stop"
                    RideEventType.SPEED_DROP.name -> AndroidColor.parseColor("#FBBF24") to "Speed Drop"
                    else -> AndroidColor.parseColor("#34D399") to "Speed Surge"
                }
                val marker = Marker(map).apply {
                    position = GeoPoint(ev.latitude, ev.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    this.title = title
                    snippet = ev.note
                    icon = makeCircleDrawable(color, 28)
                }
                map.overlays.add(marker)
            }

            // Fit camera cleanly around route
            val minLat = trackPoints.minOf { it.latitude }
            val maxLat = trackPoints.maxOf { it.latitude }
            val minLon = trackPoints.minOf { it.longitude }
            val maxLon = trackPoints.maxOf { it.longitude }
            val box = BoundingBox(maxLat + 0.001, maxLon + 0.001, minLat - 0.001, minLon - 0.001)
            map.post {
                try {
                    map.zoomToBoundingBox(box, false, 48)
                } catch (_: Exception) {
                }
            }
            map.invalidate()
        }
    )
}

private fun segmentColor(speedKmh: Double, dropLine: Double, surgeLine: Double): Int {
    return when {
        speedKmh < 2.0 -> AndroidColor.parseColor("#F87171")       // Red: stopped
        speedKmh <= dropLine -> AndroidColor.parseColor("#FBBF24") // Amber: speed drop
        speedKmh >= surgeLine -> AndroidColor.parseColor("#34D399") // Green: speed surge
        else -> AndroidColor.parseColor("#22D3EE")                  // Cyan: steady
    }
}

private fun createDotMarker(map: MapView, lat: Double, lon: Double, color: Int, title: String): Marker {
    return Marker(map).apply {
        position = GeoPoint(lat, lon)
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        this.title = title
        icon = makeCircleDrawable(color, 24)
    }
}

private fun makeCircleDrawable(fillColor: Int, sizePx: Int): GradientDrawable {
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fillColor)
        setStroke(4, AndroidColor.WHITE)
        setSize(sizePx, sizePx)
    }
}
