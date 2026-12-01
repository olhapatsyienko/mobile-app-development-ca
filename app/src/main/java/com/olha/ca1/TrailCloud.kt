package com.olha.ca1

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// reads and writes the signed-in account's trail list at /{userId}/trails.
// photos stay on this phone. the phone still reads AppData while the app is open.
object TrailCloud {
    private const val NODE = "trails"
    // whose list is in AppData. a different login clears it before the next read.
    private var accountId: String? = null

    enum class Result { FOUND, MISSING, FAILED, OFF }

    fun load(context: Context, onDone: (Result) -> Unit) {
        val appContext = context.applicationContext
        AppFirebase.start(appContext)
        useAccount()
        val node = database(appContext)
        if (node == null) {
            // cloud is off, or nobody is signed in. this account's file still survives a restart.
            onDone(if (restoreLocal(appContext)) Result.FOUND else if (AppFirebase.ready(appContext)) Result.FAILED else Result.OFF)
            return
        }

        val uid = currentUid()
        node.get()
            .addOnSuccessListener { snap ->
                if (currentUid() != uid) {
                    onDone(Result.FAILED)
                    return@addOnSuccessListener
                }
                if (!snap.exists()) {
                    onDone(if (restoreLocal(appContext)) Result.FOUND else Result.MISSING)
                    return@addOnSuccessListener
                }
                val trails = fromSnapshot(snap)
                if (trails == null) {
                    onDone(if (restoreLocal(appContext)) Result.FOUND else Result.FAILED)
                    return@addOnSuccessListener
                }
                keepLocalPhotos(appContext, trails)
                AppData.trails.restore(trails)
                writeLocal(appContext, trails)
                AppData.loadedFromCloud = true
                onDone(Result.FOUND)
            }
            .addOnFailureListener {
                if (currentUid() != uid) {
                    onDone(Result.FAILED)
                    return@addOnFailureListener
                }
                if (restoreLocal(appContext)) {
                    onDone(Result.FOUND)
                    return@addOnFailureListener
                }
                onDone(Result.FAILED)
            }
    }

    fun save(context: Context) {
        val appContext = context.applicationContext
        val snapshot = AppData.trails.findAll().map { it.copy() }
        // write the phone copy before returning, so a restart cannot miss this change
        try {
            writeLocal(appContext, snapshot)
        } catch (_: Exception) {
            toast(appContext, "Couldn't save trails on this phone.")
        }
        val node = database(appContext) ?: return
        node.setValue(snapshot.map { trailMap(it) })
            .addOnFailureListener {
                toast(appContext, "Couldn't save trails to the database.")
            }
    }

    // another login must not keep this account's list, or the next screen shows it
    private fun useAccount() {
        val uid = currentUid() ?: return
        if (uid == accountId) return
        val switching = accountId != null
        accountId = uid
        if (!switching) return
        AppData.trails.restore(emptyList())
        AppData.loadedFromCloud = false
        AppData.loadedFromApi = false
    }

    private fun currentUid(): String? {
        return try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Exception) {
            null
        }
    }

    // one file per account. trails.json was a single copy for whoever logged in last.
    private fun localFile(context: Context): File? {
        val uid = currentUid() ?: return null
        return File(context.filesDir, "trails-$uid.json")
    }

    private fun writeLocal(context: Context, trails: List<Trail>) {
        val file = localFile(context) ?: return
        val array = JSONArray()
        for (trail in trails) {
            array.put(
                JSONObject()
                    .put("id", trail.id)
                    .put("name", trail.name)
                    .put("description", trail.description)
                    .put("location", trail.location)
                    .put("latitude", trail.latitude ?: JSONObject.NULL)
                    .put("longitude", trail.longitude ?: JSONObject.NULL)
                    .put("difficulty", trail.difficulty)
                    .put("distance", trail.distance)
                    .put("rating", trail.rating)
                    .put("image", trail.imageUri ?: "")
            )
        }
        file.writeText(JSONObject().put("trails", array).toString())
    }

    private fun restoreLocal(context: Context): Boolean {
        val file = localFile(context) ?: return false
        if (!file.exists()) return false
        val trails = parse(file.readBytes()) ?: return false
        AppData.trails.restore(trails)
        return true
    }

    // the cloud copy has no photos. keep a picture this phone already saved for the same trail.
    private fun keepLocalPhotos(context: Context, trails: List<Trail>) {
        val file = localFile(context) ?: return
        if (!file.exists()) return
        val saved = parse(file.readBytes()) ?: return
        val images = saved.associate { it.id to it.imageUri }
        for (trail in trails) {
            if (trail.imageUri.isNullOrBlank()) {
                trail.imageUri = images[trail.id]
            }
        }
    }

    @Synchronized
    private fun database(context: Context): DatabaseReference? {
        if (AppFirebase.start(context) == null) return null
        val uid = currentUid() ?: return null
        return try {
            // /trails was one list for every account. this one lives under the signed-in id.
            FirebaseDatabase.getInstance().reference.child(uid).child(NODE)
        } catch (_: Exception) {
            null
        }
    }

    private fun trailMap(trail: Trail): Map<String, Any> {
        val values = mutableMapOf<String, Any>(
            "id" to trail.id,
            "name" to trail.name,
            "description" to trail.description,
            "location" to trail.location,
            "difficulty" to trail.difficulty,
            "distance" to trail.distance,
            "rating" to trail.rating
        )
        trail.latitude?.let { values["latitude"] = it }
        trail.longitude?.let { values["longitude"] = it }
        return values
    }

    private fun fromSnapshot(snap: DataSnapshot): ArrayList<Trail>? {
        return try {
            ArrayList<Trail>().apply {
                for (child in snap.children) {
                    add(
                        Trail(
                            id = longValue(child, "id"),
                            name = child.child("name").getValue(String::class.java) ?: "",
                            description = child.child("description").getValue(String::class.java) ?: "",
                            location = child.child("location").getValue(String::class.java) ?: "",
                            latitude = optionalDouble(child, "latitude"),
                            longitude = optionalDouble(child, "longitude"),
                            difficulty = child.child("difficulty").getValue(String::class.java) ?: "",
                            distance = doubleValue(child, "distance"),
                            rating = doubleValue(child, "rating")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun longValue(snap: DataSnapshot, key: String): Long {
        return when (val value = snap.child(key).value) {
            is Long -> value
            is Int -> value.toLong()
            is Double -> value.toLong()
            is String -> value.toLongOrNull() ?: 0L
            else -> 0L
        }
    }

    // a missing coordinate stays empty. 0.0 would be a real point in the Gulf of Guinea :)
    private fun optionalDouble(snap: DataSnapshot, key: String): Double? {
        val child = snap.child(key)
        if (!child.exists()) return null
        return when (val value = child.value) {
            null -> null
            is Double -> value
            is Long -> value.toDouble()
            is Int -> value.toDouble()
            is String -> value.toDoubleOrNull()
            else -> null
        }
    }

    private fun doubleValue(snap: DataSnapshot, key: String): Double {
        return when (val value = snap.child(key).value) {
            is Double -> value
            is Long -> value.toDouble()
            is Int -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    private fun optionalDouble(item: JSONObject, key: String): Double? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optDouble(key)
        return value.takeUnless { it.isNaN() }
    }

    private fun parse(bytes: ByteArray): ArrayList<Trail>? {
        return try {
            val array = JSONObject(String(bytes, Charsets.UTF_8)).getJSONArray("trails")
            ArrayList<Trail>(array.length()).apply {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    val image = item.optString("image")
                    add(
                        Trail(
                            id = item.optLong("id"),
                            name = item.optString("name"),
                            description = item.optString("description"),
                            location = item.optString("location"),
                            latitude = optionalDouble(item, "latitude"),
                            longitude = optionalDouble(item, "longitude"),
                            difficulty = item.optString("difficulty"),
                            distance = item.optDouble("distance", 0.0),
                            rating = item.optDouble("rating", 0.0),
                            imageUri = image.takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun toast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}
