package com.olha.ca1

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

class AddEditFragment : Fragment() {

    private lateinit var nameInput: EditText
    private lateinit var descriptionInput: EditText
    private lateinit var locationInput: EditText
    private lateinit var latitudeInput: EditText
    private lateinit var longitudeInput: EditText
    private lateinit var difficultyInput: Spinner
    private lateinit var distanceInput: EditText
    private lateinit var ratingInput: RatingBar
    private lateinit var imagePreview: ImageView

    private var editingId: Long? = null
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
        editingId = arguments?.getLong("id", -1L)?.takeIf { it != -1L }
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
            imagePicker.launch(arrayOf("image/*"))
        }

        view.findViewById<View>(R.id.pickLocationButton).setOnClickListener {
            val args = bundleOf("id" to (editingId ?: -1L))
            val latitude = latitudeInput.text.toString().trim().toDoubleOrNull()
            val longitude = longitudeInput.text.toString().trim().toDoubleOrNull()
            if (latitude != null && longitude != null) {
                args.putString("latitude", latitude.toString())
                args.putString("longitude", longitude.toString())
            }
            val name = nameInput.text.toString().trim()
            if (name.isNotEmpty()) args.putString("title", name)
            findNavController().navigate(R.id.mapPickerFragment, args)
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

        if (editingId != null) {
            view.findViewById<TextView>(R.id.formTitle).text = "Edit Trail"
            if (!formReady) loadExistingTrail(editingId!!)
        }
        formReady = true

        view.findViewById<View>(R.id.saveButton).setOnClickListener { saveTrail() }
        view.findViewById<View>(R.id.cancelButton).setOnClickListener {
            findNavController().popBackStack()
        }
    }

    private fun loadExistingTrail(id: Long) {
        val trail = AppData.trails.findOne(id)

        if (trail == null) {
            Toast.makeText(requireContext(), "Trail not found", Toast.LENGTH_SHORT).show()
            findNavController().popBackStack()
            return
        }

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

    private fun saveTrail() {
        val name = nameInput.text.toString().trim()
        val description = descriptionInput.text.toString().trim()
        val location = locationInput.text.toString().trim()
        val difficulty = difficultyInput.selectedItem.toString()

        if (!isValidText(name)) {
            nameInput.error = "Enter a name using letters"
            return
        }

        if (!isValidText(description)) {
            descriptionInput.error = "Enter a description using letters"
            return
        }

        if (!isValidText(location)) {
            locationInput.error = "Enter a location using letters"
            return
        }

        val latitude = readCoordinate(latitudeInput)
        if (latitudeInput.error != null) return
        val longitude = readCoordinate(longitudeInput)
        if (longitudeInput.error != null) return

        val distance = distanceInput.text.toString().trim().toDoubleOrNull()
        if (distance == null || distance < 0) {
            distanceInput.error = "Enter a valid number (km)"
            return
        }

        val rating = ratingInput.rating.toDouble()
        val savedId: Long

        if (editingId == null) {
            val trail = Trail(
                name = name,
                description = description,
                location = location,
                latitude = latitude,
                longitude = longitude,
                difficulty = difficulty,
                distance = distance,
                rating = rating,
                imageUri = selectedImageUri?.toString()
            )
            AppData.trails.create(trail)
            savedId = trail.id
            Toast.makeText(requireContext(), "Trail created", Toast.LENGTH_SHORT).show()
        } else {
            savedId = editingId!!
            AppData.trails.update(
                Trail(
                    id = savedId,
                    name = name,
                    description = description,
                    location = location,
                    latitude = latitude,
                    longitude = longitude,
                    difficulty = difficulty,
                    distance = distance,
                    rating = rating,
                    imageUri = selectedImageUri?.toString()
                )
            )
            Toast.makeText(requireContext(), "Trail updated", Toast.LENGTH_SHORT).show()
        }

        TrailCloud.save(requireContext())
        setFragmentResult(TRAIL_RESULT, bundleOf("id" to savedId))
        findNavController().popBackStack()
    }

    // empty stays unset. a value that is not a number is rejected
    private fun readCoordinate(input: EditText): Double? {
        val text = input.text.toString().trim()
        if (text.isEmpty()) {
            input.error = null
            return null
        }
        val value = text.toDoubleOrNull()
        input.error = if (value == null) "Enter a valid number" else null
        return value
    }

    // non empty text that includes at least one letter
    private fun isValidText(value: String): Boolean {
        return value.isNotEmpty() && value.any { it.isLetter() }
    }
}
