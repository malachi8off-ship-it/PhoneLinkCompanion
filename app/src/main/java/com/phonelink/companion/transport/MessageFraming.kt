package com.phonelink.companion.transport

import com.phonelink.companion.data.model.AppMode
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.PayloadType
import com.phonelink.companion.data.model.TransportType
import org.json.JSONObject
import java.util.UUID

object MessageFraming {

    /**
     * Serializes a CompanionMessage into a single-line JSON string followed by a newline delimiter.
     */
    fun serialize(message: CompanionMessage): String {
        val json = JSONObject().apply {
            put("id", message.id)
            put("content", message.content)
            put("sender", message.sender.name)
            put("timestamp", message.timestamp)
            put("transportType", message.transportType.name)
            put("payloadType", message.payloadType.name)

            message.notificationId?.let { put("notificationId", it) }
            message.packageName?.let { put("packageName", it) }
            message.appName?.let { put("appName", it) }
            message.senderName?.let { put("senderName", it) }
            message.messageBody?.let { put("messageBody", it) }
            message.phoneNumber?.let { put("phoneNumber", it) }
            message.callState?.let { put("callState", it) }
            message.extraData?.let { put("extraData", it) }
            put("canReply", message.canReply)
            put("success", message.success)
        }
        return json.toString() + "\n"
    }

    /**
     * Deserializes a single-line JSON string into a CompanionMessage.
     * Falls back to raw text if not valid JSON.
     */
    fun deserialize(line: String, fallbackTransport: TransportType): CompanionMessage? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null

        return try {
            val json = JSONObject(trimmed)
            val id = json.optString("id", UUID.randomUUID().toString())
            val content = json.optString("content", "")
            val senderName = json.optString("sender", AppMode.UNSELECTED.name)
            val sender = runCatching { AppMode.valueOf(senderName) }.getOrDefault(AppMode.UNSELECTED)
            val timestamp = json.optLong("timestamp", System.currentTimeMillis())
            val transportName = json.optString("transportType", fallbackTransport.name)
            val transport = runCatching { TransportType.valueOf(transportName) }.getOrDefault(fallbackTransport)
            val payloadTypeName = json.optString("payloadType", PayloadType.PING.name)
            val payloadType = runCatching { PayloadType.valueOf(payloadTypeName) }.getOrDefault(PayloadType.PING)

            CompanionMessage(
                id = id,
                content = content,
                sender = sender,
                timestamp = timestamp,
                transportType = transport,
                payloadType = payloadType,
                notificationId = json.optString("notificationId").takeIf { it.isNotEmpty() },
                packageName = json.optString("packageName").takeIf { it.isNotEmpty() },
                appName = json.optString("appName").takeIf { it.isNotEmpty() },
                senderName = json.optString("senderName").takeIf { it.isNotEmpty() },
                messageBody = json.optString("messageBody").takeIf { it.isNotEmpty() },
                phoneNumber = json.optString("phoneNumber").takeIf { it.isNotEmpty() },
                callState = json.optString("callState").takeIf { it.isNotEmpty() },
                extraData = json.optString("extraData").takeIf { it.isNotEmpty() },
                canReply = json.optBoolean("canReply", false),
                success = json.optBoolean("success", true)
            )
        } catch (_: Exception) {
            // Fallback for non-JSON or plain string test payloads
            CompanionMessage(
                id = UUID.randomUUID().toString(),
                content = trimmed,
                sender = AppMode.UNSELECTED,
                timestamp = System.currentTimeMillis(),
                transportType = fallbackTransport,
                payloadType = PayloadType.PING
            )
        }
    }
}
