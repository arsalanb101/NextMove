package com.nextmove.chess

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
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

class MainActivity : ComponentActivity() {

    private var status by mutableStateOf("Not checked")

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                findESP32()
            } else {
                status = "Bluetooth permission denied"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                Column(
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

                    Text(status)

                    Button(onClick = { findESP32() }) {
                        Text("Find ESP32")
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun findESP32() {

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
            status = "Bluetooth unavailable or disabled"
            return
        }

        val esp32 = adapter.bondedDevices.firstOrNull {
            it.name == "ESP32-Buttons"
        }

        status = if (esp32 != null) {
            "ESP32 found!\nAddress: ${esp32.address}"
        } else {
            "ESP32 not found among paired devices"
        }
    }
}