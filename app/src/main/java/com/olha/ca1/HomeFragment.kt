package com.olha.ca1

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController

class HomeFragment : Fragment() {

    private var playedIntro = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val name = signedInName()
        view.findViewById<TextView>(R.id.signedInAs).apply {
            if (name.isEmpty()) {
                visibility = View.GONE
            } else {
                text = getString(R.string.signed_in_as, name)
            }
        }
        view.findViewById<View>(R.id.viewTrailsButton).setOnClickListener {
            findNavController().navigate(R.id.trailListFragment)
        }
        showHomePhoto(view)
    }

    // the first jpg png or webp in assets/photos
    private fun showHomePhoto(view: View) {
        val frame = view.findViewById<View>(R.id.homePhotoFrame)
        val photo = view.findViewById<ImageView>(R.id.homePhoto)
        val fileName = requireContext().assets.list("photos").orEmpty()
            .filter { name ->
                name.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "webp")
            }
            .sorted()
            .firstOrNull()
        val bitmap = fileName?.let { decodeAsset("photos/$it") }
        val content = view.findViewById<View>(R.id.homeContent)
        if (bitmap == null) {
            frame.visibility = View.GONE
            (content.layoutParams as ViewGroup.MarginLayoutParams).topMargin = 0
            content.requestLayout()
            return
        }
        photo.setImageBitmap(bitmap)
        view.findViewById<View>(R.id.homeTopSpace).visibility = View.GONE
        view.findViewById<View>(R.id.homeBottomSpace).visibility = View.GONE
        frame.visibility = View.VISIBLE
        if (playedIntro) {
            frame.alpha = 1f
            photo.scaleX = 1f
            photo.scaleY = 1f
            content.alpha = 1f
            content.translationY = 0f
            return
        }
        playedIntro = true

        // photo fades in while slowly settling from a slight zoom
        frame.alpha = 0f
        photo.scaleX = 1.08f
        photo.scaleY = 1.08f
        frame.animate()
            .alpha(1f)
            .setDuration(900)
            .setInterpolator(DecelerateInterpolator())
            .start()
        photo.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(2400)
            .setInterpolator(DecelerateInterpolator())
            .start()

        // title block rises in just after the photo
        val rise = 24f * resources.displayMetrics.density
        content.alpha = 0f
        content.translationY = rise
        content.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(250)
            .setDuration(800)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun decodeAsset(path: String): Bitmap? {
        val assets = requireContext().assets
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 1280 || bounds.outHeight / sample > 1280) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            assets.open(path).use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: Exception) {
            null
        }
    }
}
