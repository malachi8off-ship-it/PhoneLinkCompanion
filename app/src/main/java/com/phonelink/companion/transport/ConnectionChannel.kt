package com.phonelink.companion.transport

import android.util.Log
import com.phonelink.companion.data.model.CompanionMessage
import com.phonelink.companion.data.model.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * Encapsulates an active bidirectional connection channel over either TCP or Bluetooth RFCOMM.
 * Reads line-delimited framed messages and safely dispatches outgoing messages.
 * Guarantees that socket write/read errors or packet collisions NEVER crash the application.
 */
class ConnectionChannel(
    private val inputStream: InputStream,
    private val outputStream: OutputStream,
    val transportType: TransportType,
    val peerDescription: String,
    private val underlyingCloseable: Closeable,
    private val onMessageReceived: (CompanionMessage) -> Unit,
    private val onDisconnected: (String) -> Unit
) {
    private val tag = "ConnectionChannel"
    private val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
    private val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8))
    private val sendLock = Any()

    @Volatile
    private var isClosed = false
    private var listenJob: Job? = null

    fun startListening(scope: CoroutineScope) {
        listenJob = scope.launch(Dispatchers.IO) {
            Log.d(tag, "Channel listening started for $peerDescription on $transportType")
            try {
                while (isActive && !isClosed) {
                    val line = try {
                        reader.readLine()
                    } catch (e: Exception) {
                        if (!isClosed) {
                            Log.w(tag, "Safe catch: socket read error on $transportType: ${e.message}")
                        }
                        null
                    }

                    if (line == null) {
                        Log.d(tag, "End of stream or socket broken on $transportType")
                        break
                    }

                    try {
                        val message = MessageFraming.deserialize(line, transportType)
                        if (message != null) {
                            withContext(Dispatchers.Main) {
                                try {
                                    onMessageReceived(message)
                                } catch (e: Exception) {
                                    Log.e(tag, "Error handling received message in callback: ${e.message}", e)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(tag, "Skipping malformed or collided line: ${e.message}")
                    }
                }
            } catch (e: Throwable) {
                if (!isClosed) {
                    Log.w(tag, "Listening loop terminated safely on $transportType: ${e.message}")
                }
            } finally {
                close("Stream closed or interrupted")
            }
        }
    }

    fun sendMessage(message: CompanionMessage): Boolean {
        if (isClosed) return false
        return synchronized(sendLock) {
            try {
                val wireData = MessageFraming.serialize(message)
                writer.write(wireData)
                writer.flush()
                true
            } catch (e: Throwable) {
                Log.e(tag, "Safe catch: Send failed on $transportType: ${e.message}")
                close("Failed to send message: ${e.message}")
                false
            }
        }
    }

    fun close(reason: String = "Normal closure") {
        if (isClosed) return
        isClosed = true
        Log.d(tag, "Closing connection ($peerDescription): $reason")
        try {
            listenJob?.cancel()
        } catch (_: Exception) {}

        try {
            reader.close()
        } catch (_: Exception) {}

        try {
            writer.close()
        } catch (_: Exception) {}

        try {
            underlyingCloseable.close()
        } catch (_: Exception) {}

        try {
            onDisconnected(reason)
        } catch (e: Exception) {
            Log.e(tag, "Error invoking onDisconnected callback: ${e.message}")
        }
    }
}
