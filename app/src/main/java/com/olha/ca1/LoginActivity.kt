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

class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.loginRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        findViewById<View>(R.id.logInButton).setOnClickListener { continueIfValid() }
        findViewById<View>(R.id.signUpButton).setOnClickListener { continueIfValid() }
    }

    // The form is only checked here. Email and password are not written anywhere.
    private fun continueIfValid() {
        val email = findViewById<EditText>(R.id.emailInput).text.toString().trim()
        val password = findViewById<EditText>(R.id.passwordInput).text.toString()
        val message = formProblem(email, password)
        val formMessage = findViewById<TextView>(R.id.formMessage)
        if (message != null) {
            formMessage.text = message
            formMessage.visibility = View.VISIBLE
            return
        }
        formMessage.visibility = View.GONE
        startActivity(Intent(this, MainActivity::class.java))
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
