package org.lineageos.pcdiagnostics

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import java.time.LocalDateTime
import kotlin.concurrent.thread
import org.lineageos.pcdiagnostics.core.LogBundle

/**
 * Saves the logs zip into Download without looking at the screen (#540): for a person who relies on a screen reader
 * whose speech stopped. A short beep when it starts, a rising double beep when the zip is saved, a low buzz when it
 * failed; the notification then names the file. The privacy filter is on, as on the logs page by default.
 */
class LogSaveService : Service() {
    @Volatile private var isSaving = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.logs_shortcut_saving)), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (isSaving) return START_NOT_STICKY
        isSaving = true
        playTone(ToneGenerator.TONE_PROP_BEEP)
        thread(name = "pcdiagnostics-save-logs") { finish(runCatching { save() }.onFailure { Log.w(TAG, "Could not save the logs", it) }.getOrNull()) }
        return START_NOT_STICKY
    }

    /** A new file in Download (MediaStore), pending until the zip is complete. */
    private fun save(): String {
        val name = LogBundle.buildFileName(LocalDateTime.now())
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, ZIP_TYPE)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore refused $name")
        try {
            contentResolver.openOutputStream(uri, "w")!!.use { writeLogZip(LogsReader(this), it, hidePersonal = true) { } }
        } catch (error: Exception) {
            contentResolver.delete(uri, null, null)
            throw error
        }
        publish(uri)
        return name
    }

    private fun publish(uri: Uri) {
        contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    }

    /** name: the saved file, or null when the save failed. */
    private fun finish(name: String?) {
        val result = RESULTS.getValue(name != null)
        playTone(result.tone)
        stopForeground(STOP_FOREGROUND_DETACH)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(getString(result.text, name.orEmpty())))
        isSaving = false
        stopSelf()
    }

    /** On the accessibility stream: what the screen reader's own sounds use, and media's volume without one. */
    private fun playTone(tone: Int) {
        runCatching {
            val generator = ToneGenerator(AudioManager.STREAM_ACCESSIBILITY, ToneGenerator.MAX_VOLUME)
            generator.startTone(tone, TONE_MS)
            Thread.sleep(TONE_MS + TONE_GAP_MS)
            generator.release()
        }.onFailure { Log.w(TAG, "Could not play the tone", it) }
    }

    private fun buildNotification(text: String): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(getString(R.string.logs_shortcut_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
            .build()

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL, getString(R.string.logs_shortcut_channel), NotificationManager.IMPORTANCE_DEFAULT)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private class Result(val tone: Int, val text: Int)

    private companion object {
        const val TAG = "PcDiagnosticsLogs"
        const val CHANNEL = "save_logs"
        const val NOTIFICATION_ID = 540
        const val ZIP_TYPE = "application/zip"
        const val TONE_MS = 600
        const val TONE_GAP_MS = 100L
        val RESULTS = mapOf(
            true to Result(ToneGenerator.TONE_PROP_ACK, R.string.logs_shortcut_saved),
            false to Result(ToneGenerator.TONE_PROP_NACK, R.string.logs_failed),
        )
    }
}
