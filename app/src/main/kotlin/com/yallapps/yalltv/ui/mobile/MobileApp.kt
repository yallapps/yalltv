package com.yallapps.yalltv.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.YallLogo
import com.yallapps.yalltv.core.designsystem.component.YallMark
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.navigation.TopLevelDestination
import com.yallapps.yalltv.navigation.YallNavHost
import com.yallapps.yalltv.navigation.isFullScreen
import com.yallapps.yalltv.navigation.isTopLevel
import com.yallapps.yalltv.navigation.navigateToTopLevel

/** Width from which a navigation rail replaces the bottom bar (Material window size class "medium"). */
private val RailBreakpoint = 600.dp

/**
 * Mobile shell. Compact width: top bar (search, settings) + bottom bar (4 main sections).
 * Medium/expanded width (large phones in landscape, tablets): navigation rail with every section.
 * Full-screen destinations (player) hide all chrome. The NavHost always stays at the same place in
 * the composition so its back stack survives rotations and chrome changes.
 */
@Composable
fun MobileApp(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = backStackEntry?.destination
    val navigate: (TopLevelDestination) -> Unit = { navController.navigateToTopLevel(it) }
    val fullScreen = current.isFullScreen()

    BoxWithConstraints(Modifier.fillMaxSize().background(YallTheme.colors.background)) {
        val useRail = maxWidth >= RailBreakpoint
        Row(Modifier.fillMaxSize()) {
            if (useRail && !fullScreen) YallNavigationRail(current, navigate)
            Column(Modifier.weight(1f).fillMaxSize()) {
                if (!useRail && !fullScreen) CompactTopBar(current, navigate)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(
                            when {
                                fullScreen -> Modifier
                                useRail -> Modifier.systemBarsPadding()
                                else -> Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            },
                        ),
                ) {
                    YallNavHost(formFactor = FormFactor.MOBILE, navController = navController, modifier = Modifier.fillMaxSize())
                }
                if (!useRail && !fullScreen) YallBottomBar(current, navigate)
            }
        }
    }
}

@Composable
private fun CompactTopBar(current: NavDestination?, navigate: (TopLevelDestination) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = YallSpacing.md, end = YallSpacing.xs)
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YallLogo(markSize = 26.dp)
        Spacer(Modifier.weight(1f))
        TopLevelDestination.entries.filterNot { it.inBottomBar }.forEach { destination ->
            val selected = current.isTopLevel(destination)
            IconButton(onClick = { navigate(destination) }, modifier = Modifier.testTag("mobile_nav_${destination.name}")) {
                Icon(
                    painter = painterResource(destination.icon),
                    contentDescription = stringResource(destination.label),
                    tint = if (selected) YallTheme.colors.accent else YallTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun YallBottomBar(current: NavDestination?, navigate: (TopLevelDestination) -> Unit) {
    val colors = YallTheme.colors
    NavigationBar(containerColor = colors.surface) {
        TopLevelDestination.entries.filter { it.inBottomBar }.forEach { destination ->
            NavigationBarItem(
                selected = current.isTopLevel(destination),
                onClick = { navigate(destination) },
                icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                label = { Text(stringResource(destination.label)) },
                modifier = Modifier.testTag("mobile_nav_${destination.name}"),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.accent,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accentMuted,
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary,
                ),
            )
        }
    }
}

@Composable
private fun YallNavigationRail(current: NavDestination?, navigate: (TopLevelDestination) -> Unit) {
    val colors = YallTheme.colors
    NavigationRail(
        containerColor = colors.surface,
        header = { YallMark(size = 32.dp, modifier = Modifier.padding(vertical = YallSpacing.md)) },
    ) {
        TopLevelDestination.entries.forEach { destination ->
            NavigationRailItem(
                selected = current.isTopLevel(destination),
                onClick = { navigate(destination) },
                icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                label = { Text(stringResource(destination.label)) },
                modifier = Modifier.testTag("mobile_nav_${destination.name}"),
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = colors.accent,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accentMuted,
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary,
                ),
            )
        }
    }
}
