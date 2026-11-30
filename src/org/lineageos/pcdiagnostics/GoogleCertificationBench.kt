package org.lineageos.pcdiagnostics

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The Google certification page's state: the IDs, read each time the page opens and kept only in memory. */
class GoogleCertificationBench(application: Application, private val scope: CoroutineScope) {
    private val reader = GoogleCertificationReader(application)

    /** Whether the page is in the menu: only the Google apps edition has it. */
    val isAvailable: Boolean = reader.isGoogleEdition()

    private val _ids = MutableStateFlow<GoogleIds?>(null)
    val ids: StateFlow<GoogleIds?> = _ids.asStateFlow()

    fun refresh() {
        scope.launch(Dispatchers.IO) { _ids.value = reader.readIds() }
    }
}
