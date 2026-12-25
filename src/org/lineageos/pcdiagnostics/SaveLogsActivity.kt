package org.lineageos.pcdiagnostics

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * The save logs shortcut (Ctrl+Alt+Shift+L, KeyGestureController in frameworks/base) starts this activity, which shows
 * nothing: being in the foreground lets it start LogSaveService, then it closes (#540).
 */
class SaveLogsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startForegroundService(Intent(this, LogSaveService::class.java))
        finish()
    }
}
