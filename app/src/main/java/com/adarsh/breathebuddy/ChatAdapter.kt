package com.adarsh.breathebuddy

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

/**
 * ChatAdapter
 * -------------
 * Displays messages in RecyclerView.
 * Distinguishes between current user and buddy messages.
 * Shows sent messages on right (blue) and received on left (gray).
 */

class ChatAdapter(
    private val messageList: List<Message>,
    private val currentUserId: String
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_SENT = 1
        private const val VIEW_TYPE_RECEIVED = 2

        /**
         * Format timestamp to readable time (e.g., "02:30 PM")
         */
        private fun formatTime(timestamp: Long): String {
            if (timestamp == 0L) return ""

            val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }
    }

    override fun getItemViewType(position: Int): Int {
        val message = messageList[position]
        return if (message.sender == currentUserId) VIEW_TYPE_SENT else VIEW_TYPE_RECEIVED
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == VIEW_TYPE_SENT) {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_message_sent, parent, false)
            SentMessageViewHolder(view)
        } else {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_message_received, parent, false)
            ReceivedMessageViewHolder(view)
        }
    }

    override fun getItemCount(): Int = messageList.size

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val message = messageList[position]

        when (holder) {
            is SentMessageViewHolder -> holder.bind(message)
            is ReceivedMessageViewHolder -> holder.bind(message)
        }
    }

    /**
     * ViewHolder for sent messages (right side - blue)
     */
    class SentMessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val messageText: TextView = itemView.findViewById(R.id.tvMessageText)
        private val messageTime: TextView = itemView.findViewById(R.id.tvMessageTime)

        fun bind(message: Message) {
            messageText.text = message.text
            messageTime.text = formatTime(message.time)
        }
    }

    /**
     * ViewHolder for received messages (left side - gray)
     */
    class ReceivedMessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val messageText: TextView = itemView.findViewById(R.id.tvMessageText)
        private val messageTime: TextView = itemView.findViewById(R.id.tvMessageTime)

        fun bind(message: Message) {
            messageText.text = message.text
            messageTime.text = formatTime(message.time)
        }
    }
}