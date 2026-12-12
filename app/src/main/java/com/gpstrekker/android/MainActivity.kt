package com.gpstrekker.android

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var coordinatesText: TextView
    private lateinit var pointCountText: TextView
    private lateinit var startButton: Button
    private lateinit var intervalSpinner: Spinner

    private val prefs by lazy { getSharedPreferences("gps_tracker", Context.MODE_PRIVATE) }
    private val intervals = listOf(5, 10, 30, 60, 300, 600)

    private val locationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val latitude = intent.getDoubleExtra("latitude", 0.0)
            val longitude = intent.getDoubleExtra("longitude", 0.0)
            val accuracy = intent.getFloatExtra("accuracy", 0f)
            val count = intent.getIntExtra("count", 0)
            coordinatesText.text = getString(R.string.coordinates_format, latitude, longitude, accuracy)
            pointCountText.text = getString(R.string.point_count_format, count)
        }
    }

    private val locationPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val granted = permissions.values.any { it }
            if (granted) {
                startTracking()
            } else {
                statusText.text = getString(R.string.permission_required)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status_text)
        coordinatesText = findViewById(R.id.coordinates_text)
        pointCountText = findViewById(R.id.point_count_text)
        startButton = findViewById(R.id.start_button)
        intervalSpinner = findViewById(R.id.interval_spinner)

        val selectedSeconds = prefs.getInt("interval_seconds", 5)
        intervalSpinner.setSelection(intervals.indexOf(selectedSeconds).coerceAtLeast(0))
        intervalSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                prefs.edit().putInt("interval_seconds", intervals[position]).apply()
                if (GpsTrackingService.isRunning) {
                    startTrackingService()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        startButton.setOnClickListener {
            if (GpsTrackingService.isRunning) stopTracking() else requestLocationPermission()
        }
        findViewById<Button>(R.id.export_button).setOnClickListener {
            val date = prefs.getString("track_date", todayString()) ?: todayString()
            val success = KmzExporter.export(this, date)
            Toast.makeText(
                this,
                if (success) R.string.export_success else R.string.export_empty,
                Toast.LENGTH_LONG
            ).show()
        }

        updateRunningUi(GpsTrackingService.isRunning)
        val count = prefs.getInt("point_count", 0)
        pointCountText.text = getString(R.string.point_count_format, count)
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(GpsTrackingService.ACTION_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(locationReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(locationReceiver, filter)
        }
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(locationReceiver)
    }

    private fun requestLocationPermission() {
        val fineGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        if (!fineGranted) {
            val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS
                )
            } else {
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            }
            locationPermissionRequest.launch(permissions)
        } else if (!notificationsGranted) {
            locationPermissionRequest.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            startTracking()
        }
    }

    private fun startTracking() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            statusText.text = getString(R.string.permission_required)
            return
        }
        startTrackingService()
    }

    private fun startTrackingService() {
        val intent = Intent(this, GpsTrackingService::class.java)
        ContextCompat.startForegroundService(this, intent)
        updateRunningUi(true)
    }

    private fun stopTracking() {
        stopService(Intent(this, GpsTrackingService::class.java))
        GpsTrackingService.isRunning = false
        updateRunningUi(false)
    }

    private fun updateRunningUi(running: Boolean) {
        statusText.text = getString(if (running) R.string.tracking else R.string.tracking_stopped)
        startButton.text = getString(if (running) R.string.stop_tracking else R.string.start_tracking)
        intervalSpinner.isEnabled = true
    }

    private fun todayString(): String = java.text.SimpleDateFormat(
        "yyyy-MM-dd",
        java.util.Locale.US
    ).format(java.util.Date())
}
