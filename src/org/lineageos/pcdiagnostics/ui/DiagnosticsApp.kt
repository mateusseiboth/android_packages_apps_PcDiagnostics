package org.lineageos.pcdiagnostics.ui

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.lineageos.pcdiagnostics.DiagnosticsViewModel
import org.lineageos.pcdiagnostics.Page
import org.lineageos.pcdiagnostics.R

private class Destination(val title: Int, val subtitle: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val DESTINATIONS = linkedMapOf(
    Page.OVERVIEW to Destination(R.string.page_overview, R.string.page_overview_subtitle, Icons.Outlined.Dashboard, Icons.Filled.Dashboard),
    Page.CONNECTIVITY to Destination(R.string.page_connectivity, R.string.page_connectivity_subtitle, Icons.Outlined.Wifi, Icons.Filled.Wifi),
    Page.INPUT to Destination(R.string.page_input, R.string.page_input_subtitle, Icons.Outlined.Keyboard, Icons.Filled.Keyboard),
    Page.AUDIO to Destination(R.string.page_audio, R.string.page_audio_subtitle, Icons.Outlined.Speaker, Icons.Filled.Speaker),
    Page.CAMERA to Destination(R.string.page_camera, R.string.page_camera_subtitle, Icons.Outlined.PhotoCamera, Icons.Filled.PhotoCamera),
    Page.LOGS to Destination(R.string.page_logs, R.string.page_logs_subtitle, Icons.Outlined.BugReport, Icons.Filled.BugReport),
    Page.GOOGLE_CERTIFICATION to Destination(
        R.string.page_google_cert, R.string.page_google_cert_subtitle, Icons.Outlined.VerifiedUser, Icons.Filled.VerifiedUser,
    ),
)

private val TASK_MANAGER = Destination(R.string.page_task_manager, R.string.page_task_manager_subtitle, Icons.Outlined.MonitorHeart, Icons.Filled.MonitorHeart)

private val PAGES: Map<Page, @Composable (DiagnosticsViewModel, (Intent) -> Unit) -> Unit> = mapOf(
    Page.OVERVIEW to { viewModel, _ -> OverviewPage(viewModel) },
    Page.CONNECTIVITY to { viewModel, onOpen -> ConnectivityPage(viewModel, onOpen) },
    Page.INPUT to { viewModel, _ -> InputPage(viewModel) },
    Page.AUDIO to { viewModel, onOpen -> AudioPage(viewModel, onOpen) },
    Page.CAMERA to { viewModel, onOpen -> CameraPage(viewModel, onOpen) },
    Page.LOGS to { viewModel, _ -> LogsPage(viewModel) },
    Page.GOOGLE_CERTIFICATION to { viewModel, onOpen -> GoogleCertificationPage(viewModel, onOpen) },
)

/** The sidebar with the pages (a rail on a narrow window) and the chosen page beside it; pages fade into each other. */
@Composable
fun DiagnosticsApp(viewModel: DiagnosticsViewModel, onOpen: (Intent) -> Unit) {
    val page by viewModel.page.collectAsStateWithLifecycle()
    AppWindow(
        sidebar = { isCompact -> NavigationSidebar(page, viewModel, onOpen, isCompact) },
    ) {
        AnimatedContent(
            targetState = page,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 40 }) togetherWith fadeOut(tween(120)) },
            label = "page",
        ) { shown ->
            PageFrame(DESTINATIONS.getValue(shown)) { PAGES.getValue(shown)(viewModel, onOpen) }
        }
    }
}

@Composable
private fun NavigationSidebar(page: Page, viewModel: DiagnosticsViewModel, onOpen: (Intent) -> Unit, isCompact: Boolean) {
    Sidebar(stringResource(R.string.app_name), Icons.Filled.MonitorHeart, isCompact) {
        DESTINATIONS.filterKeys { it != Page.GOOGLE_CERTIFICATION || viewModel.googleCertification.isAvailable }.forEach { (target, destination) ->
            NavItem(stringResource(destination.title), destination.icon, destination.selectedIcon, isSelected = target == page, isCompact = isCompact) {
                viewModel.onPageSelected(target)
            }
        }
        viewModel.taskManagerIntent?.let { intent ->
            HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            NavItem(stringResource(TASK_MANAGER.title), TASK_MANAGER.icon, TASK_MANAGER.selectedIcon, isSelected = false, isCompact = isCompact) { onOpen(intent) }
        }
    }
}

/** The page's header (its icon on a tonal tile, title and subtitle) above its content, centered and scrolling. */
@Composable
private fun PageFrame(destination: Destination, content: @Composable () -> Unit) {
    ScrollingPage {
        PageHeader(
            title = stringResource(destination.title),
            subtitle = stringResource(destination.subtitle),
            leading = { IconTile(destination.icon, Accent.PRIMARY, size = 56.dp) },
        )
        content()
    }
}
