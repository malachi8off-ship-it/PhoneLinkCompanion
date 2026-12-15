package com.phonelink.companion.data.model

data class BluetoothDeviceItem(
    val name: String,
    val address: String,
    val isBonded: Boolean,
    val rssi: Short? = null
)
