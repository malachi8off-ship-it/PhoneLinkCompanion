package com.phonelink.companion.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonelink.companion.data.model.ConnectionState
import com.phonelink.companion.data.model.TransportType
import com.phonelink.companion.ui.theme.StatusConnected
import com.phonelink.companion.ui.theme.StatusConnecting
import com.phonelink.companion.ui.theme.StatusDisconnected
import com.phonelink.companion.ui.theme.StatusListening

@Composable
fun StatusCard(
    connectionState: ConnectionState,
    activeTransport: TransportType?,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (statusColor, statusTitle, statusSubtitle) = when (connectionState) {
        is ConnectionState.Connected -> {
            Triple(
                StatusConnected,
                "Connected",
                "Peer: ${connectionState.peerName} (${connectionState.transport.displayName})"
            )
        }
        is ConnectionState.Connecting -> {
            Triple(
                StatusConnecting,
                "Connecting...",
                "Target: ${connectionState.target} via ${connectionState.transport.displayName}"
            )
        }
        is ConnectionState.Listening -> {
            Triple(
                StatusListening,
                "Server Listening",
                "${connectionState.details} (${connectionState.transport.displayName})"
            )
        }
        is ConnectionState.Error -> {
            Triple(
                StatusDisconnected,
                "Connection Error",
                connectionState.message
            )
        }
        is ConnectionState.Disconnected -> {
            Triple(
                StatusDisconnected,
                "Disconnected",
                "No active connection. Select USB or Bluetooth below to link."
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (connectionState.isConnected || connectionState.isListening || connectionState.isConnecting) {
                    OutlinedButton(
                        onClick = onDisconnect,
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusDisconnected)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Disconnect",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (connectionState.isListening) "Stop Server" else "Disconnect",
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = statusSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            )

            AnimatedVisibility(visible = activeTransport != null) {
                activeTransport?.let { transport ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (transport == TransportType.USB_LOCAL_SOCKET) Icons.Default.Usb else Icons.Default.Bluetooth,
                            contentDescription = transport.displayName,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = transport.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
