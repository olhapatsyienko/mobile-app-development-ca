package com.olha.ca1

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.doOnPreDraw
import com.google.android.material.button.MaterialButton

const val EXTRA_PHOTO_TRANSITION = "photoTransition"

fun trailPhotoTransitionName(trailId: Long) = "trailPhoto_$trailId"

// shows one trail and does not change it. edit opens the form for the same id.
class TrailActivity : AppCompatActivity() {

    private var trailId: Long = -1L
    private var waitingForPhotoTransition = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        trailId = intent.getLongExtra("id", -1L)
        if (trailId == -1L) {
            finish()
            return
        }

        val photoTransition = intent.getStringExtra(EXTRA_PHOTO_TRANSITION)
        if (!photoTransition.isNullOrEmpty()) {
            postponeEnterTransition()
            waitingForPhotoTransition = true
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_trail)
        if (!photoTransition.isNullOrEmpty()) {
            ViewCompat.setTransitionName(findViewById(R.id.trailPhoto), photoTransition)
        }
        attachDrawer()

        findViewById<MaterialButton>(R.id.editButton).setOnClickListener {
            startActivity(
                Intent(this, AddEditActivity::class.java).putExtra("id", trailId)
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        showTrail()
    }

    // reads the trail again so a save on the edit screen shows up on the way back
    private fun showTrail() {
        val trail = AppData.trails.findOne(trailId)
        if (trail == null) {
            Toast.makeText(this, "Trail not found", Toast.LENGTH_SHORT).show()
            if (waitingForPhotoTransition) {
                waitingForPhotoTransition = false
                startPostponedEnterTransition()
            }
            finish()
            return
        }

        findViewById<TextView>(R.id.nameText).text = trail.name
        findViewById<TextView>(R.id.descriptionText).text = trail.description
        findViewById<TextView>(R.id.locationText).text = trail.location
        findViewById<TextView>(R.id.difficultyText).text = trail.difficulty
        findViewById<TextView>(R.id.distanceText).text = trail.distance.toString()
        findViewById<RatingBar>(R.id.ratingView).rating = trail.rating.toFloat()
        findViewById<TextView>(R.id.walkedOnText).text = ""
        findViewById<TextView>(R.id.latitudeText).text = trail.latitude?.toString().orEmpty()
        findViewById<TextView>(R.id.longitudeText).text = trail.longitude?.toString().orEmpty()
        showPhoto(trail.imageUri?.let { Uri.parse(it) })
        releasePhotoTransition()
    }

    // the enter waits until this photo is on screen, then Back plays that move in reverse
    private fun releasePhotoTransition() {
        if (!waitingForPhotoTransition) return
        waitingForPhotoTransition = false
        findViewById<View>(R.id.trailPhoto).doOnPreDraw {
            startPostponedEnterTransition()
        }
    }

    private fun showPhoto(uri: Uri?) {
        val photo = findViewById<ImageView>(R.id.trailPhoto)
        val bitmap = uri?.let { TrailImages.load(this, it) }
        if (bitmap != null) {
            photo.scaleType = ImageView.ScaleType.CENTER_CROP
            photo.setImageBitmap(bitmap)
        } else {
            photo.scaleType = ImageView.ScaleType.CENTER
            photo.setImageResource(android.R.drawable.ic_menu_gallery)
        }
    }
}