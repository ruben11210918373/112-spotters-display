package com.spotters.display

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var bleController: IpixelBleController
    private lateinit var statusText: TextView

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bleController = IpixelBleController(applicationContext)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }

        val title = TextView(this).apply {
            text = "112 Spotters Display"
            textSize = 24f
        }

        statusText = TextView(this).apply {
            textSize = 15f
            setPadding(0, 24, 0, 32)
        }

        val btnPermissions = Button(this).apply {
            text = "Vraag BLE- & meldingsrechten"
            setOnClickListener { requestNeededPermissions() }
        }

        val btnListenerSettings = Button(this).apply {
            text = "Open meldingstoegang (P2000)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        val btnTestDisplay = Button(this).apply {
            text = "Test bord (Kaatsheuvel)"
            setOnClickListener {
                bleController.sendText("Kaatsheuvel: Test 112")
                statusText.text = "Testmelding verzonden naar ${IpixelBleController.TARGET_MAC}"
            }
        }

        root.addView(title)
        root.addView(statusText)
        root.addView(btnPermissions)
        root.addView(btnListenerSettings)
        root.addView(btnTestDisplay)

        setContentView(root)
        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        } else {
            updateStatus()
        }
    }

    private fun updateStatus() {
        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = manager.adapter
        val btState = if (adapter?.isEnabled == true) "aan" else "uit"

        val bleOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val enabledListeners = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        val listenerOk = enabledListeners.contains(packageName)

        statusText.text = """
            Doelbord: ${IpixelBleController.TARGET_MAC}
            Bluetooth: $btState
            BLE-rechten: ${if (bleOk) "OK" else "ontbreken"}
            Meldingstoegang: ${if (listenerOk) "actief" else "niet actief"}
            Filter: Kaatsheuvel, Sprang-Capelle, Waalwijk, De Moer
        """.trimIndent()
    }

    override fun onDestroy() {
        bleController.close()
        super.onDestroy()
    }
}
