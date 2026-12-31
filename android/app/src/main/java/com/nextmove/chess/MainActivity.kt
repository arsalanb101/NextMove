package com.nextmove.chess

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
class MainActivity : ComponentActivity() {

    private var status by mutableStateOf("Disconnected")
    private var received by mutableStateOf("-")
    private var pressCount by mutableStateOf(0)
    private var connected by mutableStateOf(false)
    private var connecting by mutableStateOf(false)
    private var sending by mutableStateOf(false)

    private val bluetoothWriteMutex = Mutex()

    private var socket: BluetoothSocket? = null

    private val sppUUID = UUID.fromString(
        "00001101-0000-1000-8000-00805F9B34FB"
    )

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) connectESP32()
            else status = "Permission denied"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {

                var showLichess by remember { mutableStateOf(false) }
                var showSimulator by remember {
                    mutableStateOf(false)
                }

                if (showSimulator) {

                    PhysicalBoardSimulator(
                        onBack = { showSimulator = false },
                        hardwareConnected = connected,
                        hardwarePressCount = pressCount,
                        hardwareLastButton = received,
                        onLcdMessage = { line1, line2 ->
                            sendLcdMessage(line1, line2)
                        }
                    )

                } else if (showLichess) {
                    LichessScreen(
                        onBack = { showLichess = false },
                        hardwareConnected = connected,
                        hardwarePressCount = pressCount,
                        hardwareLastButton = received,
                        onLcdMessage = { line1, line2 ->
                            sendLcdMessage(line1, line2)
                        }
                    )
                } else Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {

                    Text(
                        "NextMove",
                        style = MaterialTheme.typography.headlineLarge
                    )

                    Text("Status: $status")

                    Button(
                        onClick = { connectESP32() },
                        enabled = !connected && !connecting
                    ) {
                        Text("Connect ESP32")
                    }

                    OutlinedButton(
                        onClick = { disconnect() },
                        enabled = connected || connecting
                    ) {
                        Text("Disconnect")
                    }

                    OutlinedButton(onClick = { showLichess = true }) {
                        Text("Open Lichess")
                    }

                    Button(
                        onClick = {
                            showSimulator = true
                        }
                    ) {
                        Text("Physical Board Simulator")
                    }

                    HorizontalDivider()

                    Text("Last button received: $received")
                    Text("Total received: $pressCount")

                    HorizontalDivider()

                    Text("LED Controls")

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (command in '1'..'3') {
                            Button(
                                onClick = { sendCommand(command) },
                                enabled = connected && !sending
                            ) {
                                Text("LED $command")
                            }
                        }
                    }

                    Button(
                        enabled = connected && !sending,
                        onClick = {
                            sendLcdMessage(
                                "HELLO FROM PHONE",
                                "NextMove works!"
                            )
                        }
                    ) {
                        Text("Test LCD")
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectESP32() {

        if (connecting || connected) return

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(
                Manifest.permission.BLUETOOTH_CONNECT
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(
                Manifest.permission.BLUETOOTH_CONNECT
            )
            return
        }

        val manager = getSystemService(BluetoothManager::class.java)
        val adapter = manager?.adapter

        if (adapter == null || !adapter.isEnabled) {
            status = "Bluetooth unavailable"
            return
        }

        val esp32 = adapter.bondedDevices.firstOrNull {
            it.name == "ESP32-Buttons"
        }

        if (esp32 == null) {
            status = "ESP32 not found"
            return
        }

        val currentSocket = try {
            esp32.createRfcommSocketToServiceRecord(sppUUID)
        } catch (e: Exception) {
            status = "Socket error: ${e.message}"
            return
        }

        socket = currentSocket
        connecting = true
        status = "Connecting..."

        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    currentSocket.connect()
                }

                if (socket !== currentSocket) return@launch

                connecting = false
                connected = true
                status = "Connected!"

                // Continuously listen for incoming bytes.
                while (true) {
                    val data = withContext(Dispatchers.IO) {
                        currentSocket.inputStream.read()
                    }

                    if (data == -1) {
                        throw IOException("Connection closed")
                    }

                    if (socket !== currentSocket) break

                    val character = data.toChar()

                    if (character in '1'..'3') {
                        received = character.toString()
                        pressCount++
                    }
                }

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (socket === currentSocket) {
                    status = "Connection error: ${e.message}"
                }
            } finally {
                runCatching { currentSocket.close() }

                if (socket === currentSocket) {
                    socket = null
                    connected = false
                    connecting = false
                    sending = false
                }
            }
        }
    }

    private fun sendCommand(command: Char) {
        sendRaw(command.toString())
    }

    private fun sendLcdMessage(line1: String, line2: String) {

        fun clean(text: String): String {
            return text.map {
                if (it in ' '..'~' &&
                    it != '@' &&
                    it != '|'
                ) it else ' '
            }.joinToString("").take(16)
        }

        val message = "@${clean(line1)}|${clean(line2)}\n"

        sendRaw(message)
    }

    private fun sendRaw(message: String) {
        val currentSocket = socket ?: return

        lifecycleScope.launch {
            bluetoothWriteMutex.withLock {

                if (socket !== currentSocket || !connected) {
                    return@withLock
                }

                sending = true

                try {
                    withContext(Dispatchers.IO) {
                        currentSocket.outputStream.write(
                            message.toByteArray(Charsets.US_ASCII)
                        )
                        currentSocket.outputStream.flush()
                    }

                } catch (e: CancellationException) {
                    throw e

                } catch (e: Exception) {
                    status = "Bluetooth error: ${e.message}"

                } finally {
                    sending = false
                }
            }
        }
    }

    private fun disconnect() {
        val oldSocket = socket
        socket = null
        connected = false
        connecting = false
        sending = false
        status = "Disconnected"

        runCatching { oldSocket?.close() }
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }
}