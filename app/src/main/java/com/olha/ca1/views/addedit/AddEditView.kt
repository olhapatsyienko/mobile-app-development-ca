package com.olha.ca1.views.addedit

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.setFragmentResultListener
import androidx.navigation.fragment.findNavController
import com.olha.ca1.LOCATION_RESULT
import com.olha.ca1.R
import com.olha.ca1.TRAIL_RESULT
import com.olha.ca1.Trail
import com.olha.ca1.TrailImages

// this fragment is the view. it creates the presenter and passes itself.
class AddEditView : Fragment() {

    private lateinit var presenter: AddEditPresenter

    private lateinit var nameInput: EditText
    private lateinit var descriptionInput: EditText
    private lateinit var locationInput: EditText
    private lateinit var latitudeInput: EditText
    private lateinit var longitudeInput: EditText
    private lateinit var difficultyInput: Spinner
    private lateinit var distanceInput: EditText
    private lateinit var ratingInput: RatingBar
    private lateinit var imagePreview: ImageView

    private var selectedImageUri: Uri? = null
    // the view is destroyed while the map picker is open. coming back must not reload the saved trail over what was typed.
    private var formReady = false

    // gallery picker. a cancelled pick leaves the current preview alone
    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                val context = context ?: return@registerForActivityResult
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // some providers do not grant persistable access
                }

                val stored = TrailImages.keep(context, uri)
                if (stored == null) {
                    Toast.makeText(context, "Couldn't read that photo", Toast.LENGTH_SHORT).show()
                } else {
                    selectedImageUri = stored
                    showPreview(stored)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        presenter = AddEditPresenter(this)
        // the picker pops with the point that was confirmed. a cancel leaves the fields alone.
        setFragmentResultListener(LOCATION_RESULT) { _, bundle ->
            if (!::latitudeInput.isInitialized) return@setFragmentResultListener
            latitudeInput.setText(bundle.getDouble("latitude").toString())
            longitudeInput.setText(bundle.getDouble("longitude").toString())
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.activity_add_edit, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        nameInput = view.findViewById(R.id.nameInput)
        descriptionInput = view.findViewById(R.id.descriptionInput)
        locationInput = view.findViewById(R.id.locationInput)
        latitudeInput = view.findViewById(R.id.latitudeInput)
        longitudeInput = view.findViewById(R.id.longitudeInput)
        difficultyInput = view.findViewById(R.id.difficultyInput)
        distanceInput = view.findViewById(R.id.distanceInput)
        ratingInput = view.findViewById(R.id.ratingInput)
        imagePreview = view.findViewById(R.id.imageViewAdd)
        if (formReady) showPreview(selectedImageUri)

        view.findViewById<View>(R.id.imagePickButton).setOnClickListener {
            presenter.doSelectImage()
        }
        view.findViewById<View>(R.id.pickLocationButton).setOnClickListener {
            presenter.doSetLocation()
        }

        nameInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        descriptionInput.inputType =
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        locationInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        val coordinateInput = InputType.TYPE_CLASS_NUMBER or
            InputType.TYPE_NUMBER_FLAG_DECIMAL or
            InputType.TYPE_NUMBER_FLAG_SIGNED
        latitudeInput.inputType = coordinateInput
        longitudeInput.inputType = coordinateInput
        distanceInput.inputType =
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL

        val difficulties = resources.getStringArray(R.array.difficulty_levels)
        difficultyInput.adapter = ArrayAdapter(
            requireContext(),
            R.layout.spinner_item,
            difficulties
        ).also {
            it.setDropDownViewResource(R.layout.spinner_item)
        }

        val editingId = arguments?.getLong("id", -1L)?.takeIf { it != -1L }
        if (editingId != null) {
            view.findViewById<TextView>(R.id.formTitle).text = "Edit Trail"
        }
        if (!formReady) presenter.doLoad(editingId)
        formReady = true

        view.findViewById<View>(R.id.saveButton).setOnClickListener { presenter.doAddOrSave() }
        view.findViewById<View>(R.id.cancelButton).setOnClickListener { presenter.doCancel() }
    }

    fun contextIfAdded(): Context? = if (isAdded) context else null

    fun nameText(): String = nameInput.text.toString().trim()

    fun descriptionText(): String = descriptionInput.text.toString().trim()

    fun locationText(): String = locationInput.text.toString().trim()

    fun latitudeText(): String = latitudeInput.text.toString().trim()

    fun longitudeText(): String = longitudeInput.text.toString().trim()

    fun distanceText(): String = distanceInput.text.toString().trim()

    fun difficulty(): String = difficultyInput.selectedItem.toString()

    fun rating(): Double = ratingInput.rating.toDouble()

    fun imageUri(): String? = selectedImageUri?.toString()

    fun showNameError(message: String?) {
        nameInput.error = message
    }

    fun showDescriptionError(message: String?) {
        descriptionInput.error = message
    }

    fun showLocationError(message: String?) {
        locationInput.error = message
    }

    fun showLatitudeError(message: String?) {
        latitudeInput.error = message
    }

    fun showLongitudeError(message: String?) {
        longitudeInput.error = message
    }

    fun showDistanceError(message: String?) {
        distanceInput.error = message
    }

    fun showTrail(trail: Trail) {
        nameInput.setText(trail.name)
        descriptionInput.setText(trail.description)
        locationInput.setText(trail.location)
        latitudeInput.setText(trail.latitude?.toString().orEmpty())
        longitudeInput.setText(trail.longitude?.toString().orEmpty())
        val difficultyIndex = (difficultyInput.adapter as ArrayAdapter<String>)
            .getPosition(trail.difficulty)
        if (difficultyIndex >= 0) {
            difficultyInput.setSelection(difficultyIndex)
        }
        distanceInput.setText(trail.distance.toString())
        ratingInput.rating = trail.rating.toFloat()

        selectedImageUri = trail.imageUri?.let { Uri.parse(it) }
        showPreview(selectedImageUri)
    }

    fun showMissingTrail() {
        val context = contextIfAdded() ?: return
        Toast.makeText(context, "Trail not found", Toast.LENGTH_SHORT).show()
        close()
    }

    fun showSaved(message: String, id: Long) {
        val context = contextIfAdded() ?: return
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        setFragmentResult(TRAIL_RESULT, bundleOf("id" to id))
        close()
    }

    fun openGallery() {
        imagePicker.launch(arrayOf("image/*"))
    }

    fun openMapPicker() {
        val editingId = arguments?.getLong("id", -1L) ?: -1L
        val args = bundleOf("id" to editingId)
        val latitude = latitudeText().toDoubleOrNull()
        val longitude = longitudeText().toDoubleOrNull()
        if (latitude != null && longitude != null) {
            args.putString("latitude", latitude.toString())
            args.putString("longitude", longitude.toString())
        }
        val name = nameText()
        if (name.isNotEmpty()) args.putString("title", name)
        findNavController().navigate(R.id.mapPickerFragment, args)
    }

    fun close() {
        findNavController().popBackStack()
    }

    // placeholder until a photo is chosen or restored from the trail
    private fun showPreview(uri: Uri?) {
        if (!::imagePreview.isInitialized) return
        val preview = imagePreview
        val bitmap = uri?.let { TrailImages.load(requireContext(), it) }
        if (bitmap != null) {
            preview.scaleType = ImageView.ScaleType.CENTER_CROP
            preview.setImageBitmap(bitmap)
        } else {
            preview.scaleType = ImageView.ScaleType.CENTER
            preview.setImageResource(android.R.drawable.ic_menu_gallery)
        }
    }
}
