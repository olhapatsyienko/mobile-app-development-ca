package com.olha.ca1.views.traillist

import com.olha.ca1.AppData
import com.olha.ca1.Trail
import com.olha.ca1.TrailCloud
import com.olha.ca1.TrailRoutes
import com.olha.ca1.signedInUid

// the list screen creates this and passes itself. model reads and writes stay here.
class TrailListPresenter(private val view: TrailListView) {

    // the cloud load reports once. later filters and deletes only re-read the list.
    private var loadStarted = false

    fun doLoad() {
        if (loadStarted) {
            showCurrent()
            return
        }
        val context = view.contextIfAdded() ?: return
        loadStarted = true
        TrailRoutes.ensure(context) { result ->
            if (view.contextIfAdded() == null) return@ensure
            val message = when (result) {
                TrailRoutes.Load.FAILED ->
                    "Couldn't reach the database. Showing the trails on this phone."
                TrailRoutes.Load.EMPTY ->
                    "Couldn't load trails. Showing the saved ones."
                TrailRoutes.Load.READY -> null
            }
            if (message != null) view.showLoadProblem(message)
            showCurrent()
        }
    }

    fun doDelete(id: Long) {
        val context = view.contextIfAdded() ?: return
        val trail = AppData.trails.findOne(id)
        AppData.trails.delete(id)
        val uid = signedInUid()
        if (trail != null && trail.shared && trail.ownerUid.isNotEmpty() && trail.ownerUid == uid) {
            TrailCloud.removeShared(context, id)
        }
        TrailCloud.save(context)
        showCurrent()
    }

    fun doDeleteAll() {
        val context = view.contextIfAdded() ?: return
        AppData.trails.deleteAll()
        TrailCloud.save(context)
        showCurrent()
    }

    // locations come from every trail. the rows honour the current difficulty, location and sort.
    private fun showCurrent() {
        if (!view.filtersReady()) return
        val allLabel = view.allLabel()
        val trails = AppData.trails.findAll()
        view.showLocations(trails.map { it.location }.distinct().sorted())
        view.showTrails(
            applyFilters(
                trails,
                allLabel,
                view.selectedDifficulty(),
                view.selectedLocation(),
                view.selectedSort()
            )
        )
    }

    private fun applyFilters(
        trails: List<Trail>,
        allLabel: String,
        difficulty: String,
        location: String,
        sort: String
    ): List<Trail> {
        var visible = trails
        if (difficulty != allLabel) {
            visible = visible.filter { it.difficulty == difficulty }
        }
        if (location != allLabel) {
            visible = visible.filter { it.location == location }
        }
        return when (sort) {
            "Distance (shortest)" -> visible.sortedBy { it.distance }
            "Distance (longest)" -> visible.sortedByDescending { it.distance }
            "Rating (highest)" -> visible.sortedByDescending { it.rating }
            "Rating (lowest)" -> visible.sortedBy { it.rating }
            else -> visible.sortedBy { it.id }
        }
    }
}