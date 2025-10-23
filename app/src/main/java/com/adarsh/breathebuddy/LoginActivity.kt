package com.adarsh.breathebuddy

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth

/**
 * LoginActivity
 * -----------------
 * Handles user login for BreatheBuddy.
 * Features:
 * ✅ Firebase Email/Password Login
 * ✅ "Forgot Password" link (sends reset email)
 * ✅ Navigation to SignupActivity
 * ✅ Shows progress bar during authentication
 */

class LoginActivity : AppCompatActivity() {

    // Firebase Authentication instance
    private lateinit var auth: FirebaseAuth

    // UI elements
    private lateinit var etEmail: TextInputEditText
    private lateinit var etPassword: TextInputEditText
    private lateinit var progressBar: ProgressBar
    private lateinit var signupText: TextView
    private lateinit var forgotPasswordText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        // Initialize Firebase Auth
        auth = FirebaseAuth.getInstance()

        // Link XML views to Kotlin variables
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        progressBar = findViewById(R.id.progressBar)
        signupText = findViewById(R.id.signup)
        forgotPasswordText = findViewById(R.id.forgotPasswordText)

        // Handle "Don't have an account? Sign up"
        signupText.setOnClickListener {
            startActivity(Intent(this, SignupActivity::class.java))
            finish()
        }

        // Handle "Forgot Password?" link
        forgotPasswordText.setOnClickListener {
            val email = etEmail.text.toString().trim()
            if (email.isEmpty()) {
                Toast.makeText(this, "Enter your registered email", Toast.LENGTH_SHORT).show()
            } else {
                sendPasswordReset(email)
            }
        }
    }

    /**
     * Called when Login button is clicked
     * Connected via `android:onClick="loginUser"` in XML
     */
    fun loginUser(view: View) {
        val email = etEmail.text.toString().trim()
        val password = etPassword.text.toString().trim()

        // Validation
        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Please enter email and password", Toast.LENGTH_SHORT).show()
            return
        }

        // Show progress bar
        progressBar.visibility = View.VISIBLE

        //  Sign in with Firebase Authentication
        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->
                progressBar.visibility = View.GONE

                if (task.isSuccessful) {
                    // 🎉 Login successful
                    Toast.makeText(this, "Welcome back!", Toast.LENGTH_SHORT).show()

                    // Redirect to MainActivity
                    val intent = Intent(this, MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()

                } else {
                    // ❌ Login failed
                    Toast.makeText(
                        this,
                        "Login Failed: ${task.exception?.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    /**
     * Sends a password reset email to the user
     */
    private fun sendPasswordReset(email: String) {
        progressBar.visibility = View.VISIBLE
        auth.sendPasswordResetEmail(email)
            .addOnSuccessListener {
                progressBar.visibility = View.GONE
                Toast.makeText(
                    this,
                    "Password reset email sent. Check your inbox.",
                    Toast.LENGTH_LONG
                ).show()
            }
            .addOnFailureListener { e ->
                progressBar.visibility = View.GONE
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }
}
