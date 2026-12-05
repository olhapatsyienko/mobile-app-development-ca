package com.olha.ca1

import android.app.ActivityOptions
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.doOnPreDraw
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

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
            onOpen = { trail, photo -> openTrail(trail, photo) },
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
        TrailRoutes.ensure(this) { result ->
            if (isDestroyed) return@ensure
            when (result) {
                TrailRoutes.Load.FAILED -> Toast.makeText(
                    this,
                    "Couldn't reach the database. Showing the trails on this phone.",
                    Toast.LENGTH_SHORT
                ).show()
                TrailRoutes.Load.EMPTY -> Toast.makeText(
                    this,
                    "Couldn't load trails. Showing the saved ones.",
                    Toast.LENGTH_SHORT
                ).show()
                TrailRoutes.Load.READY -> Unit
            }
            if (::adapter.isInitialized) {
                setupLocationFilterOptions()
                refreshList()
            }
        }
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

    private fun openTrail(trail: Trail, photo: ImageView) {
        val transitionName = photo.transitionName
        val intent = Intent(this, TrailActivity::class.java)
            .putExtra("id", trail.id)
            .putExtra(EXTRA_PHOTO_TRANSITION, transitionName)
        val options = ActivityOptions.makeSceneTransitionAnimation(this, photo, transitionName)
        startActivity(intent, options.toBundle())
    }

    // hold the return until the row is bound again, so the photo can move back onto it
    override fun onActivityReenter(resultCode: Int, data: Intent?) {
        postponeEnterTransition()
        recyclerView.doOnPreDraw { startPostponedEnterTransition() }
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

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_trail_list, menu)
        val orange = ContextCompat.getColor(this, R.color.trail_orange)
        menu.findItem(R.id.action_delete_all)?.apply {
            val label = getString(R.string.delete_all)
            title = SpannableString(label).apply {
                setSpan(ForegroundColorSpan(orange), 0, length, 0)
            }
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_delete_all -> {
                confirmDeleteAll()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    // cancel dismisses the dialog and leaves the list as it is
    private fun confirmDeleteAll() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_delete_all)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        )
        dialog.findViewById<Button>(R.id.deleteAllConfirm).setOnClickListener {
            AppData.trails.deleteAll()
            TrailCloud.save(this)
            setupLocationFilterOptions()
            refreshList()
            dialog.dismiss()
        }
        dialog.findViewById<Button>(R.id.deleteAllCancel).setOnClickListener {
            dialog.dismiss()
        }
        dialog.show()
    }
}