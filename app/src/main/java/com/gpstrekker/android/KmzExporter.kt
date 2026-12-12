package com.gpstrekker.android

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object KmzExporter {
    fun export(context: Context, date: String): Boolean {
        val trackFile = File(context.filesDir, "track.csv")
        if (!trackFile.exists() || trackFile.length() == 0L) return false

        val points = trackFile.readLines().mapNotNull { line ->
            val fields = line.split(',')
            if (fields.size >= 5) fields else null
        }
        if (points.isEmpty()) return false

        val kml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>")
            append("<name>GPS track $date</name>")
            append("<Placemark><name>GPS track</name><LineString><tessellate>1</tessellate><coordinates>")
            points.forEach { fields ->
                append(fields[2]).append(',').append(fields[1])
                append(',').append(fields[4]).append(' ')
            }
            append("</coordinates></LineString></Placemark>")
            points.forEachIndexed { index, fields ->
                append("<Placemark><name>Point ${index + 1}</name>")
                append("<Point><coordinates>")
                append(fields[2]).append(',').append(fields[1]).append(',').append(fields[4])
                append("</coordinates></Point></Placemark>")
            }
            append("</Document></kml>")
        }

        val kmzBytes = ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("doc.kml"))
                zip.write(kml.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
            output.toByteArray()
        }

        val fileName = "GPS-track-$date.kmz"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.google-earth.kmz")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GPS-Treker")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return false
            context.contentResolver.openOutputStream(uri)?.use { it.write(kmzBytes) } ?: return false
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            true
        } else {
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val folder = File(downloads, "GPS-Treker")
            if (!folder.exists() && !folder.mkdirs()) return false
            FileOutputStream(File(folder, fileName)).use { it.write(kmzBytes) }
            true
        }
    }
}
