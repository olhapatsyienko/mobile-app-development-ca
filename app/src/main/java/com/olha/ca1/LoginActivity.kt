package com.olha.ca1

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth

class LoginActivity : AppCompatActivity() {

    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.loginRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        findViewById<View>(R.id.logInButton).setOnClickListener {
            submit { auth, email, password -> auth.signInWithEmailAndPassword(email, password) }
        }
        findViewById<View>(R.id.signUpButton).setOnClickListener {
            submit { auth, email, password -> auth.createUserWithEmailAndPassword(email, password) }
        }
    }

    // password is sent to Firebase Authentication. it is not stored on the phone or under /trails.
    private fun submit(call: (FirebaseAuth, String, String) -> Task<AuthResult>) {
        if (busy) return
        val email = findViewById<EditText>(R.id.emailInput).text.toString().trim()
        val password = findViewById<EditText>(R.id.passwordInput).text.toString()
        val problem = formProblem(email, password)
        if (problem != null) {
            show(problem)
            return
        }
        val app = AppFirebase.start(this)
        if (app == null) {
            show("Couldn't reach the account service.")
            return
        }
        busy = true
        setFormEnabled(false)
        call(FirebaseAuth.getInstance(app), email, password)
            .addOnSuccessListener {
                if (isDestroyed) return@addOnSuccessListener
                // this account's list, before home opens, so the previous login is not still showing
                TrailCloud.load(this) {
                    if (isDestroyed) return@load
                    busy = false
                    setFormEnabled(true)
                    findViewById<TextView>(R.id.formMessage).visibility = View.GONE
                    startActivity(Intent(this, MainActivity::class.java))
                }
            }
            .addOnFailureListener { error ->
                if (isDestroyed) return@addOnFailureListener
                busy = false
                setFormEnabled(true)
                show(error.localizedMessage ?: "Couldn't sign in.")
            }
    }

    private fun setFormEnabled(enabled: Boolean) {
        findViewById<View>(R.id.logInButton).isEnabled = enabled
        findViewById<View>(R.id.signUpButton).isEnabled = enabled
        findViewById<View>(R.id.emailInput).isEnabled = enabled
        findViewById<View>(R.id.passwordInput).isEnabled = enabled
    }

    private fun show(message: String) {
        findViewById<TextView>(R.id.formMessage).apply {
            text = message
            visibility = View.VISIBLE
        }
    }

    companion object {
        fun formProblem(email: String, password: String): String? {
            val emailOk = Patterns.EMAIL_ADDRESS.matcher(email).matches()
            val passwordOk = password.length >= 6
            return when {
                emailOk && passwordOk -> null
                !emailOk && !passwordOk ->
                    "Enter a valid email address. Password must be at least 6 characters."
                !emailOk -> "Enter a valid email address."
                else -> "Password must be at least 6 characters."
            }
        }
    }
}
