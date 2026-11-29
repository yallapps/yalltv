package com.yallapps.yalltv.ui.tv

import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.YallLogo
import com.yallapps.yalltv.core.designsystem.component.tv.TvIcon
import com.yallapps.yalltv.core.designsystem.theme.TvLayout
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.navigation.TopLevelDestination
import com.yallapps.yalltv.navigation.YallNavHost
import com.yallapps.yalltv.navigation.isFullScreen
import com.yallapps.yalltv.navigation.isTopLevel
import com.yallapps.yalltv.navigation.navigateToTopLevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date

/** Sections shown as text tabs; search and settings are icon buttons on the right of the bar. */
private val TabDestinations = listOf(
    TopLevelDestination.HOME,
    TopLevelDestination.LIVE,
    TopLevelDestination.GUIDE,
    TopLevelDestination.MOVIES,
    TopLevelDestination.SERIES,
)
private val IconDestinations = listOf(TopLevelDestination.SEARCH, TopLevelDestination.SETTINGS)

/**
 * Android TV shell: a flat top bar (logo, section tabs, search, settings, clock) above the shared
 * navigation graph. Choosing a tab keeps focus on it; DOWN from the bar enters the screen and UP
 * from the top of a screen returns to it. Back from any section returns Home; Back on Home leaves
 * the app. The bar is hidden on full-screen destinations (player, profile picker).
 */
@Composable
fun TvApp(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val colors = YallTheme.colors
    val focusManager = LocalFocusManager.current
    var homeTabFocused by remember { mutableStateOf(false) }
    val fullScreen = currentDestination.isFullScreen()

    // When a screen opens from a tile or link, the focused item leaves with the previous screen and
    // Android resets focus to the first focusable item: the "Home" tab. Seeing that tab focused on
    // another screen right after it opened is that accident, never a choice; hand focus to the
    // screen instead. Watched from the moment the entry is RESUMED (the cross-fade is over and the
    // previous screen gone), for a short window only, so the bar is never taken from a user.
    LaunchedEffect(backStackEntry) {
        val entry = backStackEntry ?: return@LaunchedEffect
        if (entry.destination.isTopLevel(TopLevelDestination.HOME)) return@LaunchedEffect
        entry.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        val reset = withTimeoutOrNull(FOCUS_RESET_WATCH_MS) { snapshotFlow { homeTabFocused }.first { it } } ?: false
        if (!reset) return@LaunchedEffect
        // The screen may still be loading its first focusable items: retry until focus gets in.
        withTimeoutOrNull(FOCUS_RESET_WATCH_MS) {
            while (homeTabFocused && !focusManager.moveFocus(FocusDirection.Down)) delay(CONTENT_FOCUS_DELAY_MS)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            // The remote's Search key opens YallTV search from anywhere (the player keeps its own keys).
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key.nativeKeyCode == android.view.KeyEvent.KEYCODE_SEARCH && !fullScreen) {
                    navController.navigateToTopLevel(TopLevelDestination.SEARCH)
                    true
                } else {
                    false
                }
            },
    ) {
        if (!fullScreen) {
            TopBar(
                isSelected = { currentDestination.isTopLevel(it) },
                onSelect = { navController.navigateToTopLevel(it) },
                onHomeTabFocus = { homeTabFocused = it },
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .focusGroup(),
        ) {
            YallNavHost(
                formFactor = FormFactor.TV,
                navController = navController,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TopBar(
    isSelected: (TopLevelDestination) -> Boolean,
    onSelect: (TopLevelDestination) -> Unit,
    onHomeTabFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = TvLayout.safeHorizontal, end = TvLayout.safeHorizontal, top = YallSpacing.lg, bottom = YallSpacing.xs)
            .focusGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YallLogo(markSize = 30.dp)
        Spacer(Modifier.width(YallSpacing.xl))
        Row(
            modifier = Modifier.weight(1f).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(YallSpacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabDestinations.forEach { destination ->
                TopTab(
                    label = stringResource(destination.label),
                    selected = isSelected(destination),
                    onClick = { onSelect(destination) },
                    modifier = Modifier
                        .testTag("tv_nav_${destination.name}")
                        .onFocusChanged { if (destination == TopLevelDestination.HOME) onHomeTabFocus(it.isFocused) },
                )
            }
        }
        IconDestinations.forEach { destination ->
            val label = stringResource(destination.label)
            TopIconButton(
                icon = destination.icon,
                selected = isSelected(destination),
                onClick = { onSelect(destination) },
                modifier = Modifier
                    .padding(start = YallSpacing.xs)
                    .testTag("tv_nav_${destination.name}")
                    .semantics { contentDescription = label },
            )
        }
        Spacer(Modifier.width(YallSpacing.lg))
        Clock()
    }
}

/** Text tab: white when selected with a short accent underline, filled pill when focused. */
@Composable
private fun TopTab(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = YallTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = YallShapes.pill),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (selected) c.textPrimary else c.textTertiary,
            focusedContainerColor = c.textPrimary,
            focusedContentColor = c.background,
            pressedContainerColor = c.textPrimary,
            pressedContentColor = c.background,
        ),
    ) {
        Column(
            Modifier.padding(start = YallSpacing.md, end = YallSpacing.md, top = YallSpacing.xs, bottom = YallSpacing.xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = YallTheme.typography.label)
            Spacer(Modifier.height(YallSpacing.xxs))
            Box(
                Modifier
                    .width(24.dp)
                    .height(3.dp)
                    .background(if (selected) c.accent else Color.Transparent, YallShapes.pill),
            )
        }
    }
}

@Composable
private fun TopIconButton(icon: Int, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = YallTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.size(44.dp),
        shape = ClickableSurfaceDefaults.shape(shape = YallShapes.pill),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) c.accentMuted else c.surface,
            contentColor = if (selected) c.textPrimary else c.textSecondary,
            focusedContainerColor = c.textPrimary,
            focusedContentColor = c.background,
            pressedContainerColor = c.textPrimary,
            pressedContentColor = c.background,
        ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            TvIcon(icon, Modifier.size(22.dp))
        }
    }
}

/** Wall clock in the user's 12/24 h preference, refreshed every few seconds. */
@Composable
private fun Clock() {
    val context = LocalContext.current
    val format = remember(context) { DateFormat.getTimeFormat(context) }
    val time by produceState(initialValue = format.format(Date())) {
        while (true) {
            value = format.format(Date())
            delay(CLOCK_TICK_MS)
        }
    }
    Text(time, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
}

private const val CONTENT_FOCUS_DELAY_MS = 150L
private const val FOCUS_RESET_WATCH_MS = 1_000L
private const val CLOCK_TICK_MS = 5_000L
