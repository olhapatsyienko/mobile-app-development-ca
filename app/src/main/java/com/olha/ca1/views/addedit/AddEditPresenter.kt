package com.olha.ca1.views.addedit

import com.olha.ca1.AppData
import com.olha.ca1.Trail
import com.olha.ca1.TrailCloud

// the add and edit screen creates this and passes itself. model reads and writes stay here
class AddEditPresenter(private val view: AddEditView) {

    private var editingId: Long? = null

    // null is a new trail. an id loads that trail, unless the view is already holding what was typed
    fun doLoad(id: Long?) {
        editingId = id
        if (id == null) return
        val trail = AppData.trails.findOne(id)
        if (trail == null) {
            view.showMissingTrail()
            return
        }
        view.showTrail(trail)
    }

    fun doSelectImage() {
        view.openGallery()
    }

    fun doSetLocation() {
        view.openMapPicker()
    }

    fun doCancel() {
        view.close()
    }

    fun doAddOrSave() {
        val context = view.contextIfAdded() ?: return
        val name = view.nameText()
        val description = view.descriptionText()
        val location = view.locationText()
        val difficulty = view.difficulty()

        if (!isValidText(name)) {
            view.showNameError("Enter a name using letters")
            return
        }
        if (!isValidText(description)) {
            view.showDescriptionError("Enter a description using letters")
            return
        }
        if (!isValidText(location)) {
            view.showLocationError("Enter a location using letters")
            return
        }

        val latitude = readCoordinate(view.latitudeText())
        view.showLatitudeError(latitude.error)
        if (latitude.error != null) return
        val longitude = readCoordinate(view.longitudeText())
        view.showLongitudeError(longitude.error)
        if (longitude.error != null) return

        val distance = view.distanceText().toDoubleOrNull()
        if (distance == null || distance < 0) {
            view.showDistanceError("Enter a valid number (km)")
            return
        }

        val rating = view.rating()
        val imageUri = view.imageUri()
        val savedId: Long
        val message: String
        if (editingId == null) {
            val trail = Trail(
                name = name,
                description = description,
                location = location,
                latitude = latitude.value,
                longitude = longitude.value,
                difficulty = difficulty,
                distance = distance,
                rating = rating,
                imageUri = imageUri
            )
            AppData.trails.create(trail)
            savedId = trail.id
            message = "Trail created"
        } else {
            savedId = editingId!!
            AppData.trails.update(
                Trail(
                    id = savedId,
                    name = name,
                    description = description,
                    location = location,
                    latitude = latitude.value,
                    longitude = longitude.value,
                    difficulty = difficulty,
                    distance = distance,
                    rating = rating,
                    imageUri = imageUri
                )
            )
            message = "Trail updated"
        }

        TrailCloud.save(context)
        view.showSaved(message, savedId)
    }

    // empty stays unset. a value that is not a number is rejected
    private fun readCoordinate(text: String): Coordinate {
        if (text.isEmpty()) return Coordinate(null, null)
        val value = text.toDoubleOrNull()
        return if (value == null) Coordinate(null, "Enter a valid number") else Coordinate(value, null)
    }

    // non empty text that includes at least one letter
    private fun isValidText(value: String): Boolean {
        return value.isNotEmpty() && value.any { it.isLetter() }
    }

    private class Coordinate(val value: Double?, val error: String?)
}