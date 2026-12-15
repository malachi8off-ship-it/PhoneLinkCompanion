package com.phonelink.companion.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.phonelink.companion.data.model.BluetoothDeviceItem
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.ConnectionState
import com.phonelink.companion.data.model.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException

/**
 * Handles Bluetooth Classic (RFCOMM SPP) connectivity with:
 * - Version-adaptive bonded device discovery
 * - Resilient automatic reconnection when companion socket drops
 * - Robust Host RFCOMM server loop
 */
class BluetoothTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onStateChanged: (ConnectionState) -> Unit,
    private val onMessageReceived: (CompanionMessage) -> Unit
) {
    private val tag = "BluetoothTransport"

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private var serverSocket: BluetoothServerSocket? = null
    private var hostListenJob: Job? = null
    private var reconnectJob: Job? = null
    private var activeChannel: ConnectionChannel? = null

    // Track last connected device address for auto-reconnection
    private var lastConnectedDeviceAddress: String? = null
    private var isUserDisconnected: Boolean = false

    private val _discoveredDevices = MutableStateFlow<List<BluetoothDeviceItem>>(emptyList())
    val discoveredDevices: StateFlow<List<BluetoothDeviceItem>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var isReceiverRegistered = false

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }

                    device?.let { dev ->
                        val name = try { dev.name ?: "Unknown Device" } catch (_: SecurityException) { "Unknown Device" }
                        val address = dev.address
                        val isBonded = try { dev.bondState == BluetoothDevice.BOND_BONDED } catch (_: SecurityException) { false }

                        val item = BluetoothDeviceItem(
                            name = name,
                            address = address,
                            isBonded = isBonded
                        )

                        val currentList = _discoveredDevices.value.toMutableList()
                        val existingIndex = currentList.indexOfFirst { it.address == address }
                        if (existingIndex >= 0) {
                            currentList[existingIndex] = item
                        } else {
                            currentList.add(item)
                        }
                        _discoveredDevices.value = currentList
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    Log.d(tag, "Bluetooth discovery started")
                    _isScanning.value = true
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    Log.d(tag, "Bluetooth discovery finished")
                    _isScanning.value = false
                }
            }
        }
    }

    val isBluetoothSupported: Boolean
        get() = bluetoothAdapter != null

    val isBluetoothEnabled: Boolean
        get() = bluetoothAdapter?.isEnabled == true

    /**
     * Retrieves currently bonded (paired) devices.
     */
    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<BluetoothDeviceItem> {
        val adapter = bluetoothAdapter ?: return emptyList()
        return try {
            adapter.bondedDevices?.map { device ->
                val name = try { device.name ?: "Paired Device" } catch (_: SecurityException) { "Paired Device" }
                BluetoothDeviceItem(
                    name = name,
                    address = device.address,
                    isBonded = true
                )
            } ?: emptyList()
        } catch (e: SecurityException) {
            Log.e(tag, "Permission missing for getBondedDevices", e)
            emptyList()
        }
    }

    /**
     * Seeds the discovered devices list with all already-paired devices immediately.
     */
    fun refreshPairedDevices() {
        val paired = getPairedDevices()
        if (paired.isNotEmpty()) {
            _discoveredDevices.value = paired
        }
    }

    /**
     * Starts device discovery scan.
     */
    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            onStateChanged(ConnectionState.Error("Bluetooth is turned off", TransportType.BLUETOOTH))
            return
        }

        registerDiscoveryReceiver()

        try {
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
            // Prime list with already paired devices immediately
            refreshPairedDevices()

            val started = adapter.startDiscovery()
            Log.d(tag, "startDiscovery initiated: $started")
            _isScanning.value = started
        } catch (e: SecurityException) {
            Log.e(tag, "SecurityException starting discovery", e)
            onStateChanged(ConnectionState.Error("Bluetooth scan permission missing", TransportType.BLUETOOTH))
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        try {
            if (bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter.cancelDiscovery()
            }
        } catch (_: SecurityException) {}
        _isScanning.value = false
    }

    /**
     * Start Host RFCOMM ServerSocket listening.
     */
    @SuppressLint("MissingPermission")
    fun startHostServer() {
        stop()

        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            onStateChanged(ConnectionState.Error("Bluetooth adapter not available or disabled", TransportType.BLUETOOTH))
            return
        }

        hostListenJob = scope.launch(Dispatchers.IO) {
            try {
                Log.d(tag, "Creating BluetoothServerSocket with SPP UUID ${TransportConstants.SPP_UUID}")
                val bServerSocket = adapter.listenUsingRfcommWithServiceRecord(
                    TransportConstants.SERVICE_NAME,
                    TransportConstants.SPP_UUID
                )
                serverSocket = bServerSocket

                val hostDisplayName = try { adapter.name ?: "Host" } catch (_: SecurityException) { "Host" }
                withContext(Dispatchers.Main) {
                    onStateChanged(ConnectionState.Listening(TransportType.BLUETOOTH, "SPP Server: $hostDisplayName"))
                }

                while (isActive) {
                    val socket: BluetoothSocket = try {
                        bServerSocket.accept()
                    } catch (e: IOException) {
                        if (!isActive) break
                        Log.w(tag, "Bluetooth accept cancelled or error: ${e.message}")
                        break
                    }

                    val peerDevice = socket.remoteDevice
                    val peerName = try { peerDevice.name ?: peerDevice.address } catch (_: SecurityException) { peerDevice.address }
                    Log.d(tag, "Accepted Bluetooth RFCOMM client: $peerName (${peerDevice.address})")

                    val closeable = Closeable {
                        try {
                            socket.close()
                        } catch (_: Exception) {}
                    }

                    val channel = ConnectionChannel(
                        inputStream = socket.inputStream,
                        outputStream = socket.outputStream,
                        transportType = TransportType.BLUETOOTH,
                        peerDescription = "BT: $peerName",
                        underlyingCloseable = closeable,
                        onMessageReceived = onMessageReceived,
                        onDisconnected = { reason ->
                            Log.d(tag, "Bluetooth client disconnected: $reason")
                            if (activeChannel?.peerDescription == "BT: $peerName") {
                                activeChannel = null
                                onStateChanged(ConnectionState.Listening(TransportType.BLUETOOTH, "SPP Server: $hostDisplayName"))
                            }
                        }
                    )

                    activeChannel = channel
                    channel.startListening(scope)

                    withContext(Dispatchers.Main) {
                        onStateChanged(ConnectionState.Connected(TransportType.BLUETOOTH, peerName))
                    }
                }
            } catch (e: SecurityException) {
                Log.e(tag, "Bluetooth permission missing for RFCOMM server", e)
                withContext(Dispatchers.Main) {
                    onStateChanged(ConnectionState.Error("Missing Bluetooth permissions for host server", TransportType.BLUETOOTH))
                }
            } catch (e: Exception) {
                Log.e(tag, "Bluetooth RFCOMM server error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onStateChanged(ConnectionState.Error("Bluetooth server error: ${e.message}", TransportType.BLUETOOTH))
                }
            }
        }
    }

    /**
     * Connect to Host device as Companion, with automatic background reconnection.
     */
    @SuppressLint("MissingPermission")
    fun connectAsCompanion(deviceAddress: String, isRetry: Boolean = false) {
        if (!isRetry) {
            isUserDisconnected = false
            lastConnectedDeviceAddress = deviceAddress
        }

        reconnectJob?.cancel()
        reconnectJob = null

        stop()
        stopScan()

        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            onStateChanged(ConnectionState.Error("Bluetooth adapter not available or disabled", TransportType.BLUETOOTH))
            return
        }

        scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                onStateChanged(ConnectionState.Connecting(TransportType.BLUETOOTH, deviceAddress))
            }

            try {
                try {
                    adapter.cancelDiscovery()
                } catch (_: SecurityException) {}

                val device = adapter.getRemoteDevice(deviceAddress)
                val peerName = try { device.name ?: deviceAddress } catch (_: SecurityException) { deviceAddress }

                Log.d(tag, "Connecting RFCOMM socket to $peerName ($deviceAddress)")
                val socket: BluetoothSocket = device.createRfcommSocketToServiceRecord(TransportConstants.SPP_UUID)

                socket.connect()
                Log.d(tag, "Connected RFCOMM socket to $peerName")

                val closeable = Closeable {
                    try {
                        socket.close()
                    } catch (_: Exception) {}
                }

                val channel = ConnectionChannel(
                    inputStream = socket.inputStream,
                    outputStream = socket.outputStream,
                    transportType = TransportType.BLUETOOTH,
                    peerDescription = "BT: $peerName",
                    underlyingCloseable = closeable,
                    onMessageReceived = onMessageReceived,
                    onDisconnected = { reason ->
                        Log.d(tag, "Bluetooth connection disconnected: $reason")
                        activeChannel = null
                        onStateChanged(ConnectionState.Disconnected)

                        // Trigger resilient auto-reconnect if not explicitly disconnected by user
                        if (!isUserDisconnected && lastConnectedDeviceAddress != null) {
                            scheduleAutoReconnect(lastConnectedDeviceAddress!!)
                        }
                    }
                )

                activeChannel = channel
                channel.startListening(scope)

                withContext(Dispatchers.Main) {
                    onStateChanged(ConnectionState.Connected(TransportType.BLUETOOTH, peerName))
                }
            } catch (e: SecurityException) {
                Log.e(tag, "Bluetooth permission missing for connect", e)
                withContext(Dispatchers.Main) {
                    onStateChanged(ConnectionState.Error("Bluetooth permission missing to connect", TransportType.BLUETOOTH))
                }
            } catch (e: Exception) {
                Log.e(tag, "Failed to connect to Bluetooth device $deviceAddress: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onStateChanged(ConnectionState.Error("Connection failed (${e.localizedMessage ?: "timeout"}). Reconnecting...", TransportType.BLUETOOTH))
                }
                if (!isUserDisconnected && lastConnectedDeviceAddress != null) {
                    scheduleAutoReconnect(lastConnectedDeviceAddress!!)
                }
            }
        }
    }

    private fun scheduleAutoReconnect(deviceAddress: String) {
        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            Log.d(tag, "Waiting 5 seconds before auto-reconnecting to $deviceAddress...")
            delay(5000)
            if (!isUserDisconnected && activeChannel == null) {
                Log.d(tag, "Auto-reconnecting to $deviceAddress...")
                connectAsCompanion(deviceAddress, isRetry = true)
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
            activeChannel?.close("Stopped")
        } catch (_: Exception) {}
        activeChannel = null

        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
    }

    fun disconnectByUser() {
        isUserDisconnected = true
        reconnectJob?.cancel()
        reconnectJob = null
        lastConnectedDeviceAddress = null
        stop()
    }

    fun cleanup() {
        disconnectByUser()
        stopScan()
        unregisterDiscoveryReceiver()
    }

    private fun registerDiscoveryReceiver() {
        if (!isReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            context.registerReceiver(discoveryReceiver, filter)
            isReceiverRegistered = true
        }
    }

    private fun unregisterDiscoveryReceiver() {
        if (isReceiverRegistered) {
            try {
                context.unregisterReceiver(discoveryReceiver)
            } catch (_: Exception) {}
            isReceiverRegistered = false
        }
    }
}
