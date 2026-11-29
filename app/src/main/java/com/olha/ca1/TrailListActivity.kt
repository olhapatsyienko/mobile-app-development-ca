package com.olha.ca1

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// shows every trail, with filters for difficulty and location and a sort order
class TrailListActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: TrailAdapter
    private lateinit var difficultyFilter: Spinner
    private lateinit var locationFilter: Spinner
    private lateinit var sortSpinner: Spinner
    private lateinit var filtersToggle: TextView
    private lateinit var filtersPanel: View

    private var filtersExpanded = false
    // stops the list refreshing while a spinner is being filled in code
    private var suppressSpinnerCallback = false

    // any change to difficulty, location or sort rebuilds the visible list
    private val spinnerListener = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
            if (!suppressSpinnerCallback) {
                refreshList()
            }
        }

        override fun onNothingSelected(parent: AdapterView<*>?) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_trail_list)
        attachDrawer()

        recyclerView = findViewById(R.id.trailsRecyclerView)
        difficultyFilter = findViewById(R.id.difficultyFilter)
        locationFilter = findViewById(R.id.locationFilter)
        sortSpinner = findViewById(R.id.sortSpinner)
        filtersToggle = findViewById(R.id.filtersToggle)
        filtersPanel = findViewById(R.id.filtersPanel)

        adapter = TrailAdapter(
            trails = emptyList(),
            onEdit = { trail -> editTrail(trail) },
            onDelete = { trail -> deleteTrail(trail) }
        )

        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        setupSpinners()
        setupFiltersToggle()

        findViewById<Button>(R.id.addTrailButton).setOnClickListener {
            startActivity(Intent(this, AddEditActivity::class.java))
        }

        findViewById<Button>(R.id.returnButton).setOnClickListener {
            finish()
        }

        loadTrails()
    }

    // cloud file first. the Sport Ireland list is only the first upload, when that file is missing.
    private fun loadTrails() {
        if (AppData.loadedFromCloud || AppData.loadedFromApi) return
        TrailCloud.load(this) { result ->
            if (isDestroyed) return@load
            when (result) {
                TrailCloud.Result.FOUND -> {
                    setupLocationFilterOptions()
                    refreshList()
                    if (trailsMissingPoint()) fillMissingCoordinates()
                }
                TrailCloud.Result.MISSING -> fetchSportIreland(uploadToCloud = true)
                TrailCloud.Result.OFF -> fetchSportIreland(uploadToCloud = false)
                TrailCloud.Result.FAILED -> {
                    Toast.makeText(
                        this,
                        "Couldn't reach the database. Showing the trails on this phone.",
                        Toast.LENGTH_SHORT
                    ).show()
                    setupLocationFilterOptions()
                    refreshList()
                }
            }
        }
    }

    // pulls walking trails from the Sport Ireland API once, then stores them in AppData
    private fun fetchSportIreland(uploadToCloud: Boolean) {
        if (AppData.loadedFromApi || loadStarted) return
        loadStarted = true

        // network work has to stay off the main thread
        Thread {
            val trails = try {
                downloadTrails()
            } catch (_: Exception) {
                emptyList()
            }

            // adapter and toasts have to run back on the UI thread
            runOnUiThread {
                if (trails.isEmpty()) {
                    loadStarted = false
                    if (!isDestroyed) {
                        Toast.makeText(this, "Couldn't load trails. Showing the saved ones.", Toast.LENGTH_SHORT).show()
                    }
                    return@runOnUiThread
                }
                AppData.trails.replaceAll(trails)
                AppData.loadedFromApi = true
                if (uploadToCloud) TrailCloud.save(this)
                if (!isDestroyed && ::adapter.isInitialized) {
                    setupLocationFilterOptions()
                    refreshList()
                }
            }
        }.start()
    }

    // a saved list from before coordinates were stored still needs a point for each known route
    private fun fillMissingCoordinates() {
        Thread {
            val located = try {
                downloadTrails()
            } catch (_: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (isDestroyed || located.isEmpty()) return@runOnUiThread
                val byName = located.associateBy { it.name.trim().lowercase() }
                var changed = false
                for (trail in AppData.trails.findAll()) {
                    if (trail.latitude != null && trail.longitude != null) continue
                    val match = byName[trail.name.trim().lowercase()] ?: continue
                    val latitude = match.latitude ?: continue
                    val longitude = match.longitude ?: continue
                    trail.latitude = latitude
                    trail.longitude = longitude
                    changed = true
                }
                if (changed) TrailCloud.save(this)
            }
        }.start()
    }

    private fun trailsMissingPoint(): Boolean {
        return AppData.trails.findAll().any { it.latitude == null || it.longitude == null }
    }

    private fun downloadTrails(): List<Trail> {
        val connection = URL(TRAIL_API_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) error("request failed")
            val features = JSONObject(
                connection.inputStream.bufferedReader().use { it.readText() }
            ).getJSONArray("features")
            return buildList {
                for (index in 0 until features.length()) {
                    val feature = features.getJSONObject(index)
                    val item = feature.optJSONObject("attributes") ?: continue
                    val name = item.optString("Name").trim()
                    if (name.isEmpty()) continue
                    val difficulty = item.optString("Difficulty").trim()
                    val distance = item.optDouble("LengthKm", 0.0)
                    val start = routeStart(feature)
                    add(
                        Trail(
                            name = name,
                            description = shortenDescription(item.optString("Description")),
                            location = item.optString("County").trim(),
                            latitude = start?.first,
                            longitude = start?.second,
                            // the form only offers Easy, Moderate and Strenuous
                            difficulty = if (difficulty == "Easy" || difficulty == "Strenuous") {
                                difficulty
                            } else {
                                "Moderate"
                            },
                            distance = if (distance.isNaN()) 0.0 else distance
                        )
                    )
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    // ArcGIS sends [longitude, latitude]. the pin is the start of the route.
    private fun routeStart(feature: JSONObject): Pair<Double, Double>? {
        val paths = feature.optJSONObject("geometry")?.optJSONArray("paths") ?: return null
        val path = paths.optJSONArray(0) ?: return null
        val point = path.optJSONArray(0) ?: return null
        val longitude = point.optDouble(0, Double.NaN)
        val latitude = point.optDouble(1, Double.NaN)
        if (longitude.isNaN() || latitude.isNaN()) return null
        return latitude to longitude
    }

    // keeps card text short and drops empty or "null" descriptions
    private fun shortenDescription(value: String): String {
        val text = value.replace("\\s+".toRegex(), " ").trim()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) {
            return "No description for this trail."
        }
        if (text.length <= 160) return text
        val end = text.lastIndexOf(' ', 160).takeIf { it >= 100 } ?: 160
        return text.substring(0, end).trimEnd() + "..."
    }

    // coming back from add or edit should show the latest trails
    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) {
            setupLocationFilterOptions()
            refreshList()
        }
    }

    // filters stay hidden until the user taps the toggle
    private fun setupFiltersToggle() {
        filtersPanel.visibility = View.GONE
        filtersToggle.setOnClickListener {
            filtersExpanded = !filtersExpanded
            filtersPanel.visibility = if (filtersExpanded) View.VISIBLE else View.GONE
            updateFiltersToggleLabel()
        }
        updateFiltersToggleLabel()
    }

    // shows how many filters are on, and an arrow for open or closed
    private fun updateFiltersToggleLabel() {
        val activeCount = countActiveFilters()
        val label = if (activeCount > 0) {
            getString(R.string.filters_active, activeCount)
        } else {
            getString(R.string.filters)
        }
        val arrow = if (filtersExpanded) " ▲" else " ▼"
        filtersToggle.text = label + arrow
        filtersToggle.contentDescription = if (filtersExpanded) {
            getString(R.string.filters_collapse)
        } else {
            getString(R.string.filters_expand)
        }
    }

    // "All" and the default sort do not count as active filters
    private fun countActiveFilters(): Int {
        val allLabel = getString(R.string.filter_all)
        val defaultSort = resources.getStringArray(R.array.sort_options).first()
        var count = 0
        if (difficultyFilter.selectedItem?.toString() != null &&
            difficultyFilter.selectedItem.toString() != allLabel
        ) {
            count++
        }
        if (locationFilter.selectedItem?.toString() != null &&
            locationFilter.selectedItem.toString() != allLabel
        ) {
            count++
        }
        if (sortSpinner.selectedItem?.toString() != null &&
            sortSpinner.selectedItem.toString() != defaultSort
        ) {
            count++
        }
        return count
    }

    private fun setupSpinners() {
        val allLabel = getString(R.string.filter_all)
        val difficulties = listOf(allLabel) + resources.getStringArray(R.array.difficulty_levels).toList()
        difficultyFilter.adapter = createFilterAdapter(difficulties)

        sortSpinner.adapter = createFilterAdapter(
            resources.getStringArray(R.array.sort_options).toList()
        )

        setupLocationFilterOptions()

        difficultyFilter.onItemSelectedListener = spinnerListener
        locationFilter.onItemSelectedListener = spinnerListener
        sortSpinner.onItemSelectedListener = spinnerListener
    }

    // locations come from the trails themselves, so the list can change after a load or delete
    private fun setupLocationFilterOptions() {
        val allLabel = getString(R.string.filter_all)
        val previous = locationFilter.selectedItem?.toString()
        val locations = listOf(allLabel) + AppData.trails.findAll()
            .map { it.location }
            .distinct()
            .sorted()

        // replacing the adapter fires onItemSelected, so the callback is paused
        suppressSpinnerCallback = true
        locationFilter.adapter = createFilterAdapter(locations)
        val index = locations.indexOf(previous).takeIf { it >= 0 } ?: 0
        locationFilter.setSelection(index)
        suppressSpinnerCallback = false
    }

    private fun createFilterAdapter(items: List<String>): ArrayAdapter<String> {
        return ArrayAdapter(this, R.layout.spinner_item, items).also {
            it.setDropDownViewResource(R.layout.spinner_item)
        }
    }

    // applies the current filters and sort, then hands the result to the adapter
    private fun refreshList() {
        val allLabel = getString(R.string.filter_all)
        val selectedDifficulty = difficultyFilter.selectedItem?.toString() ?: allLabel
        val selectedLocation = locationFilter.selectedItem?.toString() ?: allLabel
        val selectedSort = sortSpinner.selectedItem?.toString()
            ?: resources.getStringArray(R.array.sort_options).first()

        var trails = AppData.trails.findAll().toList()

        if (selectedDifficulty != allLabel) {
            trails = trails.filter { it.difficulty == selectedDifficulty }
        }
        if (selectedLocation != allLabel) {
            trails = trails.filter { it.location == selectedLocation }
        }

        trails = when (selectedSort) {
            "Distance (shortest)" -> trails.sortedBy { it.distance }
            "Distance (longest)" -> trails.sortedByDescending { it.distance }
            "Rating (highest)" -> trails.sortedByDescending { it.rating }
            "Rating (lowest)" -> trails.sortedBy { it.rating }
            else -> trails.sortedBy { it.id }
        }

        adapter.updateTrails(trails)
        if (::filtersToggle.isInitialized) {
            updateFiltersToggleLabel()
        }
    }

    // the same screen handles add and edit; an id extra means edit
    private fun editTrail(trail: Trail) {
        val intent = Intent(this, AddEditActivity::class.java)
        intent.putExtra("id", trail.id)
        startActivity(intent)
    }

    private fun deleteTrail(trail: Trail) {
        AppData.trails.delete(trail.id)
        TrailCloud.save(this)
        setupLocationFilterOptions()
        refreshList()
    }

    companion object {
        // shared so a second copy of this screen does not start another download
        private var loadStarted = false

        // Sport Ireland walking routes, limited to 100 records.
        // geometry is the route line in latitude/longitude. the offset keeps that download small.
        private const val TRAIL_API_URL =
            "https://services-eu1.arcgis.com/CltcWyRoZmdwaB7T/ArcGIS/rest/services/" +
                "GetIrelandActiveTrailRoutes/FeatureServer/0/query" +
                "?where=Activity%3D%27Walking%27" +
                "&outFields=Name,Description,County,Difficulty,LengthKm" +
                "&returnGeometry=true&outSR=4326&maxAllowableOffset=0.0001&geometryPrecision=5" +
                "&f=json&resultRecordCount=100"
    }
}