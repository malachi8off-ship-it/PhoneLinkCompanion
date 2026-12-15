package com.phonelink.companion.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonelink.companion.audio.AudioTransportMode
import com.phonelink.companion.data.model.BluetoothDeviceItem
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.ConnectionState
import com.phonelink.companion.data.model.ContactItem
import com.phonelink.companion.data.model.TransportType
import com.phonelink.companion.ui.components.BluetoothDeviceListCard
import com.phonelink.companion.ui.components.CallForwardingCard
import com.phonelink.companion.ui.components.IncomingCallBanner
import com.phonelink.companion.ui.components.MessageListView
import com.phonelink.companion.ui.components.MessagePingBox
import com.phonelink.companion.ui.components.NotificationCard
import com.phonelink.companion.ui.components.SearchableContactsPicker
import com.phonelink.companion.ui.components.StatusCard
import com.phonelink.companion.ui.theme.SecondaryTeal

@Composable
fun CompanionModeScreen(
    connectionState: ConnectionState,
    activeTransport: TransportType?,
    messages: List<CompanionMessage>,
    messageInput: String,
    onMessageInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onClearMessages: () -> Unit,
    onDisconnect: () -> Unit,
    onSwitchMode: () -> Unit,
    // Bluetooth config
    devices: List<BluetoothDeviceItem>,
    isScanning: Boolean,
    hasBluetoothPermissions: Boolean,
    onRequestBluetoothPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelectBluetoothDevice: (BluetoothDeviceItem) -> Unit,
    // Overlay permission for ColorOS / Android 11 lockscreen wake
    canDrawOverlays: Boolean,
    onRequestOverlayPermission: () -> Unit,
    // Notifications & SMS
    mirroredNotifications: List<CompanionMessage>,
    onReplyNotification: (notificationId: String, replyText: String) -> Unit,
    smsRecipient: String,
    smsBody: String,
    smsStatusMessage: String?,
    onSmsRecipientChange: (String) -> Unit,
    onSmsBodyChange: (String) -> Unit,
    onSendSms: () -> Unit,
    // Dialer
    dialerNumber: String,
    onDialerNumberChange: (String) -> Unit,
    onDialerAppend: (String) -> Unit,
    onDialerDelete: () -> Unit,
    onDialerClear: () -> Unit,
    onDialCall: () -> Unit,
    currentCall: CompanionMessage?,
    onAnswerCall: () -> Unit,
    onRejectCall: () -> Unit,
    // Contacts & Call Forwarding
    syncedContacts: List<ContactItem>,
    companionForwardNumber: String,
    onCompanionForwardNumberChange: (String) -> Unit,
    onEnableCallForwarding: (String) -> Unit,
    onDisableCallForwarding: () -> Unit,
    callForwardingStatus: String?,
    // Experimental Voice Audio Bridge
    isAudioBridgeEnabled: Boolean,
    onToggleAudioBridge: (Boolean) -> Unit,
    audioTransportMode: AudioTransportMode,
    onSelectAudioTransportMode: (AudioTransportMode) -> Unit,
    localWifiIp: String?,
    peerWifiIp: String?,
    isMicMuted: Boolean,
    isSpeakerphoneOn: Boolean,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Notifications", "Messages", "Dialer", "Ping Test", "Connect")

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Companion Mode",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryTeal
                )
                Text(
                    text = "Secondary Phone (Remote Control)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = onSwitchMode,
                shape = RoundedCornerShape(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Switch Mode", fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Connection Status Banner
        StatusCard(
            connectionState = connectionState,
            activeTransport = activeTransport,
            onDisconnect = onDisconnect
        )

        // Lockscreen Wake Overlay Permission Alert for ColorOS / Android 11
        if (!canDrawOverlays) {
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Layers, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Enable 'Display over other apps' to wake screen for calls",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                    Button(
                        onClick = onRequestOverlayPermission,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Enable", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Incoming Call Banner with Voice Audio Bridge controls
        IncomingCallBanner(
            callMessage = currentCall,
            onAnswer = onAnswerCall,
            onReject = onRejectCall,
            isAudioBridgeEnabled = isAudioBridgeEnabled,
            isMicMuted = isMicMuted,
            isSpeakerphoneOn = isSpeakerphoneOn,
            onToggleMute = onToggleMute,
            onToggleSpeaker = onToggleSpeaker,
            modifier = Modifier.padding(top = 8.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Navigation Tabs
        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 0.dp,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = SecondaryTeal,
            modifier = Modifier.fillMaxWidth()
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Text(
                            text = title,
                            fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.sp
                        )
                    },
                    icon = {
                        when (index) {
                            0 -> Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                            1 -> Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                            2 -> Icon(Icons.Default.Dialpad, contentDescription = null, modifier = Modifier.size(18.dp))
                            3 -> Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                            4 -> Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tab Content
        when (selectedTabIndex) {
            // Tab 0: Notifications (WhatsApp & SMS Mirroring)
            0 -> {
                if (mirroredNotifications.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No mirrored notifications yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Incoming WhatsApp and SMS alerts on your Host phone will appear here with inline remote reply.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(mirroredNotifications, key = { it.id }) { notif ->
                            NotificationCard(
                                notification = notif,
                                onReply = { replyText ->
                                    notif.notificationId?.let { id ->
                                        onReplyNotification(id, replyText)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Tab 1: Messages (Send SMS via Host) + Synced Contacts Picker
            1 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SearchableContactsPicker(
                        contacts = syncedContacts,
                        onSelectContact = { contact ->
                            onSmsRecipientChange(contact.number)
                        }
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Send SMS via Host Phone",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SecondaryTeal
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Texts are dispatched directly from the Host SIM card.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            OutlinedTextField(
                                value = smsRecipient,
                                onValueChange = onSmsRecipientChange,
                                label = { Text("Recipient Phone Number") },
                                placeholder = { Text("+1234567890") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = smsBody,
                                onValueChange = onSmsBodyChange,
                                label = { Text("Message Text") },
                                placeholder = { Text("Type your SMS message...") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            )

                            if (smsStatusMessage != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = smsStatusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (smsStatusMessage.contains("success", ignoreCase = true)) Color(0xFF25D366) else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = onSendSms,
                                enabled = smsRecipient.isNotBlank() && smsBody.isNotBlank() && connectionState is ConnectionState.Connected,
                                colors = ButtonDefaults.buttonColors(containerColor = SecondaryTeal),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Send SMS Text", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Tab 2: Dialer + Contacts + Call Forwarding + Voice Audio Bridge Toggle
            2 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Call Forwarding Card (Zero-lag cellular audio option)
                    CallForwardingCard(
                        companionNumber = companionForwardNumber,
                        onCompanionNumberChange = onCompanionForwardNumberChange,
                        onEnableForwarding = onEnableCallForwarding,
                        onDisableForwarding = onDisableCallForwarding,
                        statusText = callForwardingStatus
                    )

                    // Bluetooth Voice Audio Bridge Settings Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = if (isAudioBridgeEnabled) Color(0xFF29B6F6) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Bluetooth Voice Audio Bridge",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Streams live 2-way call audio with echo gating",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = isAudioBridgeEnabled,
                                    onCheckedChange = onToggleAudioBridge,
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF29B6F6))
                                )
                            }

                            if (isAudioBridgeEnabled) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Audio Transport Mode:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = audioTransportMode == AudioTransportMode.BLUETOOTH_RFCOMM,
                                        onClick = { onSelectAudioTransportMode(AudioTransportMode.BLUETOOTH_RFCOMM) },
                                        label = { Text("Bluetooth (8 kHz Telephony)", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )

                                    FilterChip(
                                        selected = audioTransportMode == AudioTransportMode.WIFI_UDP,
                                        onClick = { onSelectAudioTransportMode(AudioTransportMode.WIFI_UDP) },
                                        label = { Text("Wi-Fi / Hotspot UDP (16 kHz)", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )
                                }

                                if (audioTransportMode == AudioTransportMode.WIFI_UDP) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Local IP: ${localWifiIp ?: "No Wi-Fi/Hotspot"} | Peer IP: ${peerWifiIp ?: "Waiting for handshake..."}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF29B6F6)
                                    )
                                }
                            }
                        }
                    }

                    // Synced Contacts Picker in Dialer
                    SearchableContactsPicker(
                        contacts = syncedContacts,
                        onSelectContact = { contact ->
                            onDialerNumberChange(contact.number)
                        }
                    )

                    // Keypad Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Number Display Box
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surface,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dialerNumber.ifEmpty { "Enter Number" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dialerNumber.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )

                                if (dialerNumber.isNotEmpty()) {
                                    IconButton(onClick = onDialerDelete) {
                                        Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Delete digit")
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Keypad
                            val keypad = listOf(
                                listOf("1", "2", "3"),
                                listOf("4", "5", "6"),
                                listOf("7", "8", "9"),
                                listOf("*", "0", "#")
                            )

                            for (row in keypad) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    for (digit in row) {
                                        Box(
                                            modifier = Modifier
                                                .size(60.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable { onDialerAppend(digit) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = digit,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Call Button
                            Button(
                                onClick = onDialCall,
                                enabled = dialerNumber.isNotBlank() && connectionState is ConnectionState.Connected,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                shape = RoundedCornerShape(28.dp),
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Default.Phone, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Call via Host", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }

            // Tab 3: Ping Test Box
            3 -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MessagePingBox(
                        messageText = messageInput,
                        onMessageChange = onMessageInputChange,
                        onSend = onSendMessage,
                        isConnected = connectionState is ConnectionState.Connected,
                        currentMode = com.phonelink.companion.data.model.AppMode.COMPANION,
                        modifier = Modifier.fillMaxWidth()
                    )

                    MessageListView(
                        messages = messages,
                        currentMode = com.phonelink.companion.data.model.AppMode.COMPANION,
                        onClear = onClearMessages,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }

            // Tab 4: Connect (Bluetooth Discovery & Paired List)
            4 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BluetoothDeviceListCard(
                        devices = devices,
                        isScanning = isScanning,
                        hasPermissions = hasBluetoothPermissions,
                        onRequestPermissions = onRequestBluetoothPermissions,
                        onStartScan = onStartScan,
                        onStopScan = onStopScan,
                        onDeviceSelected = onSelectBluetoothDevice,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
