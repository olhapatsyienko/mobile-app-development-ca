package com.olha.ca1

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.MarkerInfoWindow
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

class MapPickerActivity : AppCompatActivity() {
    private lateinit var map: MapView
    private var selectedPoint: GeoPoint? = null
    private var marker: Marker? = null
    private var chosenTitle: String = "Selected location"
    private var myLocation: MyLocationNewOverlay? = null

    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            val allowed = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (allowed) showMyLocation()
        }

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
        // under the trail pins, so a pin receives the tap and an empty spot still moves the chosen pin
        map.overlays.add(MapEventsOverlay(receiver))

        if (hasPoint) {
            setSelectedPoint(start)
        }
        showExistingMarkers()
        requestLocationIfNeeded()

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
        myLocation?.enableMyLocation()
    }

    override fun onPause() {
        myLocation?.disableMyLocation()
        map.onPause()
        super.onPause()
    }

    private fun requestLocationIfNeeded() {
        if (locationGranted()) {
            showMyLocation()
        } else {
            locationPermission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun locationGranted(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    // the person marker is drawn above the pins. a denied permission leaves the map unchanged
    private fun showMyLocation() {
        val overlay = myLocation ?: MyLocationNewOverlay(GpsMyLocationProvider(this), map).also {
            it.isOptionsMenuEnabled = false
            myLocation = it
            map.overlays.add(it)
        }
        overlay.enableMyLocation()

        // a passed-in point or a tap before the fix arrives, keeps the camera where it is
        if (selectedPoint != null) return
        overlay.runOnFirstFix {
            val point = overlay.myLocation ?: return@runOnFirstFix
            runOnUiThread {
                if (isDestroyed || selectedPoint != null) return@runOnUiThread
                map.controller.setCenter(point)
            }
        }
    }

    private fun showExistingMarkers() {
        val editingId = intent.getLongExtra("id", -1L)
        val bubble = TrailNameBubble(map) { id -> openTrail(id) }

        AppData.trails.findAll().forEach { trail ->
            val latitude = trail.latitude ?: return@forEach
            val longitude = trail.longitude ?: return@forEach
            if (trail.id == editingId) return@forEach

            val trailMarker = Marker(map).apply {
                position = GeoPoint(latitude, longitude)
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

        map.invalidate()
    }

    // leaves this map on the back stack
    private fun openTrail(id: Long) {
        startActivity(
            Intent(this, AddEditActivity::class.java).putExtra("id", id)
        )
    }
}

// osmdroid name bubble. a tap on the bubble opens the trail, a tap on the pin only shows the name
internal class TrailNameBubble(
    mapView: MapView,
    private val onOpenTrail: (Long) -> Unit
) : MarkerInfoWindow(org.osmdroid.library.R.layout.bonuspack_bubble, mapView) {

    init {
        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                val id = markerReference?.relatedObject as? Long
                close()
                if (id != null) onOpenTrail(id)
            }
            true
        }
    }

    override fun onOpen(item: Any?) {
        val marker = item as? Marker ?: return
        mMarkerRef = marker
        view.findViewById<TextView>(org.osmdroid.library.R.id.bubble_title)?.text =
            marker.title.orEmpty()
        view.findViewById<TextView>(org.osmdroid.library.R.id.bubble_description)?.visibility =
            View.GONE
        view.findViewById<View>(org.osmdroid.library.R.id.bubble_subdescription)?.visibility =
            View.GONE
        view.findViewById<View>(org.osmdroid.library.R.id.bubble_image)?.visibility = View.GONE
    }
}