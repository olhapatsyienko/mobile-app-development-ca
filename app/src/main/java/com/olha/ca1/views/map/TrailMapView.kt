package com.olha.ca1.views.map

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.olha.ca1.R
import com.olha.ca1.TrailNameBubble
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

// a map of every trail that has coordinates. tapping a pin shows the name, tapping the name opens the trail.
// this fragment is the view. it creates the presenter and passes itself.
class TrailMapView : Fragment() {

    private lateinit var presenter: TrailMapPresenter

    private var map: MapView? = null
    private var emptyMapText: TextView? = null
    private var framedCount = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        presenter = TrailMapPresenter(this)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.activity_trail_map, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Configuration.getInstance().userAgentValue = requireContext().packageName

        val mapView = view.findViewById<MapView>(R.id.map)
        map = mapView
        emptyMapText = view.findViewById(R.id.emptyMapText)
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.zoomController.setVisibility(CustomZoomButtonsController.Visibility.ALWAYS)
        mapView.zoomController.display.setPositions(
            true,
            org.osmdroid.views.CustomZoomButtonsDisplay.HorizontalPosition.RIGHT,
            org.osmdroid.views.CustomZoomButtonsDisplay.VerticalPosition.BOTTOM
        )
        mapView.controller.setZoom(6.0)
        mapView.controller.setCenter(GeoPoint(53.4, -7.9))
        presenter.doLoad()
    }

    override fun onResume() {
        super.onResume()
        map?.onResume()
        if (map != null) presenter.doLoad()
    }

    override fun onPause() {
        map?.onPause()
        super.onPause()
    }

    override fun onDestroyView() {
        framedCount = -1
        map?.onDetach()
        map = null
        emptyMapText = null
        super.onDestroyView()
    }

    fun contextIfAdded(): Context? = if (isAdded) context else null

    fun showPins(pins: List<TrailPin>) {
        val mapView = map ?: return
        mapView.overlays.clear()
        val points = ArrayList<GeoPoint>()
        val bubble = TrailNameBubble(mapView) { id -> openTrail(id) }

        pins.forEach { pin ->
            val point = GeoPoint(pin.latitude, pin.longitude)
            points.add(point)

            val trailMarker = Marker(mapView).apply {
                position = point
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

        emptyMapText?.visibility = if (points.isEmpty()) View.VISIBLE else View.GONE
        if (points.isNotEmpty() && points.size != framedCount) {
            framedCount = points.size
            mapView.post {
                if (!isAdded || map == null) return@post
                mapView.zoomToBoundingBox(BoundingBox.fromGeoPoints(points), false, 100, 12.0, null)
            }
        }
        mapView.invalidate()
    }

    // the name bubble opens the trail. the id is the same value the old "id" extra carried.
    private fun openTrail(id: Long) {
        findNavController().navigate(R.id.trailFragment, bundleOf("id" to id))
    }
}
