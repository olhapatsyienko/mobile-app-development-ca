package com.olha.ca1

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.transition.TransitionInflater
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.MenuProvider
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResultListener
import androidx.lifecycle.Lifecycle
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// shows every trail, with filters for difficulty and location and a sort order
class TrailListFragment : Fragment() {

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
        sharedElementEnterTransition = TransitionInflater.from(requireContext())
            .inflateTransition(android.R.transition.move)
        // a save on add or edit comes back as this result, then the list is rebuilt
        setFragmentResultListener(TRAIL_RESULT) { _, _ ->
            if (view != null && ::adapter.isInitialized) {
                setupLocationFilterOptions()
                refreshList()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.activity_trail_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        postponeEnterTransition()

        recyclerView = view.findViewById(R.id.trailsRecyclerView)
        difficultyFilter = view.findViewById(R.id.difficultyFilter)
        locationFilter = view.findViewById(R.id.locationFilter)
        sortSpinner = view.findViewById(R.id.sortSpinner)
        filtersToggle = view.findViewById(R.id.filtersToggle)
        filtersPanel = view.findViewById(R.id.filtersPanel)

        adapter = TrailAdapter(
            trails = emptyList(),
            onOpen = { trail, photo -> openTrail(trail, photo) },
            onEdit = { trail -> editTrail(trail) },
            onDelete = { trail -> deleteTrail(trail) }
        )

        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter
        recyclerView.doOnPreDraw { startPostponedEnterTransition() }

        setupSpinners()
        setupFiltersToggle()

        view.findViewById<View>(R.id.addTrailButton).setOnClickListener {
            findNavController().navigate(R.id.addEditFragment)
        }
        view.findViewById<View>(R.id.returnButton).setOnClickListener {
            findNavController().popBackStack()
        }

        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.menu_trail_list, menu)
                val orange = ContextCompat.getColor(requireContext(), R.color.trail_orange)
                menu.findItem(R.id.action_delete_all)?.apply {
                    val label = getString(R.string.delete_all)
                    title = SpannableString(label).apply {
                        setSpan(ForegroundColorSpan(orange), 0, length, 0)
                    }
                }
            }

            override fun onMenuItemSelected(item: MenuItem): Boolean {
                return when (item.itemId) {
                    R.id.action_delete_all -> {
                        confirmDeleteAll()
                        true
                    }
                    else -> false
                }
            }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)

        loadTrails()
    }

    // cloud file first. the Sport Ireland list is only the first upload, when that file is missing.
    private fun loadTrails() {
        TrailRoutes.ensure(requireContext()) { result ->
            if (!isAdded) return@ensure
            when (result) {
                TrailRoutes.Load.FAILED -> Toast.makeText(
                    requireContext(),
                    "Couldn't reach the database. Showing the trails on this phone.",
                    Toast.LENGTH_SHORT
                ).show()
                TrailRoutes.Load.EMPTY -> Toast.makeText(
                    requireContext(),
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
        filtersPanel.visibility = if (filtersExpanded) View.VISIBLE else View.GONE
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
        return ArrayAdapter(requireContext(), R.layout.spinner_item, items).also {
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
        val extras = FragmentNavigatorExtras(photo to photo.transitionName)
        findNavController().navigate(
            R.id.trailFragment,
            bundleOf("id" to trail.id),
            null,
            extras
        )
    }

    // the same screen handles add and edit; an id argument means edit
    private fun editTrail(trail: Trail) {
        findNavController().navigate(
            R.id.addEditFragment,
            bundleOf("id" to trail.id)
        )
    }

    private fun deleteTrail(trail: Trail) {
        AppData.trails.delete(trail.id)
        TrailCloud.save(requireContext())
        setupLocationFilterOptions()
        refreshList()
    }

    // cancel dismisses the dialog and leaves the list as it is
    private fun confirmDeleteAll() {
        val dialog = Dialog(requireContext())
        dialog.setContentView(R.layout.dialog_delete_all)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        )
        dialog.findViewById<View>(R.id.deleteAllConfirm).setOnClickListener {
            AppData.trails.deleteAll()
            TrailCloud.save(requireContext())
            setupLocationFilterOptions()
            refreshList()
            dialog.dismiss()
        }
        dialog.findViewById<View>(R.id.deleteAllCancel).setOnClickListener {
            dialog.dismiss()
        }
        dialog.show()
    }
}
