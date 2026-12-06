package com.olha.ca1

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// loads trail coordinates so the map can pin every route that has a start point
object TrailRoutes {
    enum class Load { READY, FAILED, EMPTY }

    private val main = Handler(Looper.getMainLooper())
    private var loading = false
    private var generation = 0
    private val waiting = ArrayList<(Load) -> Unit>()

    private const val TRAIL_API_URL =
        "https://services-eu1.arcgis.com/CltcWyRoZmdwaB7T/ArcGIS/rest/services/" +
            "GetIrelandActiveTrailRoutes/FeatureServer/0/query" +
            "?where=Activity%3D%27Walking%27" +
            "&outFields=Name,Description,County,Difficulty,LengthKm" +
            "&returnGeometry=true&outSR=4326&maxAllowableOffset=0.0001&geometryPrecision=5" +
            "&f=json&resultRecordCount=100"

    // sign out: a download still running must not save itself onto the next account
    fun cancelInFlight() {
        synchronized(this) {
            generation++
            loading = false
            waiting.clear()
        }
    }

    fun ensure(context: Context, onReady: (Load) -> Unit) {
        val app = context.applicationContext
        applyKnownStarts()
        val started = synchronized(this) {
            if (loading) {
                waiting.add(onReady)
                return
            }
            loading = true
            generation
        }

        if (AppData.loadedFromCloud || AppData.loadedFromApi) {
            deliverPersonal(app, started, onReady)
            return
        }

        TrailCloud.load(app) { result ->
            if (!current(started)) return@load
            when (result) {
                TrailCloud.Result.FOUND -> {
                    applyKnownStarts()
                    deliverPersonal(app, started, onReady)
                }
                TrailCloud.Result.MISSING -> replaceFromNetwork(app, upload = true, started, onReady)
                TrailCloud.Result.OFF -> replaceFromNetwork(app, upload = false, started, onReady)
                TrailCloud.Result.FAILED -> finish(Load.FAILED, onReady)
            }
        }
    }

    // the account list is in memory. shared trails are added before the screen reads it.
    private fun deliverPersonal(app: Context, started: Int, onReady: (Load) -> Unit) {
        val ready = {
            if (current(started)) {
                mergeShared(app, started) {
                    if (current(started)) finish(Load.READY, onReady)
                }
            }
        }
        if (missing()) fillMissing(app, started, ready) else ready()
    }

    // a shared id already on this account is left as it is. catalogue trails are not in this node.
    private fun mergeShared(context: Context, started: Int, onDone: () -> Unit) {
        TrailCloud.readShared(context) { incoming ->
            if (!current(started)) return@readShared
            if (incoming != null) {
                val have = AppData.trails.findAll().map { it.id }.toHashSet()
                for (trail in incoming) {
                    if (trail.id !in have) AppData.trails.addKeptId(trail)
                }
            }
            onDone()
        }
    }

    private fun current(started: Int): Boolean {
        return synchronized(this) { started == generation }
    }

    private fun replaceFromNetwork(
        context: Context,
        upload: Boolean,
        started: Int,
        onReady: (Load) -> Unit
    ) {
        Thread {
            val trails = try {
                download()
            } catch (_: Exception) {
                emptyList()
            }
            main.post {
                if (!current(started)) return@post
                if (trails.isEmpty()) {
                    mergeShared(context, started) {
                        if (current(started)) finish(Load.EMPTY, onReady)
                    }
                    return@post
                }
                AppData.trails.replaceAll(trails)
                AppData.loadedFromApi = true
                if (upload) TrailCloud.save(context)
                mergeShared(context, started) {
                    if (current(started)) finish(Load.READY, onReady)
                }
            }
        }.start()
    }

    private fun fillMissing(context: Context, started: Int, onDone: () -> Unit) {
        Thread {
            val located = try {
                download()
            } catch (_: Exception) {
                emptyList()
            }
            main.post {
                if (!current(started)) return@post
                if (located.isNotEmpty()) {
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
                    if (changed) TrailCloud.save(context)
                }
                onDone()
            }
        }.start()
    }

    private fun finish(result: Load, onReady: (Load) -> Unit) {
        val pending = synchronized(this) {
            loading = false
            val copy = waiting.toList()
            waiting.clear()
            copy
        }
        onReady(result)
        pending.forEach { it(result) }
    }

    private fun missing(): Boolean {
        return AppData.trails.findAll().any { it.latitude == null || it.longitude == null }
    }

    // the built-in routes, so a saved copy from before coordinates still has a pin straight away
    private fun applyKnownStarts() {
        val starts = mapOf(
            "barrow way" to (52.48709 to -6.92679),
            "grand canal way" to (53.2811 to -6.85872),
            "ballyhoura way" to (52.23704 to -8.88743),
            "burren way" to (52.92115 to -9.35035),
            "sligo way" to (54.08893 to -8.93645),
            "croagh patrick heritage trail" to (53.80477 to -9.13115),
            "kerry way" to (52.05195 to -9.97917)
        )
        for (trail in AppData.trails.findAll()) {
            if (trail.latitude != null && trail.longitude != null) continue
            val start = starts[trail.name.trim().lowercase()] ?: continue
            trail.latitude = start.first
            trail.longitude = start.second
        }
    }

    private fun download(): List<Trail> {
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

    private fun shortenDescription(value: String): String {
        val text = value.replace("\\s+".toRegex(), " ").trim()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) {
            return "No description for this trail."
        }
        if (text.length <= 160) return text
        val end = text.lastIndexOf(' ', 160).takeIf { it >= 100 } ?: 160
        return text.substring(0, end).trimEnd() + "..."
    }
}