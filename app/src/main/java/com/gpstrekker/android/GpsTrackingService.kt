package com.gpstrekker.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GpsTrackingService : Service() {
    companion object {
        const val ACTION_LOCATION = "com.gpstrekker.android.LOCATION"
        var isRunning = false
    }

    private val prefs by lazy { getSharedPreferences("gps_tracker", Context.MODE_PRIVATE) }
    private val trackFile by lazy { File(filesDir, "track.csv") }
    private val fusedLocationClient by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var callback: LocationCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        AlarmScheduler.scheduleMidnightAlarm(this)
        if (!prefs.contains("track_date")) {
            prefs.edit().putString("track_date", todayString()).apply()
        }
        startForegroundNotification()
        requestLocationUpdates()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        requestLocationUpdates()
        return START_STICKY
    }

    override fun onDestroy() {
        callback?.let { fusedLocationClient.removeLocationUpdates(it) }
        isRunning = false
        super.onDestroy()
    }

    private fun requestLocationUpdates() {
        callback?.let { fusedLocationClient.removeLocationUpdates(it) }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return
        }

        val seconds = prefs.getInt("interval_seconds", 5)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, seconds * 1000L)
            .setMinUpdateIntervalMillis(seconds * 1000L)
            .build()

        val newCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val timestamp = System.currentTimeMillis()
                trackFile.appendText(
                    "$timestamp,${location.latitude},${location.longitude}," +
                        "${location.accuracy},${location.altitude}\n"
                )
                val count = prefs.getInt("point_count", 0) + 1
                prefs.edit().putInt("point_count", count).apply()

                sendBroadcast(Intent(ACTION_LOCATION).apply {
                    setPackage(packageName)
                    putExtra("latitude", location.latitude)
                    putExtra("longitude", location.longitude)
                    putExtra("accuracy", location.accuracy)
                    putExtra("count", count)
                })
            }
        }
        callback = newCallback
        fusedLocationClient.requestLocationUpdates(request, newCallback, Looper.getMainLooper())
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                "gps_tracking",
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundNotification() {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, "gps_tracking")
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                1001,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(1001, notification)
        }
    }

    private fun todayString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
