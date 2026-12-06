package com.olha.ca1

// data class representing a hiking trail 
 
data class Trail(
    var id: Long = 0L,
    var name: String = "",
    var description: String = "",
    var location: String = "",
    var latitude: Double? = null,
    var longitude: Double? = null,
    var difficulty: String = "",
    var distance: Double = 0.0,
    var rating: Double = 0.0,
    var imageUri: String? = null,
    var ownerUid: String = "",
    var ownerName: String = "",
    var shared: Boolean = false,
    var pendingShare: Boolean = false
)