package com.phonelink.companion.telephony

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import android.util.Log
import com.phonelink.companion.data.model.AppMode
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.PayloadType
import com.phonelink.companion.data.model.TransportType
import com.phonelink.companion.util.PermissionHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Handles Host-side SMS dispatching and Phone Call events/dialing/answering/rejecting.
 * - Outgoing call from background fix: places call via TelecomManager or ACTION_CALL with PhoneAccountHandle.
 * - Bypasses dual-SIM selection stalling by querying callCapablePhoneAccounts.
 * - Safe hardware fallbacks for tablets / non-cellular devices.
 */
class TelephonyHandler(private val context: Context) {

    companion object {
        private const val TAG = "TelephonyHandler"
    }

    val hasTelephony: Boolean
        get() = PermissionHelper.hasTelephonyHardware(context)

    private val _callStateEvents = MutableSharedFlow<CompanionMessage>(extraBufferCapacity = 32)
    val callStateEvents = _callStateEvents.asSharedFlow()

    private var callReceiver: BroadcastReceiver? = null

    /**
     * Sends an SMS text message to the specified phone number.
     * Safely returns false if device lacks cellular SMS capability.
     */
    fun sendSms(destinationAddress: String, text: String): Boolean {
        if (!hasTelephony) {
            Log.w(TAG, "Device lacks FEATURE_TELEPHONY; cannot send SMS")
            return false
        }

        return try {
            val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }

            if (smsManager == null) {
                Log.e(TAG, "SmsManager is not available on this device")
                return false
            }

            val parts = smsManager.divideMessage(text)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(destinationAddress, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(destinationAddress, null, text, null, null)
            }
            Log.d(TAG, "SMS successfully sent to $destinationAddress")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send SMS to $destinationAddress: ${e.message}", e)
            false
        }
    }

    /**
     * Dials a phone number directly.
     * Attaches default PhoneAccountHandle so dual-SIM phones dial immediately without stalling on a dialog.
     */
    @SuppressLint("MissingPermission")
    fun dialCall(phoneNumber: String): Boolean {
        if (!hasTelephony) {
            Log.w(TAG, "Device lacks FEATURE_TELEPHONY; cannot place phone call")
            return false
        }

        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val cleanNumber = phoneNumber.trim()

        // Handle MMI codes (like *21*<number>#) or regular phone calls
        val uri = if (cleanNumber.startsWith("*") || cleanNumber.startsWith("#")) {
            Uri.fromParts("tel", cleanNumber, null)
        } else {
            Uri.parse("tel:${Uri.encode(cleanNumber)}")
        }

        // Try TelecomManager.placeCall() first if API >= 23
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && telecomManager != null) {
            try {
                val callExtras = Bundle()
                val accounts: List<PhoneAccountHandle>? = telecomManager.callCapablePhoneAccounts
                val defaultAccount: PhoneAccountHandle? = telecomManager.getDefaultOutgoingPhoneAccount(uri.scheme)
                    ?: accounts?.firstOrNull()

                if (defaultAccount != null) {
                    callExtras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, defaultAccount)
                    Log.d(TAG, "Attached PhoneAccountHandle: $defaultAccount")
                }

                telecomManager.placeCall(uri, callExtras)
                Log.d(TAG, "Placed call via TelecomManager to $cleanNumber")
                return true
            } catch (e: Exception) {
                Log.w(TAG, "TelecomManager.placeCall failed, falling back to ACTION_CALL: ${e.message}")
            }
        }

        // Fallback to Intent.ACTION_CALL with FLAG_ACTIVITY_NEW_TASK
        return try {
            val intent = Intent(Intent.ACTION_CALL).apply {
                data = uri
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

            // Attach PhoneAccountHandle if available on dual SIM devices
            if (telecomManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    val defaultAccount = telecomManager.getDefaultOutgoingPhoneAccount(uri.scheme)
                        ?: telecomManager.callCapablePhoneAccounts?.firstOrNull()
                    if (defaultAccount != null) {
                        intent.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, defaultAccount)
                    }
                } catch (_: Exception) {}
            }

            context.startActivity(intent)
            Log.d(TAG, "Initiated call via Intent.ACTION_CALL to $cleanNumber")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to dial $cleanNumber: ${e.message}", e)
            false
        }
    }

    /**
     * Answers an incoming call using TelecomManager.
     */
    @SuppressLint("MissingPermission")
    fun answerCall(): Boolean {
        if (!hasTelephony) return false

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                telecomManager?.acceptRingingCall()
                Log.d(TAG, "Accepted ringing call via TelecomManager")
                true
            } else {
                Log.w(TAG, "Direct acceptRingingCall requires API 26+")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to answer call: ${e.message}", e)
            false
        }
    }

    /**
     * Rejects/ends an incoming or active call using TelecomManager.
     */
    @SuppressLint("MissingPermission")
    fun rejectCall(): Boolean {
        if (!hasTelephony) return false

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                val ended = telecomManager?.endCall() ?: false
                Log.d(TAG, "Ended call via TelecomManager: $ended")
                ended
            } else {
                Log.w(TAG, "TelecomManager.endCall requires API 28+")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to end/reject call: ${e.message}", e)
            false
        }
    }

    /**
     * Registers a receiver for incoming phone state changes.
     */
    fun registerCallStateListener() {
        if (!hasTelephony || callReceiver != null) return

        callReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == TelephonyManager.ACTION_PHONE_STATE_CHANGED) {
                    val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
                    val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: ""

                    Log.d(TAG, "Phone State Changed: state=$stateStr, incomingNumber=$incomingNumber")

                    val message = CompanionMessage(
                        content = "Call State: $stateStr ${if (incomingNumber.isNotBlank()) "from $incomingNumber" else ""}",
                        sender = AppMode.HOST,
                        transportType = TransportType.BLUETOOTH,
                        payloadType = PayloadType.CALL_STATE_EVENT,
                        callState = stateStr,
                        phoneNumber = incomingNumber
                    )
                    _callStateEvents.tryEmit(message)
                }
            }
        }

        val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        try {
            context.registerReceiver(callReceiver, filter)
            Log.d(TAG, "Registered Telephony receiver for ACTION_PHONE_STATE_CHANGED")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register callReceiver: ${e.message}")
        }
    }

    fun unregisterCallStateListener() {
        callReceiver?.let {
            try {
                context.unregisterReceiver(it)
            } catch (_: Exception) {}
            callReceiver = null
        }
    }
}
