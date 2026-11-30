package com.olha.ca1

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class AddEditActivity : AppCompatActivity() {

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

    // gallery picker. a cancelled pick leaves the current preview alone
    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // some providers do not grant persistable access
                }

                val stored = TrailImages.keep(this, uri)
                if (stored == null) {
                    Toast.makeText(this, "Couldn't read that photo", Toast.LENGTH_SHORT).show()
                } else {
                    selectedImageUri = stored
                    showPreview(stored)
                }
            }
        }

    // map picker. a cancelled visit leaves the coordinate fields alone
    private val mapPicker =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val data = result.data ?: return@registerForActivityResult
                latitudeInput.setText(data.getDoubleExtra("latitude", 0.0).toString())
                longitudeInput.setText(data.getDoubleExtra("longitude", 0.0).toString())
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_add_edit)
        attachDrawer()

        nameInput = findViewById(R.id.nameInput)
        descriptionInput = findViewById(R.id.descriptionInput)
        locationInput = findViewById(R.id.locationInput)
        latitudeInput = findViewById(R.id.latitudeInput)
        longitudeInput = findViewById(R.id.longitudeInput)
        difficultyInput = findViewById(R.id.difficultyInput)
        distanceInput = findViewById(R.id.distanceInput)
        ratingInput = findViewById(R.id.ratingInput)
        imagePreview = findViewById(R.id.imageViewAdd)
        showPreview(null)

        findViewById<Button>(R.id.imagePickButton).setOnClickListener {
            imagePicker.launch(arrayOf("image/*"))
        }

        findViewById<Button>(R.id.pickLocationButton).setOnClickListener {
            val intent = Intent(this, MapPickerActivity::class.java)
            val latitude = latitudeInput.text.toString().trim().toDoubleOrNull()
            val longitude = longitudeInput.text.toString().trim().toDoubleOrNull()
            if (latitude != null && longitude != null) {
                intent.putExtra("latitude", latitude)
                intent.putExtra("longitude", longitude)
            }
            val name = nameInput.text.toString().trim()
            if (name.isNotEmpty()) {
                intent.putExtra("title", name)
            }
            editingId?.let { intent.putExtra("id", it) }
            mapPicker.launch(intent)
        }

        // ensure text fields accept letters 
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
            this,
            R.layout.spinner_item,
            difficulties
        ).also {
            it.setDropDownViewResource(R.layout.spinner_item)
        }

        val saveButton = findViewById<Button>(R.id.saveButton)
        val cancelButton = findViewById<Button>(R.id.cancelButton)

        editingId = intent.getLongExtra("id", -1L).takeIf { it != -1L }

        if (editingId != null) {
            findViewById<TextView>(R.id.formTitle).text = "Edit Trail"
            loadExistingTrail(editingId!!)
        }

        saveButton.setOnClickListener { saveTrail() }
        cancelButton.setOnClickListener { finish() }
    }

    private fun loadExistingTrail(id: Long) {
        val trail = AppData.trails.findOne(id)

        if (trail == null) {
            Toast.makeText(this, "Trail not found", Toast.LENGTH_SHORT).show()
            finish()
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
        val bitmap = uri?.let { TrailImages.load(this, it) }
        if (bitmap != null) {
            imagePreview.scaleType = ImageView.ScaleType.CENTER_CROP
            imagePreview.setImageBitmap(bitmap)
        } else {
            imagePreview.scaleType = ImageView.ScaleType.CENTER
            imagePreview.setImageResource(android.R.drawable.ic_menu_gallery)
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

        if (editingId == null) {
            AppData.trails.create(
                Trail(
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
            Toast.makeText(this, "Trail created", Toast.LENGTH_SHORT).show()
        } else {
            AppData.trails.update(
                Trail(
                    id = editingId!!,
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
            Toast.makeText(this, "Trail updated", Toast.LENGTH_SHORT).show()
        }

        TrailCloud.save(this)
        finish()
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
