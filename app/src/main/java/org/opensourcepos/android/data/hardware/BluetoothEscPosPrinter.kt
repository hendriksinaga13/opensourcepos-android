package org.opensourcepos.android.data.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

data class PairedBluetoothDevice(
    val name: String,
    val address: String
)

/**
 * Driver langsung printer thermal Bluetooth via RFCOMM SPP (Serial Port Profile).
 */
class BluetoothEscPosPrinter(private val context: Context) {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private fun getAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): Result<List<PairedBluetoothDevice>> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("Izin BLUETOOTH_CONNECT belum diberikan"))
        }
        val adapter = getAdapter()
            ?: return Result.failure(IllegalStateException("Perangkat tidak mendukung Bluetooth"))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth belum diaktifkan"))
        }
        val devices = adapter.bondedDevices
            ?.map { PairedBluetoothDevice(name = it.name ?: it.address, address = it.address) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
        return Result.success(devices)
    }

    @SuppressLint("MissingPermission")
    suspend fun printBytes(macAddress: String, data: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        if (macAddress.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Printer Bluetooth belum dipilih"))
        }
        if (!hasConnectPermission()) {
            return@withContext Result.failure(SecurityException("Izin BLUETOOTH_CONNECT belum diberikan"))
        }
        val adapter = getAdapter()
            ?: return@withContext Result.failure(IllegalStateException("Perangkat tidak mendukung Bluetooth"))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("Bluetooth belum diaktifkan"))
        }

        runCatching {
            val device = adapter.getRemoteDevice(macAddress)
            val socket = device.createRfcommSocketToServiceRecord(sppUuid)
            try {
                if (adapter.isDiscovering) {
                    adapter.cancelDiscovery()
                }
                socket.connect()
                socket.outputStream.use { out ->
                    out.write(data)
                    out.flush()
                }
            } finally {
                try {
                    socket.close()
                } catch (_: IOException) {
                    // ignore close errors
                }
            }
        }
    }
}
