package com.olha.ca1.views.editlocation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import androidx.navigation.fragment.findNavController
import com.olha.ca1.LOCATION_RESULT
import com.olha.ca1.R
import com.olha.ca1.TrailNameBubble
import com.olha.ca1.views.map.TrailPin
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

// this fragment is the view. it creates the presenter and passes itself.
class EditLocationView : Fragment() {

    private lateinit var presenter: EditLocationPresenter

    private var map: MapView? = null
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
        presenter = EditLocationPresenter(this)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.activity_map_picker, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Configuration.getInstance().userAgentValue = requireContext().packageName

        val mapView = view.findViewById<MapView>(R.id.map)
        map = mapView
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)

        val latitudeArg = arguments?.getString("latitude")
        val longitudeArg = arguments?.getString("longitude")
        val hasPoint = latitudeArg != null && longitudeArg != null
        // missing coordinates mean a new trail: centre on Waterford and wait for a tap
        val lat = latitudeArg?.toDoubleOrNull() ?: 52.245954
        val lon = longitudeArg?.toDoubleOrNull() ?: -7.139539
        val start = GeoPoint(lat, lon)

        mapView.controller.setZoom(18.0)
        mapView.controller.setCenter(start)

        chosenTitle = arguments?.getString("title")?.takeIf { it.isNotBlank() }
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
        mapView.overlays.add(MapEventsOverlay(receiver))

        if (hasPoint) setSelectedPoint(start)
        val editingId = arguments?.getLong("id", -1L) ?: -1L
        presenter.doLoad(editingId)
        requestLocationIfNeeded()

        view.findViewById<View>(R.id.confirmLocationButton).setOnClickListener {
            val point = selectedPoint ?: return@setOnClickListener
            setFragmentResult(
                LOCATION_RESULT,
                bundleOf(
                    "latitude" to point.latitude,
                    "longitude" to point.longitude
                )
            )
            findNavController().popBackStack()
        }
    }

    fun showPins(pins: List<TrailPin>) {
        val mapView = map ?: return
        val bubble = TrailNameBubble(mapView) { id -> openTrail(id) }

        pins.forEach { pin ->
            val trailMarker = Marker(mapView).apply {
                position = GeoPoint(pin.latitude, pin.longitude)
                title = pin.name
                relatedObject = pin.id
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setPanToView(false)
                infoWindow = bubble
                setOnMarkerClickListener { marker, _ ->
                    marker.showInfoWindow()
                    true
                }
            }
            mapView.overlays.add(trailMarker)
        }

        mapView.invalidate()
    }

    private fun setSelectedPoint(point: GeoPoint) {
        val mapView = map ?: return
        selectedPoint = point

        if (marker == null) {
            val chosen = Marker(mapView).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                ContextCompat.getDrawable(requireContext(), R.drawable.ic_chosen_pin)?.let {
                    setIcon(it)
                }
            }
            marker = chosen
            // keep the tap overlay above the pin so a later tap still moves it
            val eventsIndex = mapView.overlays.indexOfFirst { it is MapEventsOverlay }
            if (eventsIndex >= 0) {
                mapView.overlays.add(eventsIndex, chosen)
            } else {
                mapView.overlays.add(chosen)
            }
        }

        marker?.position = point
        marker?.title = chosenTitle
        mapView.invalidate()
    }

    override fun onResume() {
        super.onResume()
        map?.onResume()
        myLocation?.enableMyLocation()
    }

    override fun onPause() {
        myLocation?.disableMyLocation()
        map?.onPause()
        super.onPause()
    }

    override fun onDestroyView() {
        myLocation?.disableMyLocation()
        myLocation = null
        marker = null
        map?.onDetach()
        map = null
        super.onDestroyView()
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
        val context = context ?: return false
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    // the person marker is drawn above the pins. a denied permission leaves the map unchanged
    private fun showMyLocation() {
        val mapView = map ?: return
        val overlay = myLocation ?: MyLocationNewOverlay(GpsMyLocationProvider(requireContext()), mapView).also {
            it.isOptionsMenuEnabled = false
            myLocation = it
            mapView.overlays.add(it)
        }
        overlay.enableMyLocation()

        // a passed-in point or a tap before the fix arrives, keeps the camera where it is
        if (selectedPoint != null) return
        overlay.runOnFirstFix {
            val point = overlay.myLocation ?: return@runOnFirstFix
            mapView.post {
                if (!isAdded || selectedPoint != null) return@post
                mapView.controller.setCenter(point)
            }
        }
    }

    // leaves this map on the back stack. the id is the trail the pin named.
    private fun openTrail(id: Long) {
        findNavController().navigate(R.id.addEditFragment, bundleOf("id" to id))
    }
}
