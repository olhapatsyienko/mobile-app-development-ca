package com.olha.ca1

import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.infowindow.MarkerInfoWindow

// osmdroid name bubble. a tap on the bubble opens the trail, a tap on the pin only shows the name
class TrailNameBubble(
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
