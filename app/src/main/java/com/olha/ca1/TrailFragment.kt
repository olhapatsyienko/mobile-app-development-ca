package com.olha.ca1

import android.net.Uri
import android.os.Bundle
import android.transition.TransitionInflater
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResultListener
import androidx.navigation.fragment.findNavController

fun trailPhotoTransitionName(trailId: Long) = "trailPhoto_$trailId"

// shows one trail and does not change it. edit opens the form for the same id.
class TrailFragment : Fragment() {

    private var trailId: Long = -1L
    private var waitingForPhotoTransition = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedElementEnterTransition = TransitionInflater.from(requireContext())
            .inflateTransition(android.R.transition.move)
        trailId = arguments?.getLong("id", -1L) ?: -1L
        // edit saves and pops, so the open trail is read again from that result
        setFragmentResultListener(TRAIL_RESULT) { _, _ ->
            if (view != null) showTrail()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.activity_trail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (trailId == -1L) {
            findNavController().popBackStack()
            return
        }

        val photo = view.findViewById<View>(R.id.trailPhoto)
        ViewCompat.setTransitionName(photo, trailPhotoTransitionName(trailId))
        postponeEnterTransition()
        waitingForPhotoTransition = true

        view.findViewById<View>(R.id.editButton).setOnClickListener {
            findNavController().navigate(
                R.id.addEditFragment,
                bundleOf("id" to trailId)
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isAdded || trailId == -1L) return
        showTrail()
    }

    // reads the trail again so a save on the edit screen shows up on the way back
    private fun showTrail() {
        val root = view ?: return
        val trail = AppData.trails.findOne(trailId)
        if (trail == null) {
            Toast.makeText(requireContext(), "Trail not found", Toast.LENGTH_SHORT).show()
            releasePhotoTransition()
            findNavController().popBackStack()
            return
        }

        root.findViewById<TextView>(R.id.nameText).text = trail.name
        root.findViewById<TextView>(R.id.descriptionText).text = trail.description
        root.findViewById<TextView>(R.id.locationText).text = trail.location
        root.findViewById<TextView>(R.id.difficultyText).text = trail.difficulty
        root.findViewById<TextView>(R.id.distanceText).text = trail.distance.toString()
        root.findViewById<RatingBar>(R.id.ratingView).rating = trail.rating.toFloat()
        root.findViewById<TextView>(R.id.walkedOnText).text = ""
        root.findViewById<TextView>(R.id.latitudeText).text = trail.latitude?.toString().orEmpty()
        root.findViewById<TextView>(R.id.longitudeText).text = trail.longitude?.toString().orEmpty()
        showPhoto(trail.imageUri?.let { Uri.parse(it) })
        releasePhotoTransition()
    }

    // the enter waits until this photo is on screen, then Back plays that move in reverse
    private fun releasePhotoTransition() {
        if (!waitingForPhotoTransition) return
        waitingForPhotoTransition = false
        val photo = view?.findViewById<View>(R.id.trailPhoto) ?: return
        photo.doOnPreDraw { startPostponedEnterTransition() }
    }

    private fun showPhoto(uri: Uri?) {
        val photo = view?.findViewById<ImageView>(R.id.trailPhoto) ?: return
        val bitmap = uri?.let { TrailImages.load(requireContext(), it) }
        if (bitmap != null) {
            photo.scaleType = ImageView.ScaleType.CENTER_CROP
            photo.setImageBitmap(bitmap)
        } else {
            photo.scaleType = ImageView.ScaleType.CENTER
            photo.setImageResource(android.R.drawable.ic_menu_gallery)
        }
    }
}
