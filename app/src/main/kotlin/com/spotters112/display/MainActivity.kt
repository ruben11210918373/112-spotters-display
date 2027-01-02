package com.spotters112.display

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        DisplaySchedulerService.showClockNow(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val statusText = TextView(this).apply {
            text = "112 Spotters Display\nBord: ${BuildConfig.IPIXEL_MAC}\nFilter: Kaatsheuvel, Sprang-Capelle, Waalwijk, De Moer + straatnaam"
            textSize = 15f
        }

        val btnPermissions = Button(this).apply {
            text = "Rechten & klok starten"
            setOnClickListener { requestNeededPermissions() }
        }

        val btnListenerSettings = Button(this).apply {
            text = "Open Meldingsluisteraar-instellingen"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        val btnTestAlert = Button(this).apply {
            text = "Testmelding (60s scroll)"
            setOnClickListener {
                DisplaySchedulerService.dispatchAlert(
                    this@MainActivity,
                    "P2000 Kaatsheuvel Hoofdstraat 12 testmelding"
                )
            }
        }

        val btnClock = Button(this).apply {
            text = "Terug naar klok"
            setOnClickListener {
                DisplaySchedulerService.showClockNow(this@MainActivity)
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            addView(statusText)
            addView(btnPermissions)
            addView(btnListenerSettings)
            addView(btnTestAlert)
            addView(btnClock)
        }

        setContentView(root)
        requestNeededPermissions()
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_SCAN
            perms += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            perms += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}
