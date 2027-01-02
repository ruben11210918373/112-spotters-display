package com.spotters112.display

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.nio.charset.StandardCharsets
import java.util.UUID

class IpixelBleController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var isReady = false
    private val pendingPayloads = ArrayDeque<ByteArray>()

    private val serviceUuid = UUID.fromString(BuildConfig.IPIXEL_SERVICE_UUID)
    private val writeUuid = UUID.fromString(BuildConfig.IPIXEL_WRITE_UUID)
    private val notifyUuid = UUID.fromString(BuildConfig.IPIXEL_NOTIFY_UUID)
    private val cccdUuid = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    @SuppressLint("MissingPermission")
    fun ensureConnected() {
        if (gatt != null) return

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter = manager.adapter ?: return
        val device = adapter.getRemoteDevice(BuildConfig.IPIXEL_MAC)

        gatt = device.connectGatt(context, true, gattCallback)
    }

    @SuppressLint("MissingPermission")
    fun showScrollingAlert(message: String, speed: Byte = 0x50) {
        val textBytes = message.take(120).toByteArray(StandardCharsets.UTF_8)
        val length = textBytes.size

        // iPixel-stijl tekstpakket voor scrollen naar links (96x16 bord).
        // Mocht jouw firmware een andere header verwachten, passen we alleen deze opbouw aan.
        val header = byteArrayOf(
            0x05, 0x00, 0x00, 0x00,
            0x00, // opties / scroll-links vlag
            speed,
            0x01, // richting: links
            0xFF.toByte(), 0xFF.toByte(), 0x00, // kleur (geel/wit-achtig)
            ((length ushr 8) and 0xFF).toByte(),
            (length and 0xFF).toByte()
        )
        enqueuePayload(header + textBytes)
    }

    @SuppressLint("MissingPermission")
    fun showClock(hhmm: String) {
        val digits = hhmm.filter { it.isDigit() }.padStart(4, '0').take(4)
        val hour = digits.substring(0, 2).toIntOrNull() ?: 0
        val minute = digits.substring(2, 4).toIntOrNull() ?: 0

        // Klok-commando op 0xFA02; valt terug op tekstweergave als firmware dit negeert.
        val clockPayload = byteArrayOf(
            0x06, 0x01, 0x01,
            hour.toByte(), minute.toByte(), 0x00,
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()
        )
        enqueuePayload(clockPayload)
    }

    private fun enqueuePayload(payload: ByteArray) {
        ensureConnected()
        synchronized(pendingPayloads) {
            pendingPayloads.addLast(payload)
        }
        flushQueue()
    }

    @SuppressLint("MissingPermission")
    private fun flushQueue() {
        mainHandler.post {
            val characteristic = writeCharacteristic
            val currentGatt = gatt
            if (!isReady || characteristic == null || currentGatt == null) return@post

            val next = synchronized(pendingPayloads) {
                if (pendingPayloads.isEmpty()) null else pendingPayloads.removeFirst()
            } ?: return@post

            val chunkSize = 20
            var offset = 0
            while (offset < next.size) {
                val end = minOf(offset + chunkSize, next.size)
                val chunk = next.copyOfRange(offset, end)
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                characteristic.value = chunk
                currentGatt.writeCharacteristic(characteristic)
                offset = end
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                isReady = false
                writeCharacteristic = null
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(serviceUuid) ?: return
            writeCharacteristic = service.getCharacteristic(writeUuid)

            val notifyChar = service.getCharacteristic(notifyUuid)
            if (notifyChar != null) {
                gatt.setCharacteristicNotification(notifyChar, true)
                val descriptor = notifyChar.getDescriptor(cccdUuid)
                if (descriptor != null) {
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    gatt.writeDescriptor(descriptor)
                }
            }

            isReady = writeCharacteristic != null
            flushQueue()
        }
    }

    @SuppressLint("MissingPermission")
    fun close() {
        isReady = false
        writeCharacteristic = null
        gatt?.close()
        gatt = null
    }
}
