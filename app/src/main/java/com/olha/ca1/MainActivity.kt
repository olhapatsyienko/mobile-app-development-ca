package com.olha.ca1

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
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

        findViewById<Button>(R.id.viewTrailsButton).setOnClickListener {
            startActivity(Intent(this, TrailListActivity::class.java))
        }

        showHomePhoto()
    }

    // the first jpg, png, or webp in assets/photos
    private fun showHomePhoto() {
        val photo = findViewById<ImageView>(R.id.homePhoto)
        val fileName = assets.list("photos").orEmpty()
            .filter { name ->
                name.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "webp")
            }
            .sorted()
            .firstOrNull()
        val bitmap = fileName?.let { decodeAsset("photos/$it") }
        if (bitmap == null) {
            photo.visibility = View.GONE
            return
        }
        photo.clipToOutline = true
        photo.setImageBitmap(bitmap)
        photo.visibility = View.VISIBLE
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
