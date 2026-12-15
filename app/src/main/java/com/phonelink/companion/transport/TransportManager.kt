package com.phonelink.companion.transport

import android.content.Context
import android.util.Log
import com.phonelink.companion.data.model.AppMode
import com.phonelink.companion.data.model.BluetoothDeviceItem
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.ConnectionState
import com.phonelink.companion.data.model.PayloadType
import com.phonelink.companion.data.model.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Unified Transport Manager coordinating Bluetooth Classic RFCOMM and Local USB Socket.
 */
class TransportManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val tag = "TransportManager"

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _messages = MutableStateFlow<List<CompanionMessage>>(emptyList())
    val messages: StateFlow<List<CompanionMessage>> = _messages.asStateFlow()

    private val _activeTransport = MutableStateFlow<TransportType?>(null)
    val activeTransport: StateFlow<TransportType?> = _activeTransport.asStateFlow()

    private val _messageEvents = MutableSharedFlow<CompanionMessage>(extraBufferCapacity = 64)
    val messageEvents: SharedFlow<CompanionMessage> = _messageEvents.asSharedFlow()

    private val usbTransport = UsbSocketTransport(
        scope = scope,
        onStateChanged = { state ->
            handleStateChange(TransportType.USB_LOCAL_SOCKET, state)
        },
        onMessageReceived = { message ->
            handleIncomingMessage(message)
        }
    )

    private val bluetoothTransport = BluetoothTransport(
        context = context,
        scope = scope,
        onStateChanged = { state ->
            handleStateChange(TransportType.BLUETOOTH, state)
        },
        onMessageReceived = { message ->
            handleIncomingMessage(message)
        }
    )

    val discoveredDevices: StateFlow<List<BluetoothDeviceItem>> = bluetoothTransport.discoveredDevices
    val isScanning: StateFlow<Boolean> = bluetoothTransport.isScanning
    val isBluetoothSupported: Boolean get() = bluetoothTransport.isBluetoothSupported
    val isBluetoothEnabled: Boolean get() = bluetoothTransport.isBluetoothEnabled

    init {
        // Automatically populate paired devices as soon as manager is initialized
        bluetoothTransport.refreshPairedDevices()
    }

    private fun handleStateChange(source: TransportType, state: ConnectionState) {
        Log.d(tag, "[$source] ConnectionState -> $state")

        when (state) {
            is ConnectionState.Connected -> {
                _activeTransport.value = source
                _connectionState.value = state
            }
            is ConnectionState.Connecting -> {
                _activeTransport.value = source
                _connectionState.value = state
            }
            is ConnectionState.Listening -> {
                if (_connectionState.value !is ConnectionState.Connected) {
                    _connectionState.value = state
                }
            }
            is ConnectionState.Disconnected -> {
                if (_activeTransport.value == source || _activeTransport.value == null) {
                    _activeTransport.value = null
                    _connectionState.value = state
                }
            }
            is ConnectionState.Error -> {
                if (_activeTransport.value == source || _connectionState.value !is ConnectionState.Connected) {
                    _connectionState.value = state
                }
            }
        }
    }

    private fun handleIncomingMessage(message: CompanionMessage) {
        Log.d(tag, "Received message payload: ${message.payloadType} content=${message.content}")
        scope.launch {
            _messages.value = _messages.value + message
            _messageEvents.emit(message)
        }
    }

    fun startHost(enableBluetooth: Boolean = true) {
        Log.d(tag, "Starting Host services (Bluetooth: $enableBluetooth)")
        if (enableBluetooth && isBluetoothSupported) {
            bluetoothTransport.startHostServer()
        }
        usbTransport.startHostServer()
    }

    fun connectUsb(host: String = TransportConstants.DEFAULT_LOOPBACK_HOST, port: Int = TransportConstants.USB_LOCAL_SOCKET_PORT) {
        Log.d(tag, "Connecting via USB Socket to $host:$port")
        usbTransport.connectAsCompanion(host, port)
    }

    fun connectBluetooth(deviceAddress: String) {
        Log.d(tag, "Connecting via Bluetooth to $deviceAddress")
        bluetoothTransport.connectAsCompanion(deviceAddress)
    }

    fun startBluetoothScan() {
        bluetoothTransport.startScan()
    }

    fun stopBluetoothScan() {
        bluetoothTransport.stopScan()
    }

    fun refreshPairedDevices() {
        bluetoothTransport.refreshPairedDevices()
    }

    fun sendMessage(message: CompanionMessage): Boolean {
        val active = _activeTransport.value
        var success = false

        if (active == TransportType.BLUETOOTH || active == null) {
            if (bluetoothTransport.sendMessage(message)) {
                success = true
            }
        }
        if (!success && (active == TransportType.USB_LOCAL_SOCKET || active == null)) {
            if (usbTransport.sendMessage(message)) {
                success = true
            }
        }

        if (success) {
            scope.launch {
                _messages.value = _messages.value + message
            }
        }
        return success
    }

    fun sendMessage(content: String, sender: AppMode): Boolean {
        val active = _activeTransport.value ?: TransportType.BLUETOOTH
        val msg = CompanionMessage(
            content = content,
            sender = sender,
            transportType = active,
            payloadType = PayloadType.PING
        )
        return sendMessage(msg)
    }

    fun disconnect() {
        usbTransport.stop()
        bluetoothTransport.disconnectByUser()
        _activeTransport.value = null
        _connectionState.value = ConnectionState.Disconnected
    }

    fun clearMessages() {
        _messages.value = emptyList()
    }

    fun cleanup() {
        disconnect()
        usbTransport.stop()
        bluetoothTransport.cleanup()
    }
}
