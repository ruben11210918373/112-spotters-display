package com.spotters112.display

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

class IpixelBleController(
    private val context: Context,
    private val macAddress: String = BuildConfig.IPIXEL_MAC
) {
    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("000000fa-0000-1000-8000-00805f9b34fb")
        val WRITE_CHAR_UUID: UUID = UUID.fromString("0000fa02-0000-1000-8000-00805f9b34fb")
        val NOTIFY_CHAR_UUID: UUID = UUID.fromString("0000fa03-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private const val CHUNK_SIZE = 180
        private const val DEFAULT_SCROLL_SPEED = 0x35
        private val COLOR_AMBER = byteArrayOf(0xFF.toByte(), 0xA0.toByte(), 0x00)
        private val COLOR_WHITE = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val packetQueue = ConcurrentLinkedQueue<ByteArray>()

    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var isConnected = false
    private var isWriting = false

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                isConnected = true
                g.requestMtu(247)
                g.discoverServices()
            } else {
                cleanupGatt()
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return

            val service = g.getService(SERVICE_UUID) ?: return
            writeCharacteristic = service.getCharacteristic(WRITE_CHAR_UUID)

            val notifyChar = service.getCharacteristic(NOTIFY_CHAR_UUID)
            val cccd = notifyChar?.getDescriptor(CCCD_UUID)
            if (notifyChar != null && cccd != null) {
                g.setCharacteristicNotification(notifyChar, true)
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            } else {
                flushQueue()
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            flushQueue()
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            isWriting = false
            mainHandler.post { flushQueue() }
        }
    }

    @SuppressLint("MissingPermission")
    fun ensureConnected() {
        if (!isConnected || gatt == null) {
            connect()
        }
    }

    @SuppressLint("MissingPermission")
    fun showScrollingAlert(
        message: String,
        speed: Int = DEFAULT_SCROLL_SPEED,
        rgb: ByteArray = COLOR_AMBER
    ) {
        val cleaned = message
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .plus("   ")

        val frames = buildScrollingTextFrames(
            text = cleaned,
            speed = speed.coerceIn(0x01, 0x7F),
            rgb = rgb
        )
        enqueueAndSend(frames)
    }

    @SuppressLint("MissingPermission")
    fun showScrollingAlert(
        data: ByteArray,
        speed: Int = DEFAULT_SCROLL_SPEED
    ) {
        val text = data.toString(StandardCharsets.UTF_8)
        showScrollingAlert(text, speed = speed)
    }

    @SuppressLint("MissingPermission")
    fun showClock() {
        showClock(COLOR_WHITE)
    }

    @SuppressLint("MissingPermission")
    fun showClock(rgb: ByteArray) {
        val now = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val frames = buildClockFrames(now, rgb)
        enqueueAndSend(frames)
    }

    @SuppressLint("MissingPermission")
    fun showClockText(timeText: String, rgb: ByteArray = COLOR_WHITE) {
        val frames = buildClockFrames(timeText, rgb)
        enqueueAndSend(frames)
    }

    @SuppressLint("MissingPermission")
    fun showClock(value: Any?) {
        when (value) {
            null -> showClock()
            is ByteArray -> showClockText(value.toString(StandardCharsets.UTF_8))
            is String -> showClockText(value)
            else -> showClock()
        }
    }

    @SuppressLint("MissingPermission")
    fun close() {
        packetQueue.clear()
        mainHandler.removeCallbacksAndMessages(null)
        cleanupGatt()
    }

    private fun enqueueAndSend(frames: List<ByteArray>) {
        frames.forEach { frame ->
            var offset = 0
            while (offset < frame.size) {
                val end = minOf(offset + CHUNK_SIZE, frame.size)
                packetQueue.add(frame.copyOfRange(offset, end))
                offset = end
            }
        }

        if (isConnected && writeCharacteristic != null) {
            flushQueue()
        } else {
            connect()
        }
    }

    @SuppressLint("MissingPermission")
    private fun connect() {
        if (gatt != null) return
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
        val adapter: BluetoothAdapter = manager.adapter ?: return
        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(macAddress)
        } catch (_: IllegalArgumentException) {
            return
        }
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    private fun flushQueue() {
        if (isWriting) return
        val g = gatt ?: return
        val charac = writeCharacteristic ?: return
        val next = packetQueue.poll() ?: return

        isWriting = true
        @Suppress("DEPRECATION")
        charac.value = next
        charac.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        @Suppress("DEPRECATION")
        val started = g.writeCharacteristic(charac)
        if (!started) {
            isWriting = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun cleanupGatt() {
        isConnected = false
        isWriting = false
        writeCharacteristic = null
        gatt?.close()
        gatt = null
    }

    private fun buildScrollingTextFrames(text: String, speed: Int, rgb: ByteArray): List<ByteArray> {
        val textBytes = text.toByteArray(StandardCharsets.UTF_8)
        val payload = ByteBuffer.allocate(16 + textBytes.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort((textBytes.size + 12).toShort())
            .put(byteArrayOf(0x00, 0x00))
            .put(0x00)
            .put(speed.toByte())
            .put(0x01)
            .put(0x01)
            .put(rgb.getOrElse(0) { 0xFF.toByte() })
            .put(rgb.getOrElse(1) { 0xA0.toByte() })
            .put(rgb.getOrElse(2) { 0x00 })
            .put(textBytes)
            .array()

        val length = payload.size + 4
        val frame = ByteBuffer.allocate(length)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort(length.toShort())
            .put(byteArrayOf(0x05, 0x00))
            .put(payload)
            .array()

        return listOf(frame)
    }

    private fun buildClockFrames(timeText: String, rgb: ByteArray): List<ByteArray> {
        val timeBytes = timeText.toByteArray(StandardCharsets.ASCII)
        val frame = ByteBuffer.allocate(10 + timeBytes.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putShort((10 + timeBytes.size).toShort())
            .put(byteArrayOf(0x06, 0x00))
            .put(0x01)
            .put(rgb.getOrElse(0) { 0xFF.toByte() })
            .put(rgb.getOrElse(1) { 0xFF.toByte() })
            .put(rgb.getOrElse(2) { 0xFF.toByte() })
            .put(timeBytes)
            .array()

        return listOf(frame)
    }
}
