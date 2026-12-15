package com.phonelink.companion.transport

import android.util.Log
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.ConnectionState
import com.phonelink.companion.data.model.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Handles communication over a TCP local socket.
 * Typically used with ADB reverse / forward on port 8765.
 *
 * When Host Mode is active:
 *   Listens on ServerSocket(port 8765).
 *   Command for ADB reverse (run on dev host): `adb reverse tcp:8765 tcp:8765`
 *
 * When Companion Mode connects:
 *   Opens a client Socket to either 127.0.0.1:8765 (ADB reverse) or 10.0.2.2:8765 (Emulator to dev host).
 */
class UsbSocketTransport(
    private val scope: CoroutineScope,
    private val onStateChanged: (ConnectionState) -> Unit,
    private val onMessageReceived: (CompanionMessage) -> Unit
) {
    private val tag = "UsbSocketTransport"

    private var serverSocket: ServerSocket? = null
    private var hostListenJob: Job? = null
    private var activeChannel: ConnectionChannel? = null

    val isConnected: Boolean
        get() = activeChannel != null

    /**
     * Start the USB / Local TCP server on port 8765 (Host Mode).
     */
    fun startHostServer(port: Int = TransportConstants.USB_LOCAL_SOCKET_PORT) {
        stop()

        hostListenJob = scope.launch(Dispatchers.IO) {
            try {
                // Bind to all interfaces so both USB reverse and local connections can reach it
                val sSocket = ServerSocket()
                sSocket.reuseAddress = true
                sSocket.bind(InetSocketAddress("0.0.0.0", port))
                serverSocket = sSocket

                Log.d(tag, "Host ServerSocket listening on port $port")
                withContext(Dispatchers.Main) {
                    onStateChanged(ConnectionState.Listening(TransportType.USB_LOCAL_SOCKET, "Port $port"))
                }

                while (isActive && !sSocket.isClosed) {
                    val clientSocket = sSocket.accept()
                    val peerDesc = "${clientSocket.inetAddress.hostAddress}:${clientSocket.port}"
                    Log.d(tag, "Host accepted USB client connection from $peerDesc")

                    // Configure client socket options
                    clientSocket.tcpNoDelay = true
                    clientSocket.keepAlive = true

                    val closeable = Closeable {
                        try {
                            clientSocket.close()
                        } catch (_: Exception) {}
                    }

                    val channel = ConnectionChannel(
                        inputStream = clientSocket.getInputStream(),
                        outputStream = clientSocket.getOutputStream(),
                        transportType = TransportType.USB_LOCAL_SOCKET,
                        peerDescription = "USB: $peerDesc",
                        underlyingCloseable = closeable,
                        onMessageReceived = onMessageReceived,
                        onDisconnected = { reason ->
                            Log.d(tag, "USB Client disconnected: $reason")
                            if (activeChannel?.peerDescription == "USB: $peerDesc") {
                                activeChannel = null
                                onStateChanged(ConnectionState.Listening(TransportType.USB_LOCAL_SOCKET, "Port $port"))
                            }
                        }
                    )

                    activeChannel = channel
                    channel.startListening(scope)

                    withContext(Dispatchers.Main) {
                        onStateChanged(ConnectionState.Connected(TransportType.USB_LOCAL_SOCKET, peerDesc))
                    }
                }
            } catch (e: Exception) {
                if (isActive && serverSocket?.isClosed == false) {
                    Log.e(tag, "Error in Host ServerSocket: ${e.message}", e)
                    withContext(Dispatchers.Main) {
                        onStateChanged(ConnectionState.Error("USB Server error: ${e.message}", TransportType.USB_LOCAL_SOCKET))
                    }
                }
            }
        }
    }

    /**
     * Connect to Host TCP Server (Companion Mode).
     */
    fun connectAsCompanion(host: String = TransportConstants.DEFAULT_LOOPBACK_HOST, port: Int = TransportConstants.USB_LOCAL_SOCKET_PORT) {
        stop()

        scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                onStateChanged(ConnectionState.Connecting(TransportType.USB_LOCAL_SOCKET, "$host:$port"))
            }

            try {
                Log.d(tag, "Attempting USB connection to $host:$port")
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.keepAlive = true
                socket.connect(InetSocketAddress(host, port), 6000)

                val peerDesc = "$host:$port"
                Log.d(tag, "Successfully connected to $peerDesc")

                val closeable = Closeable {
                    try {
                        socket.close()
                    } catch (_: Exception) {}
                }

                val channel = ConnectionChannel(
                    inputStream = socket.getInputStream(),
                    outputStream = socket.getOutputStream(),
                    transportType = TransportType.USB_LOCAL_SOCKET,
                    peerDescription = "USB: $peerDesc",
                    underlyingCloseable = closeable,
                    onMessageReceived = onMessageReceived,
                    onDisconnected = { reason ->
                        Log.d(tag, "USB Connection closed: $reason")
                        activeChannel = null
                        onStateChanged(ConnectionState.Disconnected)
                    }
                )

                activeChannel = channel
                channel.startListening(scope)

                withContext(Dispatchers.Main) {
                    onStateChanged(ConnectionState.Connected(TransportType.USB_LOCAL_SOCKET, peerDesc))
                }
            } catch (e: Exception) {
                Log.e(tag, "Failed to connect to USB $host:$port: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onStateChanged(
                        ConnectionState.Error(
                            "Cannot connect to $host:$port (${e.localizedMessage ?: "Connection refused"}). Ensure ADB forward/reverse is configured.",
                            TransportType.USB_LOCAL_SOCKET
                        )
                    )
                }
            }
        }
    }

    fun sendMessage(message: CompanionMessage): Boolean {
        return activeChannel?.sendMessage(message) ?: false
    }

    fun stop() {
        hostListenJob?.cancel()
        hostListenJob = null

        try {
            activeChannel?.close("Stopped by user")
        } catch (_: Exception) {}
        activeChannel = null

        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
    }
}
