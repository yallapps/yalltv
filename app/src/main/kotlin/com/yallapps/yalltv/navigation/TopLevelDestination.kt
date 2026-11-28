package com.yallapps.yalltv.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.yallapps.yalltv.R
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.domain.model.StartScreen
import com.yallapps.yalltv.feature.home.HomeRoute
import com.yallapps.yalltv.feature.home.HomeShortcut
import com.yallapps.yalltv.feature.live.GuideRoute
import com.yallapps.yalltv.feature.live.LiveRoute
import com.yallapps.yalltv.feature.movies.MoviesRoute
import com.yallapps.yalltv.feature.player.PlayerRoute
import com.yallapps.yalltv.feature.player.VodPlayerRoute
import com.yallapps.yalltv.feature.profiles.ProfilePickerRoute
import com.yallapps.yalltv.feature.search.SearchRoute
import com.yallapps.yalltv.feature.series.SeriesRoute
import com.yallapps.yalltv.feature.settings.SettingsRoute
import kotlin.reflect.KClass

/** Sections reachable from the TV drawer and the mobile navigation bar/rail. */
enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @DrawableRes val icon: Int,
    @StringRes val label: Int,
    /** Compact phones show at most 4 items in the bottom bar; the others move to the top bar. */
    val inBottomBar: Boolean,
) {
    HOME(HomeRoute, HomeRoute::class, YallIcons.Home, R.string.nav_home, inBottomBar = true),
    LIVE(LiveRoute(), LiveRoute::class, YallIcons.Live, R.string.nav_live, inBottomBar = true),
    GUIDE(GuideRoute, GuideRoute::class, YallIcons.Guide, R.string.nav_guide, inBottomBar = false),
    MOVIES(MoviesRoute, MoviesRoute::class, YallIcons.Movies, R.string.nav_movies, inBottomBar = true),
    SERIES(SeriesRoute, SeriesRoute::class, YallIcons.Series, R.string.nav_series, inBottomBar = true),
    SEARCH(SearchRoute, SearchRoute::class, YallIcons.Search, R.string.nav_search, inBottomBar = false),
    SETTINGS(SettingsRoute, SettingsRoute::class, YallIcons.Settings, R.string.nav_settings, inBottomBar = false),
}

/** Home shortcuts that open a top-level section; `null` for shortcuts handled elsewhere (sources). */
fun HomeShortcut.toDestination(): TopLevelDestination? = when (this) {
    HomeShortcut.LIVE -> TopLevelDestination.LIVE
    HomeShortcut.GUIDE -> TopLevelDestination.GUIDE
    HomeShortcut.MOVIES -> TopLevelDestination.MOVIES
    HomeShortcut.SERIES -> TopLevelDestination.SERIES
    HomeShortcut.SEARCH -> TopLevelDestination.SEARCH
    HomeShortcut.SETTINGS -> TopLevelDestination.SETTINGS
    HomeShortcut.SOURCES, HomeShortcut.SUPPORT, HomeShortcut.PROFILES -> null
}

/** Single-top navigation that keeps one back stack per section and returns Home on Back. */
fun NavController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

fun NavDestination?.isTopLevel(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true

/** The player is full screen: navigation chrome (drawer, bars, rail) is hidden. */
fun NavDestination?.isFullScreen(): Boolean =
    this?.hasRoute(PlayerRoute::class) == true || this?.hasRoute(VodPlayerRoute::class) == true || this?.hasRoute(ProfilePickerRoute::class) == true

/** Top-level destination of a profile's start screen. */
fun StartScreen.toDestination(): TopLevelDestination = when (this) {
    StartScreen.HOME -> TopLevelDestination.HOME
    StartScreen.LIVE -> TopLevelDestination.LIVE
    StartScreen.GUIDE -> TopLevelDestination.GUIDE
    StartScreen.MOVIES -> TopLevelDestination.MOVIES
    StartScreen.SERIES -> TopLevelDestination.SERIES
}
