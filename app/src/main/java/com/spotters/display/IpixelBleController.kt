package com.spotters.display

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import java.nio.charset.Charset
import java.util.UUID

class IpixelBleController(private val context: Context) {

    companion object {
        const val TARGET_MAC = "C3:F3:AC:D2:F5:EE"
        val SERVICE_UUID: UUID = UUID.fromString("000000fa-0000-1000-8000-00805f9b34fb")
        val WRITE_CHAR_UUID: UUID = UUID.fromString("0000fa02-0000-1000-8000-00805f9b34fb")
        val NOTIFY_CHAR_UUID: UUID = UUID.fromString("0000fa03-0000-1000-8000-00805f9b34fb")
    }

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var pendingMessages = ArrayDeque<String>()

    @SuppressLint("MissingPermission")
    fun sendText(message: String) {
        val clean = message.trim()
        if (clean.isEmpty()) return

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = manager.adapter
        if (adapter == null || !adapter.isEnabled) return

        val device: BluetoothDevice = adapter.getRemoteDevice(TARGET_MAC)
        pendingMessages.addLast(clean)

        if (gatt == null) {
            gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } else if (writeChar != null) {
            flushQueue()
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                writeChar = null
                gatt.close()
                if (this@IpixelBleController.gatt === gatt) {
                    this@IpixelBleController.gatt = null
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val service = gatt.getService(SERVICE_UUID) ?: return
            writeChar = service.getCharacteristic(WRITE_CHAR_UUID)
            flushQueue()
        }
    }

    @SuppressLint("MissingPermission")
    private fun flushQueue() {
        val gattInstance = gatt ?: return
        val charInstance = writeChar ?: return

        while (pendingMessages.isNotEmpty()) {
            val text = pendingMessages.removeFirst()
            val payload = buildTextPacket(text)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gattInstance.writeCharacteristic(
                    charInstance,
                    payload,
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                )
            } else {
                @Suppress("DEPRECATION")
                charInstance.value = payload
                @Suppress("DEPRECATION")
                charInstance.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                @Suppress("DEPRECATION")
                gattInstance.writeCharacteristic(charInstance)
            }
        }
    }

    private fun buildTextPacket(text: String): ByteArray {
        val bytes = text.take(40).toByteArray(Charset.forName("UTF-8"))
        val header = byteArrayOf(
            0x05, 0x00, 0x00, 0x00,
            0x01, 0x00, 0x00, 0x00,
            bytes.size.toByte(), 0x00
        )
        return header + bytes
    }

    @SuppressLint("MissingPermission")
    fun close() {
        gatt?.close()
        gatt = null
        writeChar = null
    }
}
