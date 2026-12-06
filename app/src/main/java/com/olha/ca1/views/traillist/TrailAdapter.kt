package com.olha.ca1.views.traillist

import android.graphics.drawable.Drawable
import android.net.Uri
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.olha.ca1.R
import com.olha.ca1.Trail
import com.olha.ca1.TrailImages
import com.olha.ca1.trailPhotoTransitionName

// one row per trail. a tap opens it; edit and delete stay on the overflow menu
class TrailAdapter(
    private var trails: List<Trail>,
    private val onOpen: (Trail, ImageView) -> Unit,
    private val onEdit: (Trail) -> Unit,
    private val onDelete: (Trail) -> Unit
) : RecyclerView.Adapter<TrailAdapter.TrailViewHolder>() {

    // holds the views for a single item_trail row so they are not looked up on every bind
    class TrailViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val trailImage: ImageView = itemView.findViewById(R.id.trailImage)
        val nameText: TextView = itemView.findViewById(R.id.nameText)
        val descriptionText: TextView = itemView.findViewById(R.id.descriptionText)
        val locationText: TextView = itemView.findViewById(R.id.locationText)
        val detailsText: TextView = itemView.findViewById(R.id.detailsText)
        val moreButton: MaterialButton = itemView.findViewById(R.id.moreButton)
    }

    // builds a new row when the list needs one that is not already on screen
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TrailViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_trail, parent, false)
        return TrailViewHolder(view)
    }

    // fills a recycled row with the trail at this position
    override fun onBindViewHolder(holder: TrailViewHolder, position: Int) {
        val trail = trails[position]
        val context = holder.itemView.context

        val imageUri = trail.imageUri?.let { Uri.parse(it) }
        val bitmap = imageUri?.let { TrailImages.load(context, it) }
        if (bitmap != null) {
            holder.trailImage.scaleType = ImageView.ScaleType.CENTER_CROP
            holder.trailImage.setImageBitmap(bitmap)
        } else {
            holder.trailImage.scaleType = ImageView.ScaleType.CENTER
            holder.trailImage.setImageResource(android.R.drawable.ic_menu_gallery)
        }

        // the same name is set on the detail photo, so this image can move into that screen
        // a shared name on every row would send Back to the wrong trail
        ViewCompat.setTransitionName(holder.trailImage, trailPhotoTransitionName(trail.id))

        holder.nameText.text = "${trail.id}: ${trail.name}"
        holder.descriptionText.text = trail.description
        holder.locationText.text = trail.location
        holder.detailsText.text =
            "Difficulty: ${trail.difficulty}  |  ${trail.distance} km  |  Rating: ${trail.rating}"

        holder.itemView.setOnClickListener { onOpen(trail, holder.trailImage) }

        // the overflow button opens Edit and Delete for this trail
        holder.moreButton.setOnClickListener { view ->
            val popupContext = ContextThemeWrapper(context, R.style.ThemeOverlay_HikingHub_PopupMenu)
            PopupMenu(popupContext, view).apply {
                menuInflater.inflate(R.menu.trail_item_menu, menu)
                setForceShowIcon(true)

                val forest = ContextCompat.getColor(context, R.color.forest)
                val orange = ContextCompat.getColor(context, R.color.trail_orange)

                // edit stays forest green and Delete uses the trail orange
                menu.findItem(R.id.action_edit).apply {
                    title = coloredTitle("Edit", forest)
                    icon = tintedIcon(
                        ContextCompat.getDrawable(context, android.R.drawable.ic_menu_edit),
                        forest
                    )
                }
                menu.findItem(R.id.action_delete).apply {
                    title = coloredTitle("Delete", orange)
                    icon = tintedIcon(
                        ContextCompat.getDrawable(context, android.R.drawable.ic_menu_delete),
                        orange
                    )
                }

                setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        R.id.action_edit -> {
                            onEdit(trail)
                            true
                        }
                        R.id.action_delete -> {
                            onDelete(trail)
                            true
                        }
                        else -> false
                    }
                }
                show()
            }
        }
    }

    // menu titles are plain strings, so the colour is applied with a span
    private fun coloredTitle(text: String, color: Int): CharSequence {
        return SpannableString(text).apply {
            setSpan(ForegroundColorSpan(color), 0, length, 0)
        }
    }

    // mutate first so tinting this icon does not change other uses of the same drawable
    private fun tintedIcon(drawable: Drawable?, color: Int): Drawable? {
        return drawable?.mutate()?.let {
            DrawableCompat.wrap(it).also { wrapped ->
                DrawableCompat.setTint(wrapped, color)
            }
        }
    }

    override fun getItemCount(): Int = trails.size

    // the list screen calls this after a filter, sort, load or delete
    fun updateTrails(newTrails: List<Trail>) {
        trails = newTrails
        notifyDataSetChanged()
    }
}