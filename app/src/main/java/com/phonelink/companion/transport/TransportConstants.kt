package com.phonelink.companion.transport

import java.util.UUID

object TransportConstants {
    const val USB_LOCAL_SOCKET_PORT = 8765
    const val DEFAULT_EMULATOR_HOST = "10.0.2.2"
    const val DEFAULT_LOOPBACK_HOST = "127.0.0.1"

    // Standard Bluetooth Serial Port Profile (SPP) UUID
    val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    // Dedicated PhoneLink UUID fallback if needed
    val PHONELINK_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0803450c0086")

    const val SERVICE_NAME = "PhoneLinkCompanion_RFCOMM"
}
