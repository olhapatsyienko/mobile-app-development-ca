package com.olha.ca1

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

class MapPickerActivity : AppCompatActivity() {
    private lateinit var map: MapView
    private var selectedPoint: GeoPoint? = null
    private var marker: Marker? = null
    private var chosenTitle: String = "Selected location"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_map_picker)

        map = findViewById(R.id.map)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)

        // missing extras mean a new trail: centre on Waterford and wait for a tap
        val hasPoint = intent.hasExtra("latitude") && intent.hasExtra("longitude")
        val lat = intent.getDoubleExtra("latitude", 52.245954)
        val lon = intent.getDoubleExtra("longitude", -7.139539)
        val start = GeoPoint(lat, lon)

        map.controller.setZoom(18.0)
        map.controller.setCenter(start)

        chosenTitle = intent.getStringExtra("title")?.takeIf { it.isNotBlank() }
            ?: "Selected location"

        showExistingMarkers()
        if (hasPoint) {
            setSelectedPoint(start)
        }

        val receiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                setSelectedPoint(point)
                return true
            }

            override fun longPressHelper(point: GeoPoint): Boolean {
                setSelectedPoint(point)
                return true
            }
        }
        map.overlays.add(MapEventsOverlay(receiver))

        findViewById<Button>(R.id.confirmLocationButton).setOnClickListener {
            val point = selectedPoint ?: return@setOnClickListener
            val result = intent
                .putExtra("latitude", point.latitude)
                .putExtra("longitude", point.longitude)

            setResult(Activity.RESULT_OK, result)
            finish()
        }
    }

    private fun setSelectedPoint(point: GeoPoint) {
        selectedPoint = point

        if (marker == null) {
            val chosen = Marker(map).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                ContextCompat.getDrawable(this@MapPickerActivity, R.drawable.ic_chosen_pin)?.let {
                    setIcon(it)
                }
            }
            marker = chosen
            // keep the tap overlay above the pin so a later tap still moves it
            val eventsIndex = map.overlays.indexOfFirst { it is MapEventsOverlay }
            if (eventsIndex >= 0) {
                map.overlays.add(eventsIndex, chosen)
            } else {
                map.overlays.add(chosen)
            }
        }

        marker?.position = point
        marker?.title = chosenTitle
        map.invalidate()
    }

    override fun onResume() {
        super.onResume()
        map.onResume()
    }

    override fun onPause() {
        map.onPause()
        super.onPause()
    }

    private fun showExistingMarkers() {
        val editingId = intent.getLongExtra("id", -1L)

        AppData.trails.findAll().forEach { trail ->
            val latitude = trail.latitude ?: return@forEach
            val longitude = trail.longitude ?: return@forEach
            if (trail.id == editingId) return@forEach

            val trailMarker = Marker(map).apply {
                position = GeoPoint(latitude, longitude)
                title = trail.name
                snippet = trail.description
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
            map.overlays.add(trailMarker)
        }

        map.invalidate()
    }
}