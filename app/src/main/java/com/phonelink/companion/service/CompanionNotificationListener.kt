package com.phonelink.companion.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.phonelink.companion.data.model.AppMode
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.PayloadType
import com.phonelink.companion.data.model.TransportType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Captures incoming notifications (focusing on WhatsApp and SMS/Messaging),
 * extracts sender, message text, and Quick Reply RemoteInput actions,
 * and handles remote reply execution triggered from Companion Mode.
 */
class CompanionNotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "CompanionNotifListener"

        // Track live reply actions keyed by notification key / ID
        data class CachedReplyAction(
            val action: Notification.Action,
            val remoteInput: RemoteInput,
            val notificationKey: String
        )

        private val replyActionCache = ConcurrentHashMap<String, CachedReplyAction>()

        private val _notificationEvents = MutableSharedFlow<CompanionMessage>(extraBufferCapacity = 64)
        val notificationEvents = _notificationEvents.asSharedFlow()

        var isServiceConnected: Boolean = false
            private set

        /**
         * Trigger remote reply back on host notification
         */
        fun replyToNotification(context: Context, notificationKey: String, replyText: String): Boolean {
            val cached = replyActionCache[notificationKey] ?: run {
                Log.w(TAG, "No cached reply action found for notification key: $notificationKey")
                return false
            }

            return try {
                val intent = Intent()
                val bundle = Bundle()
                bundle.putCharSequence(cached.remoteInput.resultKey, replyText)
                RemoteInput.addResultsToIntent(arrayOf(cached.remoteInput), intent, bundle)

                cached.action.actionIntent.send(context, 0, intent)
                Log.d(TAG, "Successfully sent remote reply for key: $notificationKey with text: $replyText")
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send remote reply: ${e.message}", e)
                false
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isServiceConnected = true
        Log.d(TAG, "NotificationListenerService connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isServiceConnected = false
        Log.d(TAG, "NotificationListenerService disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        val pkg = sbn.packageName ?: return

        // Ignore our own app's notifications
        if (pkg == packageName) return

        // Identify relevant apps (WhatsApp, SMS apps, or general messaging)
        val isWhatsApp = pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b"
        val isSms = pkg.contains("messaging") || pkg.contains("sms") || pkg.contains("mms") ||
                    pkg == "com.google.android.apps.messaging" || pkg == "com.samsung.android.messaging"

        // Also permit other messaging apps with reply actions, but prioritize WhatsApp and SMS
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        // Filter out ongoing / non-clearable notifications like music players or persistent service badges
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (isOngoing && !isWhatsApp && !isSms) return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
            ?: ""

        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            ?: ""

        // Skip empty notifications
        if (title.isBlank() && text.isBlank()) return

        val notifKey = sbn.key ?: sbn.id.toString()
        val appName = try {
            val pm = packageManager
            val ai = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            if (isWhatsApp) "WhatsApp" else if (isSms) "SMS" else pkg
        }

        // Look for RemoteInput actions (inline reply)
        var hasReplyAction = false
        val actions = notification.actions
        if (actions != null) {
            for (action in actions) {
                val remoteInputs = action.remoteInputs
                if (remoteInputs != null && remoteInputs.isNotEmpty()) {
                    for (ri in remoteInputs) {
                        if (ri.resultKey != null) {
                            replyActionCache[notifKey] = CachedReplyAction(
                                action = action,
                                remoteInput = ri,
                                notificationKey = notifKey
                            )
                            hasReplyAction = true
                            break
                        }
                    }
                }
                if (hasReplyAction) break
            }
        }

        Log.d(TAG, "Captured notification from $appName ($pkg): title='$title', canReply=$hasReplyAction")

        val message = CompanionMessage(
            id = notifKey,
            content = "[$appName] $title: $text",
            sender = AppMode.HOST,
            timestamp = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis(),
            transportType = TransportType.BLUETOOTH,
            payloadType = PayloadType.NOTIFICATION_POSTED,
            notificationId = notifKey,
            packageName = pkg,
            appName = appName,
            senderName = title.ifBlank { appName },
            messageBody = text,
            canReply = hasReplyAction
        )

        _notificationEvents.tryEmit(message)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        sbn?.key?.let { replyActionCache.remove(it) }
    }
}
