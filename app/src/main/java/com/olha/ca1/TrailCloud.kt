package com.olha.ca1

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// reads and writes the signed-in account's trail list at /{userId}/trails.
// photos stay on this phone. the phone still reads AppData while the app is open.
object TrailCloud {
    private const val NODE = "trails"
    private const val SHARED = "shared"
    private const val NEXT_ID = "nextId"
    private const val FIRST_SHARED_ID = 1_000_000L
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
            val found = restoreLocal(appContext)
            if (found) resumePending(appContext)
            onDone(if (found) Result.FOUND else if (AppFirebase.ready(appContext)) Result.FAILED else Result.OFF)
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
                    val found = restoreLocal(appContext)
                    if (found) resumePending(appContext)
                    onDone(if (found) Result.FOUND else Result.MISSING)
                    return@addOnSuccessListener
                }
                val trails = fromSnapshot(snap)
                if (trails == null) {
                    val found = restoreLocal(appContext)
                    if (found) resumePending(appContext)
                    onDone(if (found) Result.FOUND else Result.FAILED)
                    return@addOnSuccessListener
                }
                keepLocalPhotos(appContext, trails)
                AppData.trails.restore(trails)
                writeLocal(appContext, trails)
                AppData.loadedFromCloud = true
                resumePending(appContext)
                onDone(Result.FOUND)
            }
            .addOnFailureListener {
                if (currentUid() != uid) {
                    onDone(Result.FAILED)
                    return@addOnFailureListener
                }
                if (restoreLocal(appContext)) {
                    resumePending(appContext)
                    onDone(Result.FOUND)
                    return@addOnFailureListener
                }
                onDone(Result.FAILED)
            }
    }

    fun save(context: Context) {
        val appContext = context.applicationContext
        // the phone copy is written first, so a restart cannot miss this change
        try {
            writeLocal(appContext, personalSnapshot())
        } catch (_: Exception) {
            toast(appContext, "Couldn't save trails on this phone.")
        }
        flushPending(appContext)
    }

    // a shared trail belongs on this account only when this account created it
    private fun personalSnapshot(): List<Trail> {
        val uid = currentUid()
        return AppData.trails.findAll()
            .filter { trail -> !trail.shared || trail.ownerUid == uid }
            .map { it.copy() }
    }

    // a trail kept on the phone after a failed id allocation is published on the next open
    private fun resumePending(context: Context) {
        val uid = currentUid() ?: return
        val waiting = AppData.trails.findAll().any { trail ->
            trail.pendingShare && trail.ownerUid == uid
        }
        if (waiting) save(context)
    }

    private fun writePersonalCloud(context: Context) {
        val node = database(context) ?: return
        node.setValue(personalSnapshot().map { trailMap(it) })
            .addOnFailureListener {
                toast(context, "Couldn't save trails to the database.")
            }
    }

    // one publish at a time. a save during it runs again once the shared write has settled.
    private var flushing = false
    private var flushAgain = false

    private fun flushPending(context: Context) {
        if (flushing) {
            flushAgain = true
            return
        }
        val uid = currentUid()
        val pending = AppData.trails.findAll().filter { trail ->
            trail.pendingShare && uid != null && trail.ownerUid == uid
        }
        if (pending.isEmpty()) {
            writePersonalCloud(context)
            return
        }
        flushing = true
        publishPending(context, pending, 0) {
            flushing = false
            try {
                writeLocal(context, personalSnapshot())
            } catch (_: Exception) {
                toast(context, "Couldn't save trails on this phone.")
            }
            writePersonalCloud(context)
            if (flushAgain) {
                flushAgain = false
                flushPending(context)
            }
        }
    }

    // gives a pending trail the next shared id and clears the flag only after that write lands
    private fun publishPending(context: Context, pending: List<Trail>, index: Int, onDone: () -> Unit) {
        if (index >= pending.size) {
            onDone()
            return
        }
        val localId = pending[index].id
        allocateSharedId(context) { newId ->
            val current = AppData.trails.findOne(localId)
            if (newId == null || current == null || !current.pendingShare) {
                publishPending(context, pending, index + 1, onDone)
                return@allocateSharedId
            }
            val uid = currentUid().orEmpty()
            val published = current.copy(
                id = newId,
                shared = true,
                pendingShare = false,
                ownerUid = current.ownerUid.ifBlank { uid },
                ownerName = current.ownerName.ifBlank { signedInName() }
            )
            writeShared(context, published) { ok ->
                if (ok) {
                    AppData.trails.delete(localId)
                    AppData.trails.addKeptId(published)
                }
                publishPending(context, pending, index + 1, onDone)
            }
        }
    }

    // /shared/nextId. the first id is 1000000, and each call takes the next one.
    fun allocateSharedId(context: Context, onId: (Long?) -> Unit) {
        val node = sharedRoot(context.applicationContext)?.child(NEXT_ID)
        if (node == null) {
            onId(null)
            return
        }
        node.runTransaction(object : Transaction.Handler {
            override fun doTransaction(currentData: MutableData): Transaction.Result {
                val current = longOrNull(currentData.value)
                val next = if (current == null || current < FIRST_SHARED_ID) {
                    FIRST_SHARED_ID
                } else {
                    current + 1
                }
                currentData.value = next
                return Transaction.success(currentData)
            }

            override fun onComplete(
                error: DatabaseError?,
                committed: Boolean,
                snapshot: DataSnapshot?
            ) {
                if (error != null || !committed || snapshot == null) {
                    onId(null)
                    return
                }
                onId(longOrNull(snapshot.value))
            }
        })
    }

    // /shared/trails. an empty node is an empty list. null means the read failed.
    fun readShared(context: Context, onDone: (List<Trail>?) -> Unit) {
        val node = sharedRoot(context.applicationContext)?.child(NODE)
        if (node == null) {
            onDone(null)
            return
        }
        node.get()
            .addOnSuccessListener { snap ->
                if (!snap.exists()) {
                    onDone(emptyList())
                    return@addOnSuccessListener
                }
                val trails = fromSnapshot(snap)
                if (trails == null) {
                    onDone(null)
                    return@addOnSuccessListener
                }
                for (trail in trails) {
                    trail.shared = true
                    trail.pendingShare = false
                }
                onDone(trails)
            }
            .addOnFailureListener { onDone(null) }
    }

    // one child at /shared/trails/{id}. the stored copy is marked shared.
    fun writeShared(context: Context, trail: Trail, onDone: (Boolean) -> Unit = {}) {
        val appContext = context.applicationContext
        val node = sharedRoot(appContext)?.child(NODE)
        if (node == null) {
            onDone(false)
            return
        }
        val stored = trail.copy(shared = true, pendingShare = false)
        node.child(stored.id.toString()).setValue(trailMap(stored))
            .addOnSuccessListener { onDone(true) }
            .addOnFailureListener {
                toast(appContext, "Couldn't save the shared trail.")
                onDone(false)
            }
    }

    fun removeShared(context: Context, id: Long) {
        val appContext = context.applicationContext
        val node = sharedRoot(appContext)?.child(NODE) ?: return
        node.child(id.toString()).removeValue()
            .addOnFailureListener {
                toast(appContext, "Couldn't remove the shared trail.")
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
                    .put("ownerUid", trail.ownerUid)
                    .put("ownerName", trail.ownerName)
                    .put("shared", trail.shared)
                    .put("pendingShare", trail.pendingShare)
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

    // /shared, for the public list and the id counter. no account id on this path.
    private fun sharedRoot(context: Context): DatabaseReference? {
        if (AppFirebase.start(context) == null) return null
        return try {
            FirebaseDatabase.getInstance().reference.child(SHARED)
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
            "rating" to trail.rating,
            "ownerUid" to trail.ownerUid,
            "ownerName" to trail.ownerName,
            "shared" to trail.shared,
            "pendingShare" to trail.pendingShare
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
                            rating = doubleValue(child, "rating"),
                            ownerUid = child.child("ownerUid").getValue(String::class.java) ?: "",
                            ownerName = child.child("ownerName").getValue(String::class.java) ?: "",
                            shared = boolValue(child, "shared"),
                            pendingShare = boolValue(child, "pendingShare")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun longValue(snap: DataSnapshot, key: String): Long {
        return longOrNull(snap.child(key).value) ?: 0L
    }

    // a missing flag stays false, including trails saved before sharing existed
    private fun boolValue(snap: DataSnapshot, key: String): Boolean {
        val child = snap.child(key)
        if (!child.exists()) return false
        return when (val value = child.value) {
            is Boolean -> value
            is String -> value.equals("true", ignoreCase = true)
            is Long -> value != 0L
            is Int -> value != 0
            else -> false
        }
    }

    private fun longOrNull(value: Any?): Long? {
        return when (value) {
            is Long -> value
            is Int -> value.toLong()
            is Double -> value.toLong()
            is String -> value.toLongOrNull()
            else -> null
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
                            imageUri = image.takeIf { it.isNotBlank() },
                            ownerUid = item.optString("ownerUid"),
                            ownerName = item.optString("ownerName"),
                            shared = item.optBoolean("shared", false),
                            pendingShare = item.optBoolean("pendingShare", false)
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
