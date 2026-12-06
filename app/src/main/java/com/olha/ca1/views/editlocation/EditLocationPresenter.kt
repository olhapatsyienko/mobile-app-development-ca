package com.olha.ca1.views.editlocation

import com.olha.ca1.AppData
import com.olha.ca1.views.map.TrailPin

// the map picker creates this and passes itself. model reads stay here.
class EditLocationPresenter(private val view: EditLocationView) {

    // other trails that already have a point. the one being edited keeps only the chosen pin.
    fun doLoad(editingId: Long) {
        val pins = AppData.trails.findAll().mapNotNull { trail ->
            val latitude = trail.latitude ?: return@mapNotNull null
            val longitude = trail.longitude ?: return@mapNotNull null
            if (trail.id == editingId) return@mapNotNull null
            TrailPin(trail.id, trail.name, latitude, longitude)
        }
        view.showPins(pins)
    }
}
