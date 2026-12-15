package com.phonelink.companion.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.phonelink.companion.audio.AudioTransportMode
import com.phonelink.companion.audio.VoiceAudioBridge
import com.phonelink.companion.data.model.AppMode
import com.phonelink.companion.data.model.BluetoothDeviceItem
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.ConnectionState
import com.phonelink.companion.data.model.ContactItem
import com.phonelink.companion.data.model.PayloadType
import com.phonelink.companion.data.model.TransportType
import com.phonelink.companion.service.CompanionNotificationListener
import com.phonelink.companion.service.PhoneLinkForegroundService
import com.phonelink.companion.telephony.TelephonyHandler
import com.phonelink.companion.transport.TransportConstants
import com.phonelink.companion.transport.TransportManager
import com.phonelink.companion.ui.activity.IncomingCallActivity
import com.phonelink.companion.util.ContactsHelper
import com.phonelink.companion.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val tag = "MainViewModel"

    val transportManager = TransportManager(
        context = application.applicationContext,
        scope = viewModelScope
    )

    private val telephonyHandler = TelephonyHandler(application.applicationContext)

    // Voice Audio Bridge (8kHz BT PCM / 16kHz Wi-Fi UDP with echo gating)
    val voiceAudioBridge = VoiceAudioBridge(
        context = application.applicationContext,
        scope = viewModelScope,
        onSendRfcommAudioChunk = { base64Audio ->
            val active = transportManager.activeTransport.value ?: TransportType.BLUETOOTH
            val chunkMessage = CompanionMessage(
                content = "audio_chunk",
                sender = _appMode.value,
                transportType = active,
                payloadType = PayloadType.AUDIO_BRIDGE_CHUNK,
                extraData = base64Audio
            )
            transportManager.sendMessage(chunkMessage)
        }
    )

    private val _appMode = MutableStateFlow(AppMode.UNSELECTED)
    val appMode: StateFlow<AppMode> = _appMode.asStateFlow()

    val connectionState: StateFlow<ConnectionState> = transportManager.connectionState
    val messages: StateFlow<List<CompanionMessage>> = transportManager.messages
    val activeTransport: StateFlow<TransportType?> = transportManager.activeTransport
    val discoveredDevices: StateFlow<List<BluetoothDeviceItem>> = transportManager.discoveredDevices
    val isScanning: StateFlow<Boolean> = transportManager.isScanning

    // Hardware flags
    val hasTelephonyHardware: Boolean = telephonyHandler.hasTelephony

    // Permissions & Overlay & Battery States
    private val _hasBluetoothPermissions = MutableStateFlow(
        PermissionHelper.hasBluetoothPermissions(application.applicationContext)
    )
    val hasBluetoothPermissions: StateFlow<Boolean> = _hasBluetoothPermissions.asStateFlow()

    private val _hasTelephonyPermissions = MutableStateFlow(
        PermissionHelper.hasHostTelephonyPermissions(application.applicationContext)
    )
    val hasTelephonyPermissions: StateFlow<Boolean> = _hasTelephonyPermissions.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(
        PermissionHelper.hasNotificationPermission(application.applicationContext)
    )
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _hasContactsPermission = MutableStateFlow(
        PermissionHelper.hasContactsPermission(application.applicationContext)
    )
    val hasContactsPermission: StateFlow<Boolean> = _hasContactsPermission.asStateFlow()

    private val _hasRecordAudioPermission = MutableStateFlow(
        PermissionHelper.hasRecordAudioPermission(application.applicationContext)
    )
    val hasRecordAudioPermission: StateFlow<Boolean> = _hasRecordAudioPermission.asStateFlow()

    private val _canDrawOverlays = MutableStateFlow(
        PermissionHelper.canDrawOverlays(application.applicationContext)
    )
    val canDrawOverlays: StateFlow<Boolean> = _canDrawOverlays.asStateFlow()

    private val _isNotificationAccessGranted = MutableStateFlow(
        PermissionHelper.isNotificationServiceEnabled(application.applicationContext)
    )
    val isNotificationAccessGranted: StateFlow<Boolean> = _isNotificationAccessGranted.asStateFlow()

    private val _isBatteryOptimizationIgnored = MutableStateFlow(
        PermissionHelper.isIgnoringBatteryOptimizations(application.applicationContext)
    )
    val isBatteryOptimizationIgnored: StateFlow<Boolean> = _isBatteryOptimizationIgnored.asStateFlow()

    // Test ping message input
    private val _messageInput = MutableStateFlow("")
    val messageInput: StateFlow<String> = _messageInput.asStateFlow()

    // Mirrored notifications list for Companion Mode
    private val _mirroredNotifications = MutableStateFlow<List<CompanionMessage>>(emptyList())
    val mirroredNotifications: StateFlow<List<CompanionMessage>> = _mirroredNotifications.asStateFlow()

    // SMS Composition state
    private val _smsRecipient = MutableStateFlow("")
    val smsRecipient: StateFlow<String> = _smsRecipient.asStateFlow()

    private val _smsBody = MutableStateFlow("")
    val smsBody: StateFlow<String> = _smsBody.asStateFlow()

    private val _smsStatusMessage = MutableStateFlow<String?>(null)
    val smsStatusMessage: StateFlow<String?> = _smsStatusMessage.asStateFlow()

    // Dialer state
    private val _dialerNumber = MutableStateFlow("")
    val dialerNumber: StateFlow<String> = _dialerNumber.asStateFlow()

    // Active incoming / current call event
    private val _currentCall = MutableStateFlow<CompanionMessage?>(null)
    val currentCall: StateFlow<CompanionMessage?> = _currentCall.asStateFlow()

    // Synced Contacts list
    private val _syncedContacts = MutableStateFlow<List<ContactItem>>(emptyList())
    val syncedContacts: StateFlow<List<ContactItem>> = _syncedContacts.asStateFlow()

    // Call Forwarding state
    private val _companionForwardNumber = MutableStateFlow("")
    val companionForwardNumber: StateFlow<String> = _companionForwardNumber.asStateFlow()

    private val _callForwardingStatus = MutableStateFlow<String?>(null)
    val callForwardingStatus: StateFlow<String?> = _callForwardingStatus.asStateFlow()

    // Audio Bridge Settings & Transport Mode (Bluetooth vs Wi-Fi UDP)
    private val _isAudioBridgeEnabled = MutableStateFlow(true)
    val isAudioBridgeEnabled: StateFlow<Boolean> = _isAudioBridgeEnabled.asStateFlow()

    private val _audioTransportMode = MutableStateFlow(AudioTransportMode.BLUETOOTH_RFCOMM)
    val audioTransportMode: StateFlow<AudioTransportMode> = _audioTransportMode.asStateFlow()

    private val _peerWifiIp = MutableStateFlow<String?>(null)
    val peerWifiIp: StateFlow<String?> = _peerWifiIp.asStateFlow()

    private val _localWifiIp = MutableStateFlow<String?>(null)
    val localWifiIp: StateFlow<String?> = _localWifiIp.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isSpeakerphoneOn = MutableStateFlow(true)
    val isSpeakerphoneOn: StateFlow<Boolean> = _isSpeakerphoneOn.asStateFlow()

    init {
        // Wire incoming call callbacks for lockscreen activity
        IncomingCallActivity.onAnswerCallAction = { requestAnswerCall() }
        IncomingCallActivity.onRejectCallAction = { requestRejectCall() }

        // Collect incoming transport events and route them
        viewModelScope.launch {
            transportManager.messageEvents.collect { msg ->
                handleIncomingCompanionMessage(msg)
            }
        }

        // On Connected state, sync contacts from Host and broadcast local IP for Wi-Fi UDP bridge
        viewModelScope.launch {
            transportManager.connectionState.collect { state ->
                if (state is ConnectionState.Connected) {
                    broadcastLocalIp()
                    if (_appMode.value == AppMode.HOST) {
                        syncContactsToCompanion()
                    }
                }
            }
        }

        // Collect notification listener events from Host
        viewModelScope.launch {
            CompanionNotificationListener.notificationEvents.collect { notifMsg ->
                if (_appMode.value == AppMode.HOST) {
                    Log.d(tag, "Host captured notification, forwarding: ${notifMsg.content}")
                    transportManager.sendMessage(notifMsg)
                }
            }
        }

        // Collect incoming call events from Host TelephonyHandler
        viewModelScope.launch {
            telephonyHandler.callStateEvents.collect { callMsg ->
                if (_appMode.value == AppMode.HOST) {
                    Log.d(tag, "Host call event: ${callMsg.callState}, forwarding over transport")
                    transportManager.sendMessage(callMsg)

                    // If call goes OFFHOOK and audio bridge is enabled, activate Host audio bridge + speakerphone
                    if (callMsg.callState == "OFFHOOK" && _isAudioBridgeEnabled.value) {
                        voiceAudioBridge.start(enableSpeakerphone = true)
                    } else if (callMsg.callState == "IDLE") {
                        voiceAudioBridge.stop()
                    }
                }
            }
        }
    }

    private fun broadcastLocalIp() {
        val ip = PermissionHelper.getLocalWifiOrHotspotIpAddress()
        _localWifiIp.value = ip
        if (ip != null) {
            val msg = CompanionMessage(
                content = ip,
                sender = _appMode.value,
                transportType = TransportType.BLUETOOTH,
                payloadType = PayloadType.IP_HANDSHAKE,
                extraData = ip
            )
            transportManager.sendMessage(msg)
            Log.d(tag, "Broadcasted local IP for Wi-Fi UDP audio: $ip")
        }
    }

    private fun handleIncomingCompanionMessage(msg: CompanionMessage) {
        when (msg.payloadType) {
            PayloadType.NOTIFICATION_POSTED -> {
                val existing = _mirroredNotifications.value.toMutableList()
                val index = existing.indexOfFirst { it.notificationId == msg.notificationId }
                if (index >= 0) {
                    existing[index] = msg
                } else {
                    existing.add(0, msg)
                }
                _mirroredNotifications.value = existing
            }

            PayloadType.NOTIFICATION_REPLY -> {
                if (_appMode.value == AppMode.HOST) {
                    val notifKey = msg.notificationId ?: ""
                    val replyText = msg.messageBody ?: ""
                    Log.d(tag, "Host received reply request for key $notifKey: $replyText")
                    CompanionNotificationListener.replyToNotification(
                        getApplication(),
                        notifKey,
                        replyText
                    )
                }
            }

            PayloadType.SMS_SEND_REQUEST -> {
                if (_appMode.value == AppMode.HOST) {
                    val phone = msg.phoneNumber ?: ""
                    val body = msg.messageBody ?: ""
                    val sent = telephonyHandler.sendSms(phone, body)
                    val resultMsg = CompanionMessage(
                        content = if (sent) "SMS sent to $phone" else "Failed to send SMS to $phone",
                        sender = AppMode.HOST,
                        transportType = TransportType.BLUETOOTH,
                        payloadType = PayloadType.SMS_SEND_RESULT,
                        phoneNumber = phone,
                        success = sent
                    )
                    transportManager.sendMessage(resultMsg)
                }
            }

            PayloadType.SMS_SEND_RESULT -> {
                _smsStatusMessage.value = if (msg.success) "Sent successfully to ${msg.phoneNumber}" else "Failed to send SMS"
            }

            PayloadType.CALL_DIAL_REQUEST -> {
                if (_appMode.value == AppMode.HOST) {
                    val phone = msg.phoneNumber ?: ""
                    Log.d(tag, "Host executing remote dial for $phone")
                    telephonyHandler.dialCall(phone)
                }
            }

            PayloadType.CALL_FORWARD_REQUEST -> {
                if (_appMode.value == AppMode.HOST) {
                    val mmiCode = msg.phoneNumber ?: ""
                    Log.d(tag, "Host received MMI call forwarding request: $mmiCode")
                    telephonyHandler.dialCall(mmiCode)
                }
            }

            PayloadType.CALL_STATE_EVENT -> {
                if (msg.callState == "IDLE") {
                    _currentCall.value = null
                    IncomingCallActivity.dismissIfActive()
                    voiceAudioBridge.stop()
                } else {
                    _currentCall.value = msg

                    // If incoming call is RINGING on Companion, launch IncomingCallActivity over lockscreen
                    if (msg.callState == "RINGING" && _appMode.value == AppMode.COMPANION) {
                        launchLockscreenIncomingCallActivity(msg.phoneNumber ?: "Unknown")
                    }

                    // If call becomes active (OFFHOOK) on companion and audio bridge is enabled, start companion audio bridge
                    if (msg.callState == "OFFHOOK" && _isAudioBridgeEnabled.value && _appMode.value == AppMode.COMPANION) {
                        IncomingCallActivity.dismissIfActive()
                        voiceAudioBridge.start(enableSpeakerphone = _isSpeakerphoneOn.value)
                    }
                }
            }

            PayloadType.CALL_ANSWER_REQUEST -> {
                if (_appMode.value == AppMode.HOST) {
                    telephonyHandler.answerCall()
                }
            }

            PayloadType.CALL_REJECT_REQUEST -> {
                if (_appMode.value == AppMode.HOST) {
                    telephonyHandler.rejectCall()
                }
            }

            PayloadType.CONTACTS_SYNC -> {
                val json = msg.extraData ?: "[]"
                val parsed = ContactsHelper.fromJson(json)
                _syncedContacts.value = parsed
                Log.d(tag, "Companion received and parsed ${parsed.size} synced contacts from Host")
            }

            PayloadType.IP_HANDSHAKE -> {
                val peerIp = msg.extraData
                if (!peerIp.isNullOrBlank()) {
                    _peerWifiIp.value = peerIp
                    voiceAudioBridge.peerWifiIpAddress = peerIp
                    Log.d(tag, "Received peer Wi-Fi IP handshake: $peerIp")
                }
            }

            PayloadType.AUDIO_BRIDGE_CHUNK -> {
                msg.extraData?.let { base64Audio ->
                    voiceAudioBridge.playIncomingAudioBase64(base64Audio)
                }
            }

            PayloadType.PING -> {
                // Handled in standard messages flow
            }
        }
    }

    private fun launchLockscreenIncomingCallActivity(callerNumber: String) {
        try {
            val ctx = getApplication<Application>()
            val intent = Intent(ctx, IncomingCallActivity::class.java).apply {
                putExtra(IncomingCallActivity.EXTRA_CALLER_NUMBER, callerNumber)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            ctx.startActivity(intent)
            Log.d(tag, "Launched lockscreen IncomingCallActivity for $callerNumber")
        } catch (e: Exception) {
            Log.e(tag, "Failed to launch lockscreen activity: ${e.message}", e)
        }
    }

    fun syncContactsToCompanion() {
        if (!PermissionHelper.hasContactsPermission(getApplication())) {
            Log.w(tag, "Cannot sync contacts: READ_CONTACTS permission not granted on Host")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val contacts = ContactsHelper.queryContacts(getApplication())
            val json = ContactsHelper.toJson(contacts)
            val msg = CompanionMessage(
                content = "Synced ${contacts.size} contacts",
                sender = AppMode.HOST,
                transportType = TransportType.BLUETOOTH,
                payloadType = PayloadType.CONTACTS_SYNC,
                extraData = json
            )
            transportManager.sendMessage(msg)
            Log.d(tag, "Sent ${contacts.size} contacts to Companion")
        }
    }

    fun selectMode(mode: AppMode) {
        if (_appMode.value != mode) {
            transportManager.disconnect()
            voiceAudioBridge.stop()
            _appMode.value = mode

            val ctx = getApplication<Application>()
            if (mode == AppMode.HOST) {
                PhoneLinkForegroundService.start(ctx, "Host active: Listening for Companion connection...")
                telephonyHandler.registerCallStateListener()
                startHostMode()
                syncContactsToCompanion()
            } else if (mode == AppMode.COMPANION) {
                PhoneLinkForegroundService.start(ctx, "Companion active: Syncing notifications & calls...")
                telephonyHandler.unregisterCallStateListener()
                transportManager.refreshPairedDevices()
            } else {
                PhoneLinkForegroundService.stop(ctx)
                telephonyHandler.unregisterCallStateListener()
            }
        }
    }

    fun updatePermissionsState() {
        val ctx = getApplication<Application>()
        _hasBluetoothPermissions.value = PermissionHelper.hasBluetoothPermissions(ctx)
        _hasTelephonyPermissions.value = PermissionHelper.hasHostTelephonyPermissions(ctx)
        _hasNotificationPermission.value = PermissionHelper.hasNotificationPermission(ctx)
        _hasContactsPermission.value = PermissionHelper.hasContactsPermission(ctx)
        _hasRecordAudioPermission.value = PermissionHelper.hasRecordAudioPermission(ctx)
        _canDrawOverlays.value = PermissionHelper.canDrawOverlays(ctx)
        _isNotificationAccessGranted.value = PermissionHelper.isNotificationServiceEnabled(ctx)
        _isBatteryOptimizationIgnored.value = PermissionHelper.isIgnoringBatteryOptimizations(ctx)
        _localWifiIp.value = PermissionHelper.getLocalWifiOrHotspotIpAddress()
        transportManager.refreshPairedDevices()
    }

    fun setBluetoothPermissionsGranted(granted: Boolean) {
        _hasBluetoothPermissions.value = granted
        if (granted) {
            transportManager.refreshPairedDevices()
            if (_appMode.value == AppMode.HOST) {
                transportManager.startHost(enableBluetooth = true)
            }
        }
    }

    fun startHostMode() {
        val hasBt = PermissionHelper.hasBluetoothPermissions(getApplication())
        transportManager.startHost(enableBluetooth = hasBt)
    }

    fun setMessageInput(text: String) {
        _messageInput.value = text
    }

    fun setSmsRecipient(number: String) {
        _smsRecipient.value = number
    }

    fun setSmsBody(text: String) {
        _smsBody.value = text
    }

    fun setDialerNumber(number: String) {
        _dialerNumber.value = number
    }

    fun appendDialerDigit(digit: String) {
        _dialerNumber.value += digit
    }

    fun deleteDialerDigit() {
        if (_dialerNumber.value.isNotEmpty()) {
            _dialerNumber.value = _dialerNumber.value.dropLast(1)
        }
    }

    fun clearDialer() {
        _dialerNumber.value = ""
    }

    fun setCompanionForwardNumber(number: String) {
        _companionForwardNumber.value = number
    }

    fun enableCallForwarding(companionNumber: String) {
        val cleanNumber = companionNumber.trim()
        if (cleanNumber.isEmpty()) return

        val mmiCode = "*21*$cleanNumber#"
        _callForwardingStatus.value = "Enabling forwarding to $cleanNumber (*21*)..."

        val active = transportManager.activeTransport.value ?: TransportType.BLUETOOTH
        val msg = CompanionMessage(
            content = "Enable Call Forwarding: $mmiCode",
            sender = AppMode.COMPANION,
            transportType = active,
            payloadType = PayloadType.CALL_FORWARD_REQUEST,
            phoneNumber = mmiCode
        )
        transportManager.sendMessage(msg)
    }

    fun disableCallForwarding() {
        val mmiCode = "#21#"
        _callForwardingStatus.value = "Disabling forwarding (#21#)..."

        val active = transportManager.activeTransport.value ?: TransportType.BLUETOOTH
        val msg = CompanionMessage(
            content = "Disable Call Forwarding: $mmiCode",
            sender = AppMode.COMPANION,
            transportType = active,
            payloadType = PayloadType.CALL_FORWARD_REQUEST,
            phoneNumber = mmiCode
        )
        transportManager.sendMessage(msg)
    }

    fun toggleAudioBridge(enabled: Boolean) {
        _isAudioBridgeEnabled.value = enabled
        if (!enabled) {
            voiceAudioBridge.stop()
        }
    }

    fun setAudioTransportMode(mode: AudioTransportMode) {
        _audioTransportMode.value = mode
        voiceAudioBridge.transportMode = mode
    }

    fun toggleMute() {
        val muted = voiceAudioBridge.toggleMute()
        _isMicMuted.value = muted
    }

    fun toggleSpeaker() {
        val next = !_isSpeakerphoneOn.value
        voiceAudioBridge.setSpeakerphone(next)
        _isSpeakerphoneOn.value = next
    }

    fun sendNotificationReply(notificationId: String, replyText: String) {
        val active = transportManager.activeTransport.value ?: TransportType.BLUETOOTH
        val msg = CompanionMessage(
            content = "Reply: $replyText",
            sender = AppMode.COMPANION,
            transportType = active,
            payloadType = PayloadType.NOTIFICATION_REPLY,
            notificationId = notificationId,
            messageBody = replyText
        )
        transportManager.sendMessage(msg)
    }

    fun requestSendSms() {
        val recipient = _smsRecipient.value.trim()
        val text = _smsBody.value.trim()
        if (recipient.isEmpty() || text.isEmpty()) return

        _smsStatusMessage.value = "Sending SMS..."
        val active = transportManager.activeTransport.value ?: TransportType.BLUETOOTH
        val msg = CompanionMessage(
            content = "Send SMS to $recipient: $text",
            sender = AppMode.COMPANION,
            transportType = active,
            payloadType = PayloadType.SMS_SEND_REQUEST,
            phoneNumber = recipient,
            messageBody = text
        )
        val sent = transportManager.sendMessage(msg)
        if (sent) {
            _smsBody.value = ""
        }
    }

    fun requestDialCall() {
        val number = _dialerNumber.value.trim()
        if (number.isEmpty()) return

        val active = transportManager.activeTransport.value ?: TransportType.BLUETOOTH
        val msg = CompanionMessage(
            content = "Dial $number",
            sender = AppMode.COMPANION,
            transportType = active,
            payloadType = PayloadType.CALL_DIAL_REQUEST,
            phoneNumber = number
        )
        transportManager.sendMessage(msg)
    }

    fun requestAnswerCall() {
        val active = transportManager.activeTransport.value ?: TransportType.BLUETOOTH
        val msg = CompanionMessage(
            content = "Answer Call",
            sender = AppMode.COMPANION,
            transportType = active,
            payloadType = PayloadType.CALL_ANSWER_REQUEST
        )
        transportManager.sendMessage(msg)
    }

    fun requestRejectCall() {
        val active = transportManager.activeTransport.value ?: TransportType.BLUETOOTH
        val msg = CompanionMessage(
            content = "Reject Call",
            sender = AppMode.COMPANION,
            transportType = active,
            payloadType = PayloadType.CALL_REJECT_REQUEST
        )
        transportManager.sendMessage(msg)
        _currentCall.value = null
        IncomingCallActivity.dismissIfActive()
        voiceAudioBridge.stop()
    }

    fun startBluetoothScan() {
        if (!PermissionHelper.hasBluetoothPermissions(getApplication())) {
            _hasBluetoothPermissions.value = false
            return
        }
        transportManager.startBluetoothScan()
    }

    fun stopBluetoothScan() {
        transportManager.stopBluetoothScan()
    }

    fun connectBluetooth(device: BluetoothDeviceItem) {
        transportManager.connectBluetooth(device.address)
    }

    fun disconnect() {
        voiceAudioBridge.stop()
        transportManager.disconnect()
        PhoneLinkForegroundService.stop(getApplication())
    }

    fun sendMessage() {
        val text = _messageInput.value.trim()
        if (text.isNotEmpty()) {
            val mode = _appMode.value
            val success = transportManager.sendMessage(text, mode)
            if (success) {
                _messageInput.value = ""
            }
        }
    }

    fun clearMessages() {
        transportManager.clearMessages()
    }

    override fun onCleared() {
        super.onCleared()
        voiceAudioBridge.stop()
        PhoneLinkForegroundService.stop(getApplication())
        telephonyHandler.unregisterCallStateListener()
        transportManager.cleanup()
    }
}
