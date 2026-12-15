package com.phonelink.companion

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.phonelink.companion.data.model.AppMode
import com.phonelink.companion.ui.screens.CompanionModeScreen
import com.phonelink.companion.ui.screens.HostModeScreen
import com.phonelink.companion.ui.screens.ModeSelectionScreen
import com.phonelink.companion.ui.theme.PhoneLinkCompanionTheme
import com.phonelink.companion.ui.viewmodel.MainViewModel
import com.phonelink.companion.util.PermissionHelper

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            PhoneLinkCompanionTheme {
                MainAppContent(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.updatePermissionsState()
    }
}

@Composable
private fun MainAppContent(viewModel: MainViewModel) {
    val appMode by viewModel.appMode.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val activeTransport by viewModel.activeTransport.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val messageInput by viewModel.messageInput.collectAsState()

    val discoveredDevices by viewModel.discoveredDevices.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()

    // Permissions & Battery Statuses
    val hasBluetoothPermissions by viewModel.hasBluetoothPermissions.collectAsState()
    val hasTelephonyPermissions by viewModel.hasTelephonyPermissions.collectAsState()
    val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsState()
    val hasContactsPermission by viewModel.hasContactsPermission.collectAsState()
    val hasRecordAudioPermission by viewModel.hasRecordAudioPermission.collectAsState()
    val canDrawOverlays by viewModel.canDrawOverlays.collectAsState()
    val isNotificationAccessGranted by viewModel.isNotificationAccessGranted.collectAsState()
    val isBatteryOptimizationIgnored by viewModel.isBatteryOptimizationIgnored.collectAsState()
    val hasTelephonyHardware = viewModel.hasTelephonyHardware

    // Notifications, SMS, Dialer State
    val mirroredNotifications by viewModel.mirroredNotifications.collectAsState()
    val smsRecipient by viewModel.smsRecipient.collectAsState()
    val smsBody by viewModel.smsBody.collectAsState()
    val smsStatusMessage by viewModel.smsStatusMessage.collectAsState()
    val dialerNumber by viewModel.dialerNumber.collectAsState()
    val currentCall by viewModel.currentCall.collectAsState()

    // Contacts & Call Forwarding State
    val syncedContacts by viewModel.syncedContacts.collectAsState()
    val companionForwardNumber by viewModel.companionForwardNumber.collectAsState()
    val callForwardingStatus by viewModel.callForwardingStatus.collectAsState()

    // Voice Audio Bridge State
    val isAudioBridgeEnabled by viewModel.isAudioBridgeEnabled.collectAsState()
    val audioTransportMode by viewModel.audioTransportMode.collectAsState()
    val localWifiIp by viewModel.localWifiIp.collectAsState()
    val peerWifiIp by viewModel.peerWifiIp.collectAsState()
    val isMicMuted by viewModel.isMicMuted.collectAsState()
    val isSpeakerphoneOn by viewModel.isSpeakerphoneOn.collectAsState()

    // Permission launchers
    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionsMap ->
        val allGranted = permissionsMap.values.all { it }
        viewModel.setBluetoothPermissionsGranted(allGranted)
        viewModel.updatePermissionsState()
    }

    val telephonyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.updatePermissionsState()
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.updatePermissionsState()
        if (isGranted) {
            viewModel.syncContactsToCompanion()
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.updatePermissionsState()
    }

    fun requestAllHostPermissions() {
        val perms = mutableListOf<String>()
        perms.addAll(PermissionHelper.getRequiredBluetoothPermissions())
        perms.addAll(PermissionHelper.getNotificationPermission())
        btPermissionLauncher.launch(perms.toTypedArray())

        if (hasTelephonyHardware) {
            telephonyPermissionLauncher.launch(PermissionHelper.getHostTelephonyPermissions(viewModel.getApplication()))
        }
        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun requestCompanionPermissions() {
        val btPerms = mutableListOf<String>()
        btPerms.addAll(PermissionHelper.getRequiredBluetoothPermissions())
        btPerms.addAll(PermissionHelper.getNotificationPermission())
        btPermissionLauncher.launch(btPerms.toTypedArray())
        recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        when (appMode) {
            AppMode.UNSELECTED -> {
                ModeSelectionScreen(
                    onSelectMode = { selectedMode ->
                        viewModel.selectMode(selectedMode)
                        if (selectedMode == AppMode.HOST) {
                            requestAllHostPermissions()
                        } else {
                            requestCompanionPermissions()
                        }
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            AppMode.HOST -> {
                HostModeScreen(
                    connectionState = connectionState,
                    activeTransport = activeTransport,
                    messages = messages,
                    messageInput = messageInput,
                    onMessageInputChange = viewModel::setMessageInput,
                    onSendMessage = viewModel::sendMessage,
                    onClearMessages = viewModel::clearMessages,
                    onDisconnect = viewModel::disconnect,
                    onSwitchMode = { viewModel.selectMode(AppMode.UNSELECTED) },
                    hasBluetoothPermissions = hasBluetoothPermissions,
                    onRequestBluetoothPermissions = {
                        val perms = mutableListOf<String>()
                        perms.addAll(PermissionHelper.getRequiredBluetoothPermissions())
                        perms.addAll(PermissionHelper.getNotificationPermission())
                        btPermissionLauncher.launch(perms.toTypedArray())
                    },
                    hasTelephonyPermissions = hasTelephonyPermissions,
                    onRequestTelephonyPermissions = {
                        telephonyPermissionLauncher.launch(PermissionHelper.getHostTelephonyPermissions(viewModel.getApplication()))
                    },
                    isNotificationAccessGranted = isNotificationAccessGranted,
                    isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
                    canDrawOverlays = canDrawOverlays,
                    onRequestOverlayPermission = {
                        viewModel.getApplication<android.app.Application>().startActivity(
                            PermissionHelper.createManageOverlayPermissionIntent(viewModel.getApplication())
                        )
                    },
                    hasTelephonyHardware = hasTelephonyHardware,
                    hasContactsPermission = hasContactsPermission,
                    onRequestContactsPermission = {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    hasRecordAudioPermission = hasRecordAudioPermission,
                    onRequestRecordAudioPermission = {
                        recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    isAudioBridgeEnabled = isAudioBridgeEnabled,
                    onToggleAudioBridge = viewModel::toggleAudioBridge,
                    audioTransportMode = audioTransportMode,
                    onSelectAudioTransportMode = viewModel::setAudioTransportMode,
                    localWifiIp = localWifiIp,
                    peerWifiIp = peerWifiIp,
                    modifier = Modifier.padding(innerPadding)
                )
            }
            AppMode.COMPANION -> {
                CompanionModeScreen(
                    connectionState = connectionState,
                    activeTransport = activeTransport,
                    messages = messages,
                    messageInput = messageInput,
                    onMessageInputChange = viewModel::setMessageInput,
                    onSendMessage = viewModel::sendMessage,
                    onClearMessages = viewModel::clearMessages,
                    onDisconnect = viewModel::disconnect,
                    onSwitchMode = { viewModel.selectMode(AppMode.UNSELECTED) },
                    devices = discoveredDevices,
                    isScanning = isScanning,
                    hasBluetoothPermissions = hasBluetoothPermissions,
                    onRequestBluetoothPermissions = {
                        val perms = mutableListOf<String>()
                        perms.addAll(PermissionHelper.getRequiredBluetoothPermissions())
                        perms.addAll(PermissionHelper.getNotificationPermission())
                        btPermissionLauncher.launch(perms.toTypedArray())
                    },
                    onStartScan = viewModel::startBluetoothScan,
                    onStopScan = viewModel::stopBluetoothScan,
                    onSelectBluetoothDevice = viewModel::connectBluetooth,
                    canDrawOverlays = canDrawOverlays,
                    onRequestOverlayPermission = {
                        viewModel.getApplication<android.app.Application>().startActivity(
                            PermissionHelper.createManageOverlayPermissionIntent(viewModel.getApplication())
                        )
                    },
                    mirroredNotifications = mirroredNotifications,
                    onReplyNotification = viewModel::sendNotificationReply,
                    smsRecipient = smsRecipient,
                    smsBody = smsBody,
                    smsStatusMessage = smsStatusMessage,
                    onSmsRecipientChange = viewModel::setSmsRecipient,
                    onSmsBodyChange = viewModel::setSmsBody,
                    onSendSms = viewModel::requestSendSms,
                    dialerNumber = dialerNumber,
                    onDialerNumberChange = viewModel::setDialerNumber,
                    onDialerAppend = viewModel::appendDialerDigit,
                    onDialerDelete = viewModel::deleteDialerDigit,
                    onDialerClear = viewModel::clearDialer,
                    onDialCall = viewModel::requestDialCall,
                    currentCall = currentCall,
                    onAnswerCall = viewModel::requestAnswerCall,
                    onRejectCall = viewModel::requestRejectCall,
                    syncedContacts = syncedContacts,
                    companionForwardNumber = companionForwardNumber,
                    onCompanionForwardNumberChange = viewModel::setCompanionForwardNumber,
                    onEnableCallForwarding = viewModel::enableCallForwarding,
                    onDisableCallForwarding = viewModel::disableCallForwarding,
                    callForwardingStatus = callForwardingStatus,
                    isAudioBridgeEnabled = isAudioBridgeEnabled,
                    onToggleAudioBridge = viewModel::toggleAudioBridge,
                    audioTransportMode = audioTransportMode,
                    onSelectAudioTransportMode = viewModel::setAudioTransportMode,
                    localWifiIp = localWifiIp,
                    peerWifiIp = peerWifiIp,
                    isMicMuted = isMicMuted,
                    isSpeakerphoneOn = isSpeakerphoneOn,
                    onToggleMute = viewModel::toggleMute,
                    onToggleSpeaker = viewModel::toggleSpeaker,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}
