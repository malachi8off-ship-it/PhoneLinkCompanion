package com.phonelink.companion.data.model

enum class PayloadType {
    PING,                  // Generic test ping message
    NOTIFICATION_POSTED,   // Host -> Companion: mirrored notification (WhatsApp, SMS, etc.)
    NOTIFICATION_REPLY,    // Companion -> Host: remote reply for a notification
    SMS_SEND_REQUEST,      // Companion -> Host: request to send an SMS to a phone number
    SMS_SEND_RESULT,       // Host -> Companion: report whether SMS succeeded or failed
    CALL_DIAL_REQUEST,     // Companion -> Host: request to dial a phone number
    CALL_STATE_EVENT,      // Host -> Companion: incoming call ring, off-hook, idle
    CALL_ANSWER_REQUEST,   // Companion -> Host: request to answer incoming call
    CALL_REJECT_REQUEST,   // Companion -> Host: request to reject incoming call
    CONTACTS_SYNC,         // Host -> Companion: synced contacts list
    CALL_FORWARD_REQUEST,  // Companion -> Host: request to enable/disable call forwarding via MMI code
    AUDIO_BRIDGE_CHUNK,    // Bidirectional raw audio chunk (Base64 encoded PCM)
    IP_HANDSHAKE           // Bidirectional exchange of local Wi-Fi / Hotspot IP for high-speed UDP audio
}

data class ContactItem(
    val name: String,
    val number: String
)

data class MirroredNotification(
    val notificationId: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTime: Long = System.currentTimeMillis(),
    val canReply: Boolean = false
)

data class CallStateInfo(
    val state: String, // "RINGING", "OFFHOOK", "IDLE"
    val incomingNumber: String = ""
)
