package com.phonelink.companion.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonelink.companion.audio.AudioTransportMode
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.ConnectionState
import com.phonelink.companion.data.model.TransportType
import com.phonelink.companion.ui.components.MessageListView
import com.phonelink.companion.ui.components.MessagePingBox
import com.phonelink.companion.ui.components.StatusCard
import com.phonelink.companion.ui.theme.PrimaryBlue
import com.phonelink.companion.util.PermissionHelper

@Composable
fun HostModeScreen(
    connectionState: ConnectionState,
    activeTransport: TransportType?,
    messages: List<CompanionMessage>,
    messageInput: String,
    onMessageInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onClearMessages: () -> Unit,
    onDisconnect: () -> Unit,
    onSwitchMode: () -> Unit,
    // Permissions & Battery Status
    hasBluetoothPermissions: Boolean,
    onRequestBluetoothPermissions: () -> Unit,
    hasTelephonyPermissions: Boolean,
    onRequestTelephonyPermissions: () -> Unit,
    isNotificationAccessGranted: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    canDrawOverlays: Boolean,
    onRequestOverlayPermission: () -> Unit,
    hasTelephonyHardware: Boolean,
    hasContactsPermission: Boolean,
    onRequestContactsPermission: () -> Unit,
    hasRecordAudioPermission: Boolean,
    onRequestRecordAudioPermission: () -> Unit,
    // Audio Bridge Controls
    isAudioBridgeEnabled: Boolean,
    onToggleAudioBridge: (Boolean) -> Unit,
    audioTransportMode: AudioTransportMode,
    onSelectAudioTransportMode: (AudioTransportMode) -> Unit,
    localWifiIp: String?,
    peerWifiIp: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Host Mode",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
                Text(
                    text = "Primary Phone (Notification & Call Hub)",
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

        // Live Connection Status
        StatusCard(
            connectionState = connectionState,
            activeTransport = activeTransport,
            onDisconnect = onDisconnect
        )

        // Voice Audio Bridge Settings Card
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
                                text = "Voice Audio Bridge",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Live 2-way call audio with auto-speakerphone",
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
                            text = "Local IP: ${localWifiIp ?: "Not connected to Wi-Fi/Hotspot"} | Peer IP: ${peerWifiIp ?: "Waiting for handshake..."}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF29B6F6)
                        )
                    }
                }
            }
        }

        // Setup Cards
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Universal Host Setup & Permissions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 1. Overlay / Display Over Other Apps (Critical for Android 10+ background calls)
                PermissionRowItem(
                    title = "Display Over Other Apps",
                    description = "Required on Vivo/Android 10+ to launch outgoing calls while minimized",
                    icon = Icons.Default.Layers,
                    isGranted = canDrawOverlays,
                    buttonLabel = "Enable Overlay",
                    onAction = onRequestOverlayPermission
                )

                // 2. Notification Listener Permission Card
                PermissionRowItem(
                    title = "Notification Mirroring & Reply",
                    description = "Capture WhatsApp & SMS and execute remote replies",
                    icon = Icons.Default.Notifications,
                    isGranted = isNotificationAccessGranted,
                    buttonLabel = "Enable",
                    onAction = {
                        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(intent)
                    }
                )

                // Android 13+ Restricted Settings Warning / Helper
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isNotificationAccessGranted) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A281E))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFB74D), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Android 13+ Restricted Settings?",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFFFB74D),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "If Android grays out Notification Access for sideloaded apps: Open App Info -> tap 3 dots (top right) -> 'Allow restricted settings'.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    context.startActivity(PermissionHelper.createAppDetailsSettingsIntent(context))
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB74D)),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Open App Info", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 3. Contacts Sync Permission Card
                PermissionRowItem(
                    title = "Host Contacts Sync",
                    description = "Syncs address book to Companion dialer & messages",
                    icon = Icons.Default.Person,
                    isGranted = hasContactsPermission,
                    buttonLabel = "Grant",
                    onAction = onRequestContactsPermission
                )

                // 4. Audio Recording Permission Card (for Voice Bridge)
                PermissionRowItem(
                    title = "Microphone Recording",
                    description = "Required for live two-way Bluetooth voice audio streaming",
                    icon = Icons.Default.Mic,
                    isGranted = hasRecordAudioPermission,
                    buttonLabel = "Grant",
                    onAction = onRequestRecordAudioPermission
                )

                // 5. Battery Optimization Bypass for Vivo, Oppo, Xiaomi, Samsung
                PermissionRowItem(
                    title = "OEM Background Protection",
                    description = "Disable battery killing for resilient 24/7 Bluetooth link",
                    icon = Icons.Default.BatteryChargingFull,
                    isGranted = isBatteryOptimizationIgnored,
                    buttonLabel = "Bypass",
                    onAction = {
                        try {
                            context.startActivity(PermissionHelper.createIgnoreBatteryOptimizationIntent(context))
                        } catch (_: Exception) {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }
                )

                // 6. Telephony (SMS & Calls) Card
                if (hasTelephonyHardware) {
                    PermissionRowItem(
                        title = "Calls & SMS Dispatches",
                        description = "Direct cellular SMS sending & phone dialing",
                        icon = Icons.Default.Phone,
                        isGranted = hasTelephonyPermissions,
                        buttonLabel = "Grant",
                        onAction = onRequestTelephonyPermissions
                    )
                }

                // 7. Bluetooth Classic
                PermissionRowItem(
                    title = "Bluetooth RFCOMM Service",
                    description = "Accept wireless connections from Companion phone",
                    icon = Icons.Default.Bluetooth,
                    isGranted = hasBluetoothPermissions,
                    buttonLabel = "Grant",
                    onAction = onRequestBluetoothPermissions
                )
            }
        }

        // Live Test Ping Box & Stream
        MessagePingBox(
            messageText = messageInput,
            onMessageChange = onMessageInputChange,
            onSend = onSendMessage,
            isConnected = connectionState is ConnectionState.Connected,
            currentMode = com.phonelink.companion.data.model.AppMode.HOST,
            modifier = Modifier.fillMaxWidth()
        )

        MessageListView(
            messages = messages,
            currentMode = com.phonelink.companion.data.model.AppMode.HOST,
            onClear = onClearMessages,
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
        )
    }
}

@Composable
private fun PermissionRowItem(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isGranted: Boolean,
    buttonLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surface,
                RoundedCornerShape(8.dp)
            )
            .border(
                1.dp,
                if (isGranted) Color(0xFF25D366).copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                RoundedCornerShape(8.dp)
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isGranted) Color(0xFF25D366).copy(alpha = 0.15f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Default.CheckCircle else icon,
                contentDescription = null,
                tint = if (isGranted) Color(0xFF25D366) else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!isGranted) {
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.height(34.dp)
            ) {
                Text(text = buttonLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
