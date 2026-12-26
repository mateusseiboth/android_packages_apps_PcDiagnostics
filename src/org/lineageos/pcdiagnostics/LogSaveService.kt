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
import java.io.FileOutputStream
import java.io.OutputStream
import java.time.LocalDateTime
import kotlin.concurrent.thread
import org.lineageos.pcdiagnostics.core.LogBundle

/**
 * Saves the logs zip into Download, and onto any USB drive plugged in, without looking at the screen (#540): for a
 * person who relies on a screen reader whose speech stopped. A short beep when it starts, a rising double beep when the zip is saved, a low buzz when it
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

    /**
     * The zip in Download of the computer, then a copy in Download of each USB drive plugged in (MediaStore's other
     * volumes): a drive can be taken to another computer without the screen, also out of a virtual machine.
     */
    private fun save(): String {
        val name = LogBundle.buildFileName(LocalDateTime.now())
        val saved = writeTo(MediaStore.VOLUME_EXTERNAL_PRIMARY, name) { writeLogZip(LogsReader(this), it, hidePersonal = true) { } }
        MediaStore.getExternalVolumeNames(this).filter { it != MediaStore.VOLUME_EXTERNAL_PRIMARY }.forEach { volume ->
            runCatching { writeTo(volume, name) { out -> contentResolver.openInputStream(saved)!!.use { it.copyTo(out) } } }
                .onFailure { Log.w(TAG, "Could not copy the logs to $volume", it) }
        }
        return name
    }

    /**
     * A new file in the volume's Download, pending until write finished, deleted when it failed. The data is synced to
     * the drive before the file is published: the double beep tells the person the drive can be pulled out (out of a
     * virtual machine, for example), and what the kernel still held in its cache would be lost with it (#540: logs on a
     * FAT drive taken out of a virtual machine came back with old clusters after their first seconds).
     */
    private fun writeTo(volume: String, name: String, write: (OutputStream) -> Unit): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, ZIP_TYPE)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.getContentUri(volume), values) ?: error("MediaStore refused $name on $volume")
        try {
            contentResolver.openFileDescriptor(uri, "w")!!.use { file ->
                val out = FileOutputStream(file.fileDescriptor)
                write(out)
                out.flush()
                file.fileDescriptor.sync()
            }
        } catch (error: Exception) {
            contentResolver.delete(uri, null, null)
            throw error
        }
        publish(uri)
        syncName(uri)
        return uri
    }

    /** Publishing renames the file from its pending name: synced again so the drive also keeps the final name. */
    private fun syncName(uri: Uri) {
        runCatching { contentResolver.openFileDescriptor(uri, "r")!!.use { it.fileDescriptor.sync() } }
            .onFailure { Log.w(TAG, "Could not sync $uri", it) }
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
