package com.olha.ca1

import java.util.concurrent.atomic.AtomicLong

class TrailList {
    private val trails = ArrayList<Trail>()
    private val lastId = AtomicLong(0L) 

    fun findAll(): List<Trail> {
        return trails
    }

    fun create(trail: Trail) {
        trail.id = lastId.incrementAndGet()
        trails.add(trail)
    }

    // keeps the id it was given. the counter moves only when that id is higher.
    fun addKeptId(trail: Trail) {
        trails.add(trail)
        if (trail.id > lastId.get()) lastId.set(trail.id)
    }

    fun replaceAll(newTrails: List<Trail>) {
        val incoming = newTrails.toList()
        trails.clear()
        lastId.set(0L)
        incoming.forEach { create(it) }
    }

    // puts a saved list back as it was, including the ids
    fun restore(saved: List<Trail>) {
        trails.clear()
        trails.addAll(saved)
        lastId.set(saved.maxOfOrNull { it.id } ?: 0L)
    }

    fun update(trail: Trail): Boolean {
        val found = findOne(trail.id)
        return if (found != null) {
            found.name = trail.name
            found.description = trail.description
            found.location = trail.location
            found.latitude = trail.latitude
            found.longitude = trail.longitude
            found.difficulty = trail.difficulty
            found.distance = trail.distance
            found.rating = trail.rating
            found.imageUri = trail.imageUri
            found.ownerUid = trail.ownerUid
            found.ownerName = trail.ownerName
            found.shared = trail.shared
            found.pendingShare = trail.pendingShare
            true
        } else {
            false
        }
    }

    fun delete(id: Long): Boolean {
        val found = findOne(id)
        return if (found != null) {
            trails.remove(found)
            true
        } else {
            false
        }
    }

    // clears every trail. the next one added starts again at id 1
    fun deleteAll() {
        trails.clear()
        lastId.set(0L)
    }

    fun findOne(id: Long): Trail? {
        return trails.find { t -> t.id == id }
    }
}
