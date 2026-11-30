package com.yallapps.yalltv.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.feature.home.HomeRoute
import com.yallapps.yalltv.feature.home.HomeShortcut
import com.yallapps.yalltv.feature.home.homeScreen
import com.yallapps.yalltv.feature.live.GuideRoute
import com.yallapps.yalltv.feature.live.guideScreen
import com.yallapps.yalltv.feature.live.LiveRoute
import com.yallapps.yalltv.feature.live.liveScreen
import com.yallapps.yalltv.feature.movies.MoviesRoute
import com.yallapps.yalltv.feature.movies.MovieDetailsRoute
import com.yallapps.yalltv.feature.movies.moviesScreens
import com.yallapps.yalltv.feature.player.PlayerRoute
import com.yallapps.yalltv.feature.player.playerScreen
import com.yallapps.yalltv.feature.player.VodPlayerRoute
import com.yallapps.yalltv.feature.profiles.EditProfileRoute
import com.yallapps.yalltv.feature.profiles.ManageProfilesRoute
import com.yallapps.yalltv.feature.profiles.ParentalRoute
import com.yallapps.yalltv.feature.profiles.PersonalizationRoute
import com.yallapps.yalltv.feature.profiles.ProfilePickerRoute
import com.yallapps.yalltv.feature.profiles.profileScreens
import com.yallapps.yalltv.feature.player.vodPlayerScreen
import com.yallapps.yalltv.feature.search.SearchRoute
import com.yallapps.yalltv.feature.search.searchScreen
import com.yallapps.yalltv.feature.series.SeriesRoute
import com.yallapps.yalltv.feature.series.SeriesDetailsRoute
import com.yallapps.yalltv.feature.series.seriesScreens
import com.yallapps.yalltv.feature.settings.SupportRoute
import com.yallapps.yalltv.feature.settings.SettingsRoute
import com.yallapps.yalltv.feature.settings.settingsScreen
import com.yallapps.yalltv.feature.settings.StorageRoute
import com.yallapps.yalltv.feature.settings.PhoneRemoteRoute
import com.yallapps.yalltv.feature.settings.phoneRemoteScreen
import com.yallapps.yalltv.feature.settings.storageScreen
import com.yallapps.yalltv.feature.settings.supportScreen
import com.yallapps.yalltv.feature.settings.updates.UpdatePrompt
import com.yallapps.yalltv.feature.live.ReminderPrompt
import com.yallapps.yalltv.feature.sources.AddSourceRoute
import com.yallapps.yalltv.feature.movies.DownloadsRoute
import com.yallapps.yalltv.feature.movies.downloadsScreen
import com.yallapps.yalltv.feature.sources.SendFromPhoneRoute
import com.yallapps.yalltv.feature.sources.SourceDiagnosticsRoute
import com.yallapps.yalltv.feature.sources.SourceGuideRoute
import com.yallapps.yalltv.feature.sources.SourcesRoute
import com.yallapps.yalltv.feature.sources.sourcesScreens

/** The navigation graph is identical for TV and mobile; only the screens' presentation differs. */
@Composable
fun YallNavHost(
    formFactor: FormFactor,
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = YallTheme.reduceMotion
    val enter: EnterTransition = if (reduceMotion) EnterTransition.None else fadeIn(tween(220))
    val exit: ExitTransition = if (reduceMotion) ExitTransition.None else fadeOut(tween(160))
    val play: (Long, ChannelFilter) -> Unit = { id, filter -> navController.navigate(PlayerRoute(id, filter)) { launchSingleTop = true } }
    val openSources: () -> Unit = { navController.navigate(SourcesRoute) { launchSingleTop = true } }
    val openSupport: () -> Unit = { navController.navigate(SupportRoute) { launchSingleTop = true } }
    val openMovie: (Long) -> Unit = { navController.navigate(MovieDetailsRoute(it)) { launchSingleTop = true } }
    val openSeries: (Long) -> Unit = { navController.navigate(SeriesDetailsRoute(it)) { launchSingleTop = true } }
    val playVod: (ContentType, Long, Boolean) -> Unit = { type, id, fromStart ->
        navController.navigate(VodPlayerRoute(type, id, fromStart)) { launchSingleTop = true }
    }

    val startup: StartupProfileViewModel = hiltViewModel()
    val askProfile by startup.askProfile.collectAsStateWithLifecycle()
    // Parental unlock never survives the app going to background.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) startup.onBackground() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val startScreen by startup.startScreen.collectAsStateWithLifecycle()
    LaunchedEffect(startScreen) {
        val screen = startScreen ?: return@LaunchedEffect
        startup.startConsumed()
        navController.navigateToTopLevel(screen.toDestination())
    }
    // Opened from the TV home screen ("Continue watching"): play that title.
    // The phone remote sent a search: open Search, which takes the text from the remote.
    val remoteSearch by PendingRemoteSearch.value.collectAsStateWithLifecycle()
    val handledRemoteSearch = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(PendingRemoteSearch.value.value) }
    LaunchedEffect(remoteSearch) {
        if (remoteSearch != handledRemoteSearch.intValue) {
            handledRemoteSearch.intValue = remoteSearch
            navController.navigate(SearchRoute) { launchSingleTop = true }
        }
    }
    val deepLink by PendingDeepLink.value.collectAsStateWithLifecycle()
    LaunchedEffect(deepLink) {
        val (type, id) = deepLink ?: return@LaunchedEffect
        PendingDeepLink.consume()
        if (type == ContentType.LIVE) play(id, ChannelFilter.All) else playVod(type, id, false)
    }
    LaunchedEffect(askProfile) {
        if (askProfile) {
            startup.consumed()
            navController.navigate(ProfilePickerRoute) { launchSingleTop = true }
        }
    }

    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
        enterTransition = { enter },
        exitTransition = { exit },
        popEnterTransition = { enter },
        popExitTransition = { exit },
    ) {
        homeScreen(
            formFactor = formFactor,
            onShortcut = { shortcut ->
                when (shortcut) {
                    HomeShortcut.SOURCES -> openSources()
                    HomeShortcut.SUPPORT -> openSupport()
                    HomeShortcut.PROFILES -> navController.navigate(ProfilePickerRoute) { launchSingleTop = true }
                    else -> shortcut.toDestination()?.let(navController::navigateToTopLevel)
                }
            },
            onPlayRecent = { id -> play(id, ChannelFilter.Recent) },
            onResume = { item -> playVod(item.type, item.contentId, false) },
            onOpenMovie = openMovie,
            onOpenSeries = openSeries,
        )
        liveScreen(formFactor, onPlay = play, onAddSource = openSources, onOpenGuide = { navController.navigateToTopLevel(TopLevelDestination.GUIDE) })
        guideScreen(
            formFactor,
            onPlay = play,
            onAddSource = openSources,
            onManageGuides = openSources,
            onReplay = { channelId, programme, subtitle ->
                navController.navigate(VodPlayerRoute.replay(channelId, programme.startMillis, programme.stopMillis, programme.title, subtitle)) { launchSingleTop = true }
            },
        )
        moviesScreens(
            formFactor = formFactor,
            onOpenMovie = openMovie,
            onPlay = { id, fromStart -> playVod(ContentType.MOVIE, id, fromStart) },
            onAddSource = openSources,
        )
        seriesScreens(
            formFactor = formFactor,
            onOpenSeries = openSeries,
            onPlayEpisode = { id -> playVod(ContentType.EPISODE, id, false) },
            onAddSource = openSources,
        )
        searchScreen(
            formFactor = formFactor,
            onPlay = { id -> play(id, ChannelFilter.All) },
            onOpenCategory = { categoryId -> navController.navigate(LiveRoute(categoryId)) },
            onOpenMovie = openMovie,
            onOpenSeries = openSeries,
        )
        settingsScreen(
            formFactor = formFactor,
            onManageSources = openSources,
            onOpenSupport = openSupport,
            onManageProfiles = { navController.navigate(ManageProfilesRoute) { launchSingleTop = true } },
            onOpenParental = { navController.navigate(ParentalRoute) { launchSingleTop = true } },
            onOpenPersonalization = { navController.navigate(PersonalizationRoute) { launchSingleTop = true } },
            onOpenDownloads = { navController.navigate(DownloadsRoute) { launchSingleTop = true } },
            onOpenStorage = { navController.navigate(StorageRoute) { launchSingleTop = true } },
            onOpenPhoneRemote = { navController.navigate(PhoneRemoteRoute) { launchSingleTop = true } },
        )
        storageScreen(formFactor)
        phoneRemoteScreen(formFactor)
        downloadsScreen(formFactor, onPlay = { type, id -> playVod(type, id, false) })
        profileScreens(
            formFactor = formFactor,
            onProfileChosen = {
                navController.popBackStack()
                startup.profileChosen()
            },
            onManage = { navController.navigate(ManageProfilesRoute) { launchSingleTop = true } },
            onEdit = { id -> navController.navigate(EditProfileRoute(id)) { launchSingleTop = true } },
            onEditDone = { navController.popBackStack() },
        )
        sourcesScreens(
            formFactor = formFactor,
            onAddSource = { navController.navigate(AddSourceRoute) },
            onSourceAdded = { navController.popBackStack(SourcesRoute, inclusive = false) },
            onSendFromPhone = { navController.navigate(SendFromPhoneRoute) { launchSingleTop = true } },
            onOpenGuide = { sourceId -> navController.navigate(SourceGuideRoute(sourceId)) { launchSingleTop = true } },
            onOpenDiagnostics = { sourceId -> navController.navigate(SourceDiagnosticsRoute(sourceId)) { launchSingleTop = true } },
        )
        supportScreen(formFactor)
        playerScreen(formFactor, onExit = { navController.popBackStack() })
        vodPlayerScreen(formFactor, onExit = { navController.popBackStack() })
    }

    // Daily update check and the "update available" prompt (sideloaded builds only).
    UpdatePrompt(formFactor)

    // A programme with a reminder is starting while the app is open: offer to watch it.
    ReminderPrompt(formFactor, onWatch = { channelId -> play(channelId, ChannelFilter.All) })
}
