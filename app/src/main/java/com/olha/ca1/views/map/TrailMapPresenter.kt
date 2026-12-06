package com.olha.ca1.views.map

import com.olha.ca1.AppData
import com.olha.ca1.TrailRoutes

// one pin the map can draw. only trails with coordinates are included.
data class TrailPin(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double
)

// the trail map creates this and passes itself. model reads stay here.
class TrailMapPresenter(private val view: TrailMapView) {

    // the cloud load runs once. coming back to the map only re-reads the list.
    private var loadStarted = false

    fun doLoad() {
        if (loadStarted) {
            showPins()
            return
        }
        val context = view.contextIfAdded() ?: return
        loadStarted = true
        TrailRoutes.ensure(context) {
            if (view.contextIfAdded() == null) return@ensure
            showPins()
        }
    }

    private fun showPins() {
        val pins = AppData.trails.findAll().mapNotNull { trail ->
            val latitude = trail.latitude ?: return@mapNotNull null
            val longitude = trail.longitude ?: return@mapNotNull null
            TrailPin(trail.id, trail.name, latitude, longitude)
        }
        view.showPins(pins)
    }
}
