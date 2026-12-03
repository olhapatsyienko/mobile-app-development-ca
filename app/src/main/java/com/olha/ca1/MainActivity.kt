package com.olha.ca1

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        attachDrawer()
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val name = signedInName()
        findViewById<TextView>(R.id.signedInAs).apply {
            if (name.isEmpty()) {
                visibility = View.GONE
            } else {
                text = getString(R.string.signed_in_as, name)
            }
        }

        findViewById<Button>(R.id.viewTrailsButton).setOnClickListener {
            startActivity(Intent(this, TrailListActivity::class.java))
        }

        showHomePhoto()
    }

    // the first jpg png or webp in assets/photos
    private fun showHomePhoto() {
        val frame = findViewById<View>(R.id.homePhotoFrame)
        val photo = findViewById<ImageView>(R.id.homePhoto)
        val fileName = assets.list("photos").orEmpty()
            .filter { name ->
                name.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "webp")
            }
            .sorted()
            .firstOrNull()
        val bitmap = fileName?.let { decodeAsset("photos/$it") }
        val content = findViewById<View>(R.id.homeContent)
        if (bitmap == null) {
            // no photo: keep the title block centred on the page
            frame.visibility = View.GONE
            (content.layoutParams as ViewGroup.MarginLayoutParams).topMargin = 0
            content.requestLayout()
            return
        }
        photo.setImageBitmap(bitmap)
        findViewById<View>(R.id.homeTopSpace).visibility = View.GONE
        findViewById<View>(R.id.homeBottomSpace).visibility = View.GONE
        frame.visibility = View.VISIBLE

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
