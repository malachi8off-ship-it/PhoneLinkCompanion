# PhoneLink Companion

A dual-mode Android application built with **Kotlin** and **Jetpack Compose** that links a primary Android phone (**Host Mode**) with a secondary Android phone or tablet (**Companion Mode**) over **Bluetooth Classic (RFCOMM SPP)** and an optional **local Wi-Fi / Hotspot UDP** audio bridge.

Carry or leave your primary SIM phone nearby and handle WhatsApp notifications, SMS, contacts, and phone calls directly from your secondary device.

---

## Architecture Overview

```
+-------------------------------------------------------------------+
|                   MainActivity / Jetpack Compose                  |
+---------------------------------+---------------------------------+
                                  |
                        +---------v---------+
                        |   MainViewModel   |
                        +---------+---------+
                                  |
        +-------------------------+-------------------------+
        |                                                   |
+-------v-------------------+                   +-----------v-----------+
|     TransportManager      |                   |   VoiceAudioBridge    |
|  (Bluetooth RFCOMM SPP)   |                   | (8kHz BT / 16kHz UDP) |
+-------+-------------------+                   +-----------------------+
        |
+-------v-------------------+
|    ConnectionChannel      |
|  (Line-Delimited JSON)    |
+---------------------------+
```

- **Host Mode**: Runs a Bluetooth RFCOMM SPP server inside a persistent `PhoneLinkForegroundService`, captures notifications via `NotificationListenerService`, monitors cellular call states, dispatches SMS via `SmsManager`, places calls via `TelecomManager`, and syncs contacts.
- **Companion Mode**: Connects to the paired Host device over Bluetooth RFCOMM (with automatic 5-second background reconnection) and provides a tabbed interface for **Notifications**, **Messages**, **Dialer**, **Ping Test**, and **Connect**.

---

## Working Features

- **WhatsApp & SMS Notification Mirroring + Inline Remote Reply**:
  - `CompanionNotificationListener` captures incoming WhatsApp (`com.whatsapp`, `com.whatsapp.w4b`) and SMS/messaging notifications, extracts the sender name, message body, and `RemoteInput` reply action, and forwards them to Companion Mode.
  - Typing a reply on Companion Mode triggers the cached `RemoteInput` directly on the Host phone without opening the messaging app.
- **Host Contacts Sync**:
  - Queries `ContactsContract.CommonDataKinds.Phone` on the Host phone, deduplicates entries by phone number, and syncs the contact list to Companion Mode on connection.
  - Searchable contacts picker integrated into both the **Dialer** and **Messages** tabs.
- **Remote SMS Sending**:
  - Compose and send SMS messages from Companion Mode; dispatched directly through the Host phone's SIM via `SmsManager`.
- **Remote Call Dialing, Answering & Lock-Screen Alerts**:
  - Dial numbers from Companion Mode using `TelecomManager.placeCall()` / `Intent.ACTION_CALL` with automatic `PhoneAccountHandle` attachment for dual-SIM phones.
  - Incoming calls on Host trigger a full-screen lock-screen wake activity (`IncomingCallActivity`) on Companion Mode with **Answer** and **Decline** controls.
- **Call Forwarding Toggle (Zero-Lag Cellular Audio)**:
  - Save your Companion phone's number in the Dialer tab and toggle **Enable (`*21*<number>#`)** or **Disable (`#21#`)** to forward cellular calls via carrier MMI codes.
- **Experimental Two-Way Voice Audio Bridge**:
  - Streams live voice audio during active calls (`CALL_STATE_OFFHOOK`) over either **Bluetooth RFCOMM (8 kHz mono PCM)** or **Wi-Fi / Hotspot UDP (16 kHz mono PCM)** using automatic IP handshake over Bluetooth.
  - Includes software half-duplex echo gating, hardware `AcousticEchoCanceler` (where supported), and Companion **Mute** / **Speaker** controls.
- **Universal Compatibility (Android 8.0 – Android 16+)**:
  - Version-adaptive Bluetooth permissions (`BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN` on Android 12+, `ACCESS_FINE_LOCATION` on Android 11 and lower, `POST_NOTIFICATIONS` on Android 13+).
  - Safe `PackageManager.FEATURE_TELEPHONY` fallbacks so Wi-Fi-only tablets can run Companion or WhatsApp-mirroring Host Mode without crashing.

---

## Known Android OS Limitations

Unrooted Android enforces strict security boundaries on cellular telephony and Bluetooth audio profiles:

1. **No Unrooted Bluetooth HFP Client (Headset Audio Sink)**:
   - Standard Android devices cannot act as a Bluetooth Hands-Free Profile (HFP) headset/client for another phone without root access, AOSP platform signing keys, or `BLUETOOTH_PRIVILEGED` system permissions.
2. **No Unrooted Cellular Downlink Audio Capture**:
   - Android blocks third-party apps from capturing raw cellular call downlink audio (`VOICE_CALL` / `VOICE_DOWNLINK` requires the privileged `CAPTURE_AUDIO_OUTPUT` permission).
   - **Workaround 1 (Best Audio Quality)**: Use the built-in **Call Forwarding (`*21*`)** card in the Companion Dialer tab to forward cellular calls directly to your Companion device's SIM for zero-lag native voice quality.
   - **Workaround 2 (Experimental Bridge)**: Enable the **Voice Audio Bridge** (especially in **Wi-Fi / Hotspot UDP** mode when both devices share a Wi-Fi network or mobile hotspot). Host Mode automatically enables speakerphone during active calls so its microphone captures the call audio, while software half-duplex echo gating suppresses self-echo.

---

## Installation & Setup Guide

### 1. Sideloading & Google Play Protect
When installing the debug APK manually on physical devices:
- If **Google Play Protect** warns about an unrecognized app during installation, tap **More details -> Install anyway** (or temporarily pause Play Protect scanning in the Play Store settings if blocked by your device policy).

### 2. Pair Devices First
- On both phones, open **Android Settings -> Bluetooth** and pair the Host phone and Companion phone together before opening the app.

### 3. Host Phone Setup (Primary SIM Phone)
Open **PhoneLink Companion**, select **Host Mode**, and complete the one-tap setup cards:
1. **Notification Access (Android 13+ Restricted Settings)**:
   - Tap **Enable** next to *Notification Mirroring & Reply*.
   - On Android 13+, if **PhoneLink Notification Mirror** is grayed out with *"Restricted setting"*: tap **Open App Info** in the warning card (or go to **Settings -> Apps -> PhoneLink Companion**), tap the **3-dot menu** in the top-right corner, and select **Allow restricted settings**. Then return and enable Notification Access.
2. **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)**:
   - Tap **Enable Overlay** so Android 10+ / Vivo / ColorOS allows outgoing calls to launch while Host Mode is running in the background.
3. **OEM Battery Optimization & Autostart**:
   - Tap **Bypass** to grant `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
   - On **Vivo (FuntouchOS), Oppo (ColorOS), Xiaomi (MIUI/HyperOS), and Samsung**, also enable **Autostart / Background running** and lock the app in Recents so the OS does not kill the foreground service.
4. **Runtime Permissions**:
   - Grant **Contacts**, **Microphone**, **Calls & SMS**, and **Bluetooth** permissions when prompted.

### 4. Companion Phone Setup (Secondary Device)
1. Open **PhoneLink Companion** and select **Companion Mode**.
2. Grant **Bluetooth** and **Microphone** permissions, and tap **Enable** on the *Display over other apps* banner so incoming calls wake the lock screen.
3. Open the **Connect** tab, select your paired Host phone from the list, and wait for the green **Connected** status.

---

## Building from Source

### Prerequisites
- **JDK 17** (or compatible JDK configured in `JAVA_HOME`)
- **Android SDK** (API 34 `compileSdk = 34`, `minSdk = 26`, `targetSdk = 34`)

### Build Debug APK
1. Clone the repository:
   ```bash
   git clone https://github.com/<your-username>/PhoneLinkCompanion.git
   cd PhoneLinkCompanion
   ```
2. Create a `local.properties` file in the project root pointing to your Android SDK (or open the project once in Android Studio):
   ```properties
   sdk.dir=/path/to/your/android-sdk
   ```
3. Build the debug APK using the included Gradle wrapper:
   - **macOS / Linux**:
     ```bash
     ./gradlew assembleDebug
     ```
   - **Windows**:
     ```bat
     gradlew.bat assembleDebug
     ```
4. The compiled APK will be generated at:
   ```
   app/build/outputs/apk/debug/app-debug.apk
   ```
