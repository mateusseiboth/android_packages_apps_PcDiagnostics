package org.lineageos.pcdiagnostics.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The padding between a card's edge and its rows; the rows add their own 16 dp, as the title's 24 dp in all. */
private val ROWS_INSET = 8.dp

/** The rows of a card, one under the other with a faint line between them. */
@Composable
private fun DividedRows(rows: List<@Composable ColumnScope.() -> Unit>) {
    rows.forEachIndexed { index, row ->
        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        Column(Modifier.fillMaxWidth(), content = row)
    }
}

/** A card of rows without a title. It grows smoothly when a row opens (a test report). */
@Composable
fun SurfaceGroup(rows: List<@Composable ColumnScope.() -> Unit>, modifier: Modifier = Modifier) {
    ContentCard(modifier.animateContentSize(), inset = ROWS_INSET) { DividedRows(rows) }
}

/** A card of a page: its icon tile, title and optional subtitle above its rows. */
@Composable
fun InformationGroup(
    title: String,
    rows: List<@Composable ColumnScope.() -> Unit>,
    subtitle: String? = null,
    icon: ImageVector? = null,
    accent: Accent = Accent.PRIMARY,
    modifier: Modifier = Modifier,
) {
    ContentCard(modifier.animateContentSize(), title = title, subtitle = subtitle, icon = icon, accent = accent, inset = ROWS_INSET) {
        DividedRows(rows)
    }
}

/** A named item and what it is: the name on top, the description below (a device and its kind). */
@Composable
fun InformationCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A measured value: a small label on top, the number big below with even digits. */
@Composable
fun MetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
