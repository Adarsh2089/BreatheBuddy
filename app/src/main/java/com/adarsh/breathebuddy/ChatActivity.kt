package com.adarsh.breathebuddy

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

class ChatActivity : AppCompatActivity() {

    // Firebase
    private lateinit var auth: FirebaseAuth
    private lateinit var realtimeDB: DatabaseReference
    private lateinit var firestore: FirebaseFirestore

    // UI
    private lateinit var chatRecyclerView: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var btnEndChat: ImageButton
    private lateinit var buddyNameText: TextView
    private lateinit var progressBar: ProgressBar

    // Data
    private lateinit var chatAdapter: ChatAdapter
    private val messageList = mutableListOf<Message>()
    private var roomId: String = ""
    private var buddyName: String = "Buddy"
    private var currentUserId: String = ""
    private var buddyId: String = ""

    // Firestore listener (for remote end)
    private var buddyStatusListener: ListenerRegistration? = null
    private var chatEndedByBuddy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        // Firebase setup
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        currentUserId = auth.currentUser?.uid ?: ""

        // UI setup
        chatRecyclerView = findViewById(R.id.chatRecyclerView)
        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)
        btnEndChat = findViewById(R.id.btnEndChat)
        buddyNameText = findViewById(R.id.tvBuddyName)
        progressBar = findViewById(R.id.progressBar)

        // Get intent data
        roomId = intent.getStringExtra("roomId") ?: ""
        buddyName = intent.getStringExtra("buddyName") ?: "Buddy"
        buddyNameText.text = buddyName

        // RecyclerView setup
        chatAdapter = ChatAdapter(messageList, currentUserId)
        chatRecyclerView.layoutManager = LinearLayoutManager(this)
        chatRecyclerView.adapter = chatAdapter

        // Fetch buddy ID and start chat
        fetchBuddyId()

        // Setup send + end buttons
        btnSend.setOnClickListener { sendMessage() }
        btnEndChat.setOnClickListener { confirmEndChat() }

        // Realtime DB reference
        realtimeDB = FirebaseDatabase.getInstance().getReference("chats")
            .child(roomId)
            .child("messages")

        // Create chat summary in Firestore
        createChatSummary()

        // Start listening for messages
        listenForMessages()
    }

    /**
     * Get buddy userId for remote end detection.
     */
    private fun fetchBuddyId() {
        firestore.collection("users")
            .whereEqualTo("roomId", roomId)
            .get()
            .addOnSuccessListener { result ->
                val buddyDoc = result.documents.firstOrNull { it.id != currentUserId }
                if (buddyDoc != null) {
                    buddyId = buddyDoc.id
                    startBuddyStatusListener() // start remote end detection
                }
            }
    }

    /**
     * Detect if buddy ends chat (status changes to available).
     */
    private fun startBuddyStatusListener() {
        if (buddyId.isEmpty()) return

        buddyStatusListener = firestore.collection("users").document(buddyId)
            .addSnapshotListener { snapshot, _ ->
                val status = snapshot?.getString("status")

                // Trigger only once
                if (!chatEndedByBuddy && status == "available") {
                    chatEndedByBuddy = true
                    buddyStatusListener?.remove()
                    showBuddyEndedDialog()
                }
            }
    }

    /**
     * Shows popup when buddy ends chat remotely.
     */
    private fun showBuddyEndedDialog() {
        AlertDialog.Builder(this)
            .setTitle("Chat Ended 💭")
            .setMessage("Your BreatheBuddy has ended the chat.")
            .setCancelable(false)
            .setPositiveButton("OK") { _, _ ->
                endChatLocally()
            }
            .show()
    }

    /**
     * Creates or ensures chat summary exists.
     */
    private fun createChatSummary() {
        if (roomId.isEmpty()) return

        val summaryRef = firestore.collection("chat_summaries").document(roomId)
        val data = mapOf(
            "roomId" to roomId,
            "participants" to listOf(currentUserId),
            "messageCount" to 0,
            "lastUpdated" to System.currentTimeMillis()
        )

        summaryRef.set(data, SetOptions.merge())
    }

    /**
     * Listen to messages from Realtime Database.
     */
    private fun listenForMessages() {
        progressBar.visibility = View.VISIBLE
        realtimeDB.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                messageList.clear()
                for (msgSnapshot in snapshot.children) {
                    val sender = msgSnapshot.child("sender").getValue(String::class.java)
                    val text = msgSnapshot.child("text").getValue(String::class.java)
                    val time = msgSnapshot.child("time").getValue(Long::class.java) ?: 0
                    val message = Message(sender ?: "", text ?: "", time)
                    messageList.add(message)
                }
                messageList.sortBy { it.time }
                chatAdapter.notifyDataSetChanged()
                chatRecyclerView.scrollToPosition(messageList.size - 1)
                progressBar.visibility = View.GONE
            }

            override fun onCancelled(error: DatabaseError) {
                progressBar.visibility = View.GONE
                Toast.makeText(this@ChatActivity, "Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    /**
     * Send message to Realtime DB.
     */
    private fun sendMessage() {
        val text = etMessage.text.toString().trim()
        if (text.isEmpty()) return

        val msgData = mapOf(
            "sender" to currentUserId,
            "text" to text,
            "time" to System.currentTimeMillis()
        )

        realtimeDB.push().setValue(msgData)
            .addOnSuccessListener {
                etMessage.text.clear()
                updateMessageCount()
            }
    }

    /**
     * Safely update or create chat summary.
     */
    private fun updateMessageCount() {
        if (roomId.isEmpty()) return

        val summaryRef = firestore.collection("chat_summaries").document(roomId)
        val updateData = mapOf(
            "messageCount" to messageList.size,
            "lastUpdated" to System.currentTimeMillis()
        )

        summaryRef.set(updateData, SetOptions.merge())
    }

    /**
     * Ask user before ending chat.
     */
    private fun confirmEndChat() {
        AlertDialog.Builder(this)
            .setTitle("End Chat?")
            .setMessage("Are you sure you want to end the chat with $buddyName?")
            .setPositiveButton("Yes") { _, _ ->
                endChat()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * User manually ends chat.
     */
    private fun endChat() {
        progressBar.visibility = View.VISIBLE

        val updates = mapOf(
            "status" to "available",
            "roomId" to "",
            "buddyName" to ""
        )

        // Update current user
        firestore.collection("users").document(currentUserId)
            .update(updates)

        // Update buddy (if found)
        if (buddyId.isNotEmpty()) {
            firestore.collection("users").document(buddyId)
                .update(updates)
        }

        // Delete chat summary safely
        if (roomId.isNotEmpty()) {
            firestore.collection("chat_summaries")
                .document(roomId)
                .delete()
        }

        progressBar.visibility = View.GONE
        Toast.makeText(this, "Chat ended. You're now available.", Toast.LENGTH_SHORT).show()
        endChatLocally()
    }

    /**
     * Local cleanup & return to home screen.
     */
    private fun endChatLocally() {
        buddyStatusListener?.remove()
        buddyStatusListener = null

        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        buddyStatusListener?.remove()
        buddyStatusListener = null
    }
}
