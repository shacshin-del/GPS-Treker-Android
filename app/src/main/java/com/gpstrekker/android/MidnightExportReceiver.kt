package com.gpstrekker.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MidnightExportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("gps_tracker", Context.MODE_PRIVATE)
        val date = prefs.getString("track_date", todayString()) ?: todayString()
        KmzExporter.export(context, date)

        File(context.filesDir, "track.csv").delete()
        prefs.edit()
            .putInt("point_count", 0)
            .putString("track_date", todayString())
            .apply()

        AlarmScheduler.scheduleMidnightAlarm(context)
    }

    private fun todayString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
