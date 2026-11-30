package org.lineageos.pcdiagnostics.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.lineageos.pcdiagnostics.DiagnosticsViewModel
import org.lineageos.pcdiagnostics.GoogleIds
import org.lineageos.pcdiagnostics.GsfId
import org.lineageos.pcdiagnostics.R

private val REGISTRATION_PAGE: Uri = Uri.parse("https://www.google.com/android/uncertified")

private val TUTORIAL_STEPS = listOf(
    R.string.google_cert_step_1,
    R.string.google_cert_step_2,
    R.string.google_cert_step_3,
    R.string.google_cert_step_4,
    R.string.google_cert_step_5,
)

/** The device ID (GSF) to register with Google for the Play Store to accept this PC, and how to do it. */
@Composable
fun GoogleCertificationPage(viewModel: DiagnosticsViewModel, onOpen: (Intent) -> Unit) {
    val bench = viewModel.googleCertification
    val ids by bench.ids.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { bench.refresh() }
    SurfaceGroup(buildRows(ids, onOpen))
}

private fun buildRows(ids: GoogleIds?, onOpen: (Intent) -> Unit): List<@Composable ColumnScope.() -> Unit> {
    val idRows = listOfNotNull(
        buildIdRow(R.string.google_cert_own_id, ids?.own),
        buildIdRow(R.string.google_cert_system_id, ids?.system),
    )
    return listOf<@Composable ColumnScope.() -> Unit>({ DescriptionRow() }) + idRows + listOf<@Composable ColumnScope.() -> Unit>(
        { OpenRow(onOpen) },
        { TutorialRow() },
    )
}

private fun buildIdRow(label: Int, id: GsfId?): (@Composable ColumnScope.() -> Unit)? {
    id ?: return null
    return { IdRow(label, id) }
}

@Composable
private fun DescriptionRow() {
    Text(stringResource(R.string.google_cert_description), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun IdRow(label: Int, id: GsfId) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
        SelectionContainer {
            Text(id.value ?: stringResource(R.string.google_cert_unreadable), style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
        }
        id.value?.let { value ->
            OutlinedButton(onClick = { copy(context, value).also { copied = true } }) {
                Text(stringResource(R.string.google_cert_copied.takeIf { copied } ?: R.string.google_cert_copy))
            }
        }
    }
}

@Composable
private fun OpenRow(onOpen: (Intent) -> Unit) {
    Row(Modifier.padding(16.dp)) {
        Button(onClick = { onOpen(Intent(Intent.ACTION_VIEW, REGISTRATION_PAGE)) }) {
            Text(stringResource(R.string.google_cert_open))
        }
    }
}

@Composable
private fun TutorialRow() {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.google_cert_tutorial_title), style = MaterialTheme.typography.titleMedium)
        TUTORIAL_STEPS.forEachIndexed { index, step ->
            Text("${index + 1}. ${stringResource(step)}", style = MaterialTheme.typography.bodyMedium)
        }
        Text(stringResource(R.string.google_cert_changes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The ID goes only to the clipboard, flagged sensitive so the keyboard and the overlay do not show it. */
private fun copy(context: Context, value: String) {
    val clip = ClipData.newPlainText("", value).apply {
        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}
