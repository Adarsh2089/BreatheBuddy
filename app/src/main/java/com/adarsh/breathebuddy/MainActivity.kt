package com.adarsh.breathebuddy

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class MainActivity : AppCompatActivity() {

    // Firebase references
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore

    // UI components
    private lateinit var welcomeText: TextView
    private lateinit var findBuddyButton: Button
    private lateinit var logoutButton: ImageView
    private lateinit var progressBar: ProgressBar

    private lateinit var currentUserId: String
    private lateinit var currentUserName: String

    //   Listeners that need to be managed
    private var requestListener: ListenerRegistration? = null
    private var acceptanceListener: ListenerRegistration? = null

    //   Flag to prevent auto-reopening after chat ends
    private var chatJustEnded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize Firebase
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()

        // Link UI elements
        welcomeText = findViewById(R.id.tvWelcome)
        findBuddyButton = findViewById(R.id.btnFindBuddy)
        logoutButton = findViewById(R.id.btnLogout)
        progressBar = findViewById(R.id.progressBar)

        // Get current user details
        currentUserId = auth.currentUser?.uid ?: ""
        loadUserDetails()

        //  Check if coming from ended chat
        chatJustEnded = intent.getBooleanExtra("chatJustEnded", false)

        // Logout button → Sign out user
        logoutButton.setOnClickListener {
            auth.signOut()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        // Find Buddy → send pairing request
        findBuddyButton.setOnClickListener {
            findBuddy()
        }

        //  Check user status on resume
        checkUserStatus()
    }

    override fun onResume() {
        super.onResume()
        // Only check status if not coming from ended chat
        if (!chatJustEnded) {
            checkUserStatus()
        } else {
            // Reset flag after first resume
            chatJustEnded = false
            // Force status to available and reset UI
            ensureAvailableStatus()
        }
    }

    /**
     * Force user status to available when chat just ended
     */
    private fun ensureAvailableStatus() {
        progressBar.visibility = View.VISIBLE

        firestore.collection("users").document(currentUserId)
            .update(mapOf(
                "status" to "available",
                "roomId" to "",
                "buddyName" to ""
            ))
            .addOnSuccessListener {
                progressBar.visibility = View.GONE
                findBuddyButton.text = "Find BreatheBuddy"
                findBuddyButton.isEnabled = true
                listenForIncomingRequests()
                listenForAcceptance()
            }
            .addOnFailureListener {
                progressBar.visibility = View.GONE
                findBuddyButton.text = "Find BreatheBuddy"
                findBuddyButton.isEnabled = true
            }
    }

    /**
     *  Check if user is already in a chat or has pending requests
     */
    private fun checkUserStatus() {
        firestore.collection("users").document(currentUserId).get()
            .addOnSuccessListener { document ->
                val status = document.getString("status") ?: "available"
                val roomId = document.getString("roomId") ?: ""

                when (status) {
                    "busy" -> {
                        // User is in an active chat - only rejoin if roomId exists
                        if (roomId.isNotEmpty()) {
                            val buddyName = document.getString("buddyName") ?: "Buddy"
                            reopenChat(roomId, buddyName)
                        } else {
                            // Status is busy but no roomId - fix the status
                            fixUserStatus()
                        }
                    }
                    "waiting" -> {
                        // User is waiting for acceptance
                        findBuddyButton.text = "Waiting for buddy to accept..."
                        findBuddyButton.isEnabled = false
                        // Start listeners to detect acceptance
                        listenForIncomingRequests()
                        listenForAcceptance()
                    }
                    else -> {
                        // User is available
                        findBuddyButton.text = "Find BreatheBuddy"
                        findBuddyButton.isEnabled = true
                        // Start listeners for new requests
                        listenForIncomingRequests()
                        listenForAcceptance()
                    }
                }
            }
    }

    /**
     *  Fix inconsistent user status
     */
    private fun fixUserStatus() {
        firestore.collection("users").document(currentUserId)
            .update(mapOf(
                "status" to "available",
                "roomId" to "",
                "buddyName" to ""
            ))
            .addOnSuccessListener {
                findBuddyButton.text = "Find BreatheBuddy"
                findBuddyButton.isEnabled = true
            }
    }

    /**
     *  Reopen existing chat if user was already in one
     */
    private fun reopenChat(roomId: String, buddyName: String) {
        val intent = Intent(this, ChatActivity::class.java)
        intent.putExtra("roomId", roomId)
        intent.putExtra("buddyName", buddyName)
        startActivity(intent)
        finish()
    }

    /**
     * Load current user's name and show greeting.
     */
    private fun loadUserDetails() {
        firestore.collection("users").document(currentUserId).get()
            .addOnSuccessListener { document ->
                currentUserName = document.getString("name") ?: "User"
                welcomeText.text = "Welcome, $currentUserName 👋"
            }
            .addOnFailureListener {
                welcomeText.text = "Welcome!"
            }
    }

    /**
     * When user clicks "Find Buddy", find an available user and send a pair request.
     */
    private fun findBuddy() {
        val currentUser = FirebaseAuth.getInstance().currentUser ?: return
        progressBar.visibility = View.VISIBLE
        findBuddyButton.isEnabled = false
        findBuddyButton.text = "Finding your BreatheBuddy..."

        firestore.collection("users")
            .whereEqualTo("status", "available")
            .get()
            .addOnSuccessListener { query ->
                val buddyDoc = query.documents.firstOrNull { it.id != currentUser.uid }

                if (buddyDoc != null) {
                    val buddyId = buddyDoc.id
                    val request = hashMapOf(
                        "fromId" to currentUser.uid,
                        "toId" to buddyId,
                        "status" to "pending"
                    )

                    firestore.collection("requests").add(request)
                    Toast.makeText(this, "Pair request sent to ${buddyDoc.getString("name")}", Toast.LENGTH_SHORT).show()

                    // Update sender status
                    firestore.collection("users").document(currentUser.uid)
                        .update("status", "waiting")

                    findBuddyButton.text = "Waiting for buddy to accept..."
                } else {
                    Toast.makeText(this, "No available users found right now.", Toast.LENGTH_SHORT).show()
                    findBuddyButton.isEnabled = true
                    findBuddyButton.text = "Find BreatheBuddy"
                }

                progressBar.visibility = View.GONE
            }
            .addOnFailureListener {
                progressBar.visibility = View.GONE
                findBuddyButton.isEnabled = true
                findBuddyButton.text = "Find BreatheBuddy"
            }
    }

    /**
     * Listen for incoming requests from other users.
     *  Store listener to manage lifecycle
     */
    private fun listenForIncomingRequests() {
        // Remove existing listener
        requestListener?.remove()

        requestListener = firestore.collection("requests")
            .whereEqualTo("toId", currentUserId)
            .whereEqualTo("status", "pending")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null && !snapshot.isEmpty) {
                    for (doc in snapshot.documents) {
                        val fromId = doc.getString("fromId") ?: continue
                        showPairRequestDialog(doc.id, fromId)
                    }
                }
            }
    }

    /**
     * Display a dialog when another user sends a pairing request.
     */
    private fun showPairRequestDialog(requestId: String, fromId: String) {
        firestore.collection("users").document(fromId).get().addOnSuccessListener { doc ->
            val buddyName = doc.getString("name") ?: "Someone"

            AlertDialog.Builder(this)
                .setTitle("New BreatheBuddy Request 💬")
                .setMessage("$buddyName wants to connect with you.")
                .setPositiveButton("Accept") { _, _ ->
                    acceptPairRequest(requestId, fromId, buddyName)
                }
                .setNegativeButton("Reject") { dialog, _ ->
                    rejectPairRequest(requestId, fromId)
                    dialog.dismiss()
                }
                .setCancelable(false)
                .show()
        }
    }

    /**
     * Properly reject pair request
     */
    private fun rejectPairRequest(requestId: String, fromId: String) {
        // Update request status
        firestore.collection("requests").document(requestId)
            .update("status", "rejected")

        // Reset sender's status back to available
        firestore.collection("users").document(fromId)
            .update("status", "available")
    }

    /**
     * Accepts the buddy request and starts the chat for both users.
     */
    private fun acceptPairRequest(requestId: String, fromId: String, buddyName: String) {
        val roomId = "room_${System.currentTimeMillis()}"

        // Update request status
        firestore.collection("requests").document(requestId)
            .update("status", "accepted")

        // Update both users' Firestore docs
        firestore.collection("users").document(currentUserId)
            .update("status", "busy", "roomId", roomId, "buddyName", buddyName)

        firestore.collection("users").document(fromId)
            .update("status", "busy", "roomId", roomId, "buddyName", currentUserName)

        // Create chat summary with participants included
        firestore.collection("chat_summaries").document(roomId)
            .set(mapOf(
                "roomId" to roomId,
                "participants" to listOf(currentUserId, fromId),  // Include both participants
                "messageCount" to 0,
                "lastUpdated" to System.currentTimeMillis()
            ))

        //  Remove listeners before opening chat
        removeListeners()

        // Open chat screen for current user
        val intent = Intent(this, ChatActivity::class.java)
        intent.putExtra("roomId", roomId)
        intent.putExtra("buddyName", buddyName)
        startActivity(intent)
        finish()
    }

    /**
     * Listen for acceptance updates for requests sent by current user.
     * Store listener to manage lifecycle
     */
    private fun listenForAcceptance() {
        // Remove existing listener
        acceptanceListener?.remove()

        acceptanceListener = firestore.collection("requests")
            .whereEqualTo("fromId", currentUserId)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null && !snapshot.isEmpty) {
                    for (doc in snapshot.documents) {
                        val status = doc.getString("status")
                        val toId = doc.getString("toId")

                        when (status) {
                            "accepted" -> {
                                if (toId != null) {
                                    firestore.collection("users").document(toId).get()
                                        .addOnSuccessListener { userDoc ->
                                            val buddyName = userDoc.getString("name") ?: "Buddy"
                                            val roomId = userDoc.getString("roomId") ?: return@addOnSuccessListener

                                            //  Remove listeners before opening chat
                                            removeListeners()

                                            val intent = Intent(this, ChatActivity::class.java)
                                            intent.putExtra("roomId", roomId)
                                            intent.putExtra("buddyName", buddyName)
                                            startActivity(intent)
                                            finish()
                                        }
                                }
                            }
                            "rejected" -> {
                                //  Request was rejected, reset status
                                Toast.makeText(this, "Request was declined", Toast.LENGTH_SHORT).show()
                                firestore.collection("users").document(currentUserId)
                                    .update("status", "available")
                                findBuddyButton.isEnabled = true
                                findBuddyButton.text = "Find BreatheBuddy"
                            }
                        }
                    }
                }
            }
    }

    /**
     * Remove all listeners when leaving MainActivity
     */
    private fun removeListeners() {
        requestListener?.remove()
        acceptanceListener?.remove()
    }

    override fun onDestroy() {
        super.onDestroy()
        removeListeners()
    }
}