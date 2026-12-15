package com.phonelink.companion.data.model

sealed class ConnectionState {
    object Disconnected : ConnectionState()
    data class Listening(val transport: TransportType, val details: String) : ConnectionState()
    data class Connecting(val transport: TransportType, val target: String) : ConnectionState()
    data class Connected(val transport: TransportType, val peerName: String) : ConnectionState()
    data class Error(val message: String, val transport: TransportType? = null) : ConnectionState()

    val isConnected: Boolean
        get() = this is Connected

    val isListening: Boolean
        get() = this is Listening

    val isConnecting: Boolean
        get() = this is Connecting
}
