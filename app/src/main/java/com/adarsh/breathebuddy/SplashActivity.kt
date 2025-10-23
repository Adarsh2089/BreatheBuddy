package com.adarsh.breathebuddy

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth

class SplashActivity : AppCompatActivity() {

    // Firebase Authentication instance
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_splash)

        // Initialize Firebase Authentication
        auth = FirebaseAuth.getInstance()

        // Using a small delay to display the splash screen for 2 seconds
        Handler(Looper.getMainLooper()).postDelayed({
            // After the delay, check if the user is already logged in
            checkUserStatus()
        }, 2000) // 2000 milliseconds = 2 seconds
    }

    /**
     * Checks if the current Firebase user exists.
     * If yes → Go to MainActivity
     * If no → Go to LoginActivity
     */
    private fun checkUserStatus() {
        val currentUser = auth.currentUser

        if (currentUser != null) {
            //  User is already logged in
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish() // Close SplashActivity so user can’t go back here
        } else {
            //  User not logged in yet -> navigate to LoginActivity
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
            finish()
        }
    }
}