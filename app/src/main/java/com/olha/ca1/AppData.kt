package com.olha.ca1

// sample trails were taken from https://www.sportireland.ie/outdoors/walking/trails
 
object AppData {
    val trails = TrailList()
    var loadedFromApi = false
    var loadedFromCloud = false

    init {
        trails.create(
            Trail(
                name = "Barrow Way",
                description = "Long-distance walking trail along the River Barrow corridor.",
                location = "County Carlow",
                latitude = 52.48709,
                longitude = -6.92679,
                difficulty = "Easy",
                distance = 116.9,
                rating = 0.0
            )
        )
        trails.create(
            Trail(
                name = "Grand Canal Way",
                description = "Waymarked walking route following the Grand Canal.",
                location = "County Dublin",
                latitude = 53.2811,
                longitude = -6.85872,
                difficulty = "Easy",
                distance = 117.1,
                rating = 0.0
            )
        )
        trails.create(
            Trail(
                name = "Ballyhoura Way",
                description = "Multi-day walking route through the Ballyhoura region.",
                location = "County Cork",
                latitude = 52.23704,
                longitude = -8.88743,
                difficulty = "Moderate",
                distance = 89.0,
                rating = 0.0
            )
        )
        trails.create(
            Trail(
                name = "Burren Way",
                description = "Trail through the Burren landscape, including coastal sections near the Cliffs of Moher.",
                location = "County Clare",
                latitude = 52.92115,
                longitude = -9.35035,
                difficulty = "Moderate",
                distance = 118.8,
                rating = 0.0
            )
        )
        trails.create(
            Trail(
                name = "Sligo Way",
                description = "Multi-day waymarked walking trail in County Sligo.",
                location = "County Sligo",
                latitude = 54.08893,
                longitude = -8.93645,
                difficulty = "Moderate",
                distance = 78.5,
                rating = 0.0
            )
        )
        trails.create(
            Trail(
                name = "Croagh Patrick Heritage Trail",
                description = "Heritage walking trail linked with Croagh Patrick in County Mayo.",
                location = "County Mayo",
                latitude = 53.80477,
                longitude = -9.13115,
                difficulty = "Strenuous",
                distance = 59.9,
                rating = 0.0
            )
        )
        trails.create(
            Trail(
                name = "Kerry Way",
                description = "Long-distance waymarked walking trail around the Iveragh Peninsula.",
                location = "County Kerry",
                latitude = 52.05195,
                longitude = -9.97917,
                difficulty = "Strenuous",
                distance = 232.1,
                rating = 0.0
            )
        )
    }
}
