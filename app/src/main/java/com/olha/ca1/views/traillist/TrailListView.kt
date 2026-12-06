package com.olha.ca1.views.traillist

import android.app.Dialog
import android.content.Context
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
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.ListView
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
import com.olha.ca1.R
import com.olha.ca1.TRAIL_RESULT
import com.olha.ca1.Trail

// this fragment is the view. it creates the presenter and passes itself
class TrailListView : Fragment() {

    private lateinit var presenter: TrailListPresenter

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
            if (!suppressSpinnerCallback && ::presenter.isInitialized) {
                presenter.doLoad()
            }
        }

        override fun onNothingSelected(parent: AdapterView<*>?) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        presenter = TrailListPresenter(this)
        sharedElementEnterTransition = TransitionInflater.from(requireContext())
            .inflateTransition(android.R.transition.move)
        // a save on add or edit comes back as this result, then the list is rebuilt
        setFragmentResultListener(TRAIL_RESULT) { _, _ ->
            if (view != null && ::adapter.isInitialized) {
                presenter.doLoad()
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
            onDelete = { trail -> presenter.doDelete(trail.id) }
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

        presenter.doLoad()
    }

    // coming back from add or edit should show the latest trails
    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) {
            presenter.doLoad()
        }
    }

    fun contextIfAdded(): Context? = if (isAdded) context else null

    fun filtersReady(): Boolean {
        return ::adapter.isInitialized &&
            ::difficultyFilter.isInitialized &&
            ::locationFilter.isInitialized &&
            ::sortSpinner.isInitialized
    }

    fun allLabel(): String = getString(R.string.filter_all)

    fun selectedDifficulty(): String = difficultyFilter.selectedItem?.toString() ?: allLabel()

    fun selectedLocation(): String = locationFilter.selectedItem?.toString() ?: allLabel()

    fun selectedSort(): String {
        return sortSpinner.selectedItem?.toString()
            ?: resources.getStringArray(R.array.sort_options).first()
    }

    fun showLoadProblem(message: String) {
        val context = contextIfAdded() ?: return
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    // the presenter sends the trail locations. "All" stays a label on this screen.
    fun showLocations(locations: List<String>) {
        if (!::locationFilter.isInitialized) return
        val previous = locationFilter.selectedItem?.toString()
        val items = listOf(allLabel()) + locations
        // replacing the adapter fires onItemSelected, so the callback is paused
        suppressSpinnerCallback = true
        locationFilter.adapter = createFilterAdapter(items)
        val index = items.indexOf(previous).takeIf { it >= 0 } ?: 0
        locationFilter.setSelection(index)
        suppressSpinnerCallback = false
    }

    fun showTrails(trails: List<Trail>) {
        if (!::adapter.isInitialized) return
        adapter.updateTrails(trails)
        if (::filtersToggle.isInitialized) {
            updateFiltersToggleLabel()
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
        val allLabel = allLabel()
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
        val difficulties = listOf(allLabel()) + resources.getStringArray(R.array.difficulty_levels).toList()
        difficultyFilter.adapter = createFilterAdapter(difficulties)

        sortSpinner.adapter = createFilterAdapter(
            resources.getStringArray(R.array.sort_options).toList()
        )

        locationFilter.adapter = createFilterAdapter(listOf(allLabel()))
        // the spinner popup is clipped by the screen. this list has its own height and can scroll.
        locationFilter.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) showLocationPicker()
            true
        }

        difficultyFilter.onItemSelectedListener = spinnerListener
        locationFilter.onItemSelectedListener = spinnerListener
        sortSpinner.onItemSelectedListener = spinnerListener
    }

    private fun showLocationPicker() {
        val spinnerAdapter = locationFilter.adapter ?: return
        val items = Array(spinnerAdapter.count) { index ->
            spinnerAdapter.getItem(index).toString()
        }
        val dialog = Dialog(requireContext())
        dialog.setContentView(R.layout.dialog_location_filter)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        )
        dialog.findViewById<ListView>(R.id.locationList).apply {
            adapter = ArrayAdapter(requireContext(), R.layout.spinner_item, items)
            setSelection(locationFilter.selectedItemPosition)
            setOnItemClickListener { _, _, position, _ ->
                locationFilter.setSelection(position)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun createFilterAdapter(items: List<String>): ArrayAdapter<String> {
        return ArrayAdapter(requireContext(), R.layout.spinner_item, items).also {
            it.setDropDownViewResource(R.layout.spinner_item)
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
            presenter.doDeleteAll()
            dialog.dismiss()
        }
        dialog.findViewById<View>(R.id.deleteAllCancel).setOnClickListener {
            dialog.dismiss()
        }
        dialog.show()
    }
}