package com.olha.ca1

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

// a map of every trail that has coordinates. tapping a pin shows the name, tapping the name opens the trail.
class TrailMapActivity : AppCompatActivity() {
    private lateinit var map: MapView
    private lateinit var emptyMapText: TextView
    private var framedCount = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_trail_map)
        attachDrawer()

        map = findViewById(R.id.map)
        emptyMapText = findViewById(R.id.emptyMapText)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.ALWAYS)
        map.zoomController.display.setPositions(
            true,
            org.osmdroid.views.CustomZoomButtonsDisplay.HorizontalPosition.RIGHT,
            org.osmdroid.views.CustomZoomButtonsDisplay.VerticalPosition.BOTTOM
        )
        map.controller.setZoom(6.0)
        map.controller.setCenter(GeoPoint(53.4, -7.9))
        TrailRoutes.ensure(this) {
            if (!isDestroyed) showTrails()
        }
    }

    override fun onResume() {
        super.onResume()
        map.onResume()
        showTrails()
    }

    override fun onPause() {
        map.onPause()
        super.onPause()
    }

    private fun showTrails() {
        map.overlays.clear()
        val points = ArrayList<GeoPoint>()
        val bubble = TrailNameBubble(map) { id -> openTrail(id) }

        AppData.trails.findAll().forEach { trail ->
            val latitude = trail.latitude ?: return@forEach
            val longitude = trail.longitude ?: return@forEach
            val point = GeoPoint(latitude, longitude)
            points.add(point)

            val trailMarker = Marker(map).apply {
                position = point
                title = trail.name
                relatedObject = trail.id
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setPanToView(false)
                infoWindow = bubble
                setOnMarkerClickListener { marker, _ ->
                    marker.showInfoWindow()
                    true
                }
            }
            map.overlays.add(trailMarker)
        }

        emptyMapText.visibility = if (points.isEmpty()) View.VISIBLE else View.GONE
        if (points.isNotEmpty() && points.size != framedCount) {
            framedCount = points.size
            map.post {
                if (isDestroyed) return@post
                map.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, 100, 12.0, null)
            }
        }
        map.invalidate()
    }

    // the name bubble opens the trail. editing stays on the form, reached from there
    private fun openTrail(id: Long) {
        startActivity(
            Intent(this, TrailActivity::class.java).putExtra("id", id)
        )
    }
}