package com.adarsh.breathebuddy

/**
 * Simple message model class for chat messages.
 */
data class Message(
    val sender: String = "",
    val text: String = "",
    val time: Long = 0L
)