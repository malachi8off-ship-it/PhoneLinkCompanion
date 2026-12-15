package com.phonelink.companion.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class CompanionMessage(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val sender: AppMode,
    val timestamp: Long = System.currentTimeMillis(),
    val transportType: TransportType,
    val payloadType: PayloadType = PayloadType.PING,
    // Optional structured fields for rich features
    val notificationId: String? = null,
    val packageName: String? = null,
    val appName: String? = null,
    val senderName: String? = null,
    val messageBody: String? = null,
    val phoneNumber: String? = null,
    val callState: String? = null,
    val canReply: Boolean = false,
    val success: Boolean = true,
    // Structured payload data (e.g. JSON array string for contacts or audio base64)
    val extraData: String? = null
) {
    val formattedTime: String
        get() {
            val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }
}
