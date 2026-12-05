package org.lineageos.pcdiagnostics.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.lineageos.pcdiagnostics.R
import org.lineageos.pcdiagnostics.core.Failed
import org.lineageos.pcdiagnostics.core.Finding
import org.lineageos.pcdiagnostics.core.Passed
import org.lineageos.pcdiagnostics.core.SuiteState
import org.lineageos.pcdiagnostics.core.SuiteStatus
import org.lineageos.pcdiagnostics.core.TestEntry
import org.lineageos.pcdiagnostics.core.TestOutcome
import org.lineageos.pcdiagnostics.core.TestStatus
import org.lineageos.pcdiagnostics.core.Warning

/** How a status looks on its chip: its icon and its colors. */
private class ChipStyle(val icon: ImageVector, val colors: (StatePalette) -> StateColors)

private val CHIP_STYLES = mapOf(
    SuiteStatus.NOT_RUN to ChipStyle(Icons.Filled.Remove, StatePalette::inactive),
    SuiteStatus.RUNNING to ChipStyle(Icons.Filled.MoreHoriz, StatePalette::progress),
    SuiteStatus.PASSED to ChipStyle(Icons.Filled.Check, StatePalette::success),
    SuiteStatus.WARNING to ChipStyle(Icons.Filled.PriorityHigh, StatePalette::warning),
    SuiteStatus.FAILED to ChipStyle(Icons.Filled.Close, StatePalette::failure),
    SuiteStatus.CANCELED to ChipStyle(Icons.Filled.Remove, StatePalette::inactive),
)

/** The suite button's label for each status (null is the card's own "Run ..." label) and its icon. */
private class SuiteAction(val label: Int?, val icon: ImageVector)

private val SUITE_ACTIONS: Map<SuiteStatus, SuiteAction> = mapOf(
    SuiteStatus.NOT_RUN to SuiteAction(null, Icons.Outlined.PlayArrow),
    SuiteStatus.RUNNING to SuiteAction(R.string.stop_test, Icons.Outlined.Stop),
    SuiteStatus.PASSED to SuiteAction(R.string.run_again, Icons.Outlined.Replay),
    SuiteStatus.WARNING to SuiteAction(R.string.run_again, Icons.Outlined.Replay),
    SuiteStatus.FAILED to SuiteAction(R.string.run_again, Icons.Outlined.Replay),
    SuiteStatus.CANCELED to SuiteAction(R.string.run_again, Icons.Outlined.Replay),
)

private val REPORT_ICONS = mapOf(false to Icons.Outlined.ExpandMore, true to Icons.Outlined.ExpandLess)

private val OUTCOME_STATUSES = mapOf(Passed::class to SuiteStatus.PASSED, Warning::class to SuiteStatus.WARNING, Failed::class to SuiteStatus.FAILED)

private fun statusOf(outcome: TestOutcome) = OUTCOME_STATUSES.getValue(outcome::class)

/** A single test shows like a suite of one: waiting counts as running. */
private fun statusOf(status: TestStatus): SuiteStatus = when (status) {
    TestStatus.NotRun -> SuiteStatus.NOT_RUN
    TestStatus.Waiting, TestStatus.Running -> SuiteStatus.RUNNING
    TestStatus.Canceled -> SuiteStatus.CANCELED
    is TestStatus.Done -> statusOf(status.outcome)
}

/**
 * The bottom row of a card: the suite's status, "See report" once a test finished, and the button that
 * runs the suite, stops it or runs it again. The report opens below with the card growing smoothly.
 */
@Composable
fun TestSuiteRow(state: SuiteState, runLabel: String, onRun: () -> Unit, onStop: () -> Unit) {
    var showReport by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SuiteSummary(state, Modifier.weight(1f))
            state.finished().takeIf { it.isNotEmpty() }?.let {
                TextButton(onClick = { showReport = !showReport }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                    Text(stringResource(R.string.hide_report.takeIf { showReport } ?: R.string.see_report))
                    Icon(REPORT_ICONS.getValue(showReport), contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(ButtonDefaults.IconSize))
                }
            }
            SuiteButton(state, runLabel, onRun, onStop)
        }
        AnimatedVisibility(showReport) { Report(state.finished()) }
    }
}

@Composable
private fun SuiteSummary(state: SuiteState, modifier: Modifier) {
    val running = state.tests.firstOrNull { it.status == TestStatus.Running }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatusChip(state.overall)
        running?.let {
            Text(
                stringResource(R.string.suite_running, stringResource(Texts.TEST_NAMES.getValue(it.name))),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SuiteButton(state: SuiteState, runLabel: String, onRun: () -> Unit, onStop: () -> Unit) {
    val action = SUITE_ACTIONS.getValue(state.overall)
    val label = action.label?.let { stringResource(it) } ?: runLabel
    FilledTonalButton(onClick = onStop.takeIf { state.isRunning } ?: onRun, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(action.icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Text(label, Modifier.padding(start = ButtonDefaults.IconSpacing))
    }
}

@Composable
private fun Report(tests: List<TestEntry>) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        tests.forEach { ReportLine(it) }
    }
}

@Composable
private fun ReportLine(test: TestEntry) {
    val finding = (test.status as? TestStatus.Done)?.outcome?.finding
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Texts.TEST_NAMES.getValue(test.name)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            finding?.let { FindingText(it) }
        }
        StatusChip(statusOf(test.status))
    }
}

@Composable
fun FindingText(finding: Finding) {
    Text(
        stringResource(Texts.FINDINGS.getValue(finding.key), *finding.args.toTypedArray()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A tonal pill in the status's colors: its icon, then its name. */
@Composable
fun StatusChip(status: SuiteStatus) {
    val style = CHIP_STYLES.getValue(status)
    val colors = style.colors(LocalStatePalette.current)
    Row(
        Modifier.clip(PILL_SHAPE).background(colors.container).padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(style.icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.onContainer)
        Text(
            stringResource(Texts.SUITE_STATUSES.getValue(status)),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onContainer,
        )
    }
}
