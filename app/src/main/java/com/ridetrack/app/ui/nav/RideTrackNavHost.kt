package com.ridetrack.app.ui.nav

import com.ridetrack.app.data.RideLookup
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.ridetrack.app.ui.trash.RecentlyDeletedScreen
import com.ridetrack.app.ui.theme.RideDark
import com.ridetrack.app.ui.theme.LocalRtPalette
import com.ridetrack.app.ui.theme.DarkPalette
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import android.app.Activity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.bike.BikeEditScreen
import com.ridetrack.app.ui.bike.BikeScreen
import com.ridetrack.app.ui.bike.CalibrationScreen
import com.ridetrack.app.ui.detail.RideDetailScreen
import com.ridetrack.app.ui.home.HomeScreen
import com.ridetrack.app.ui.hud.HudSettingsScreen
import com.ridetrack.app.ui.live.LiveRideScreen
import com.ridetrack.app.ui.profile.ProfileScreen
import com.ridetrack.app.ui.profile.ProfilePageScreen
import com.ridetrack.app.ui.profile.ProfilePage
import com.ridetrack.app.share.MomentShareScreen
import com.ridetrack.app.share.ShareRideScreen
import com.ridetrack.app.ui.moments.MomentViewerScreen
import com.ridetrack.app.ui.rides.RidesMapScreen
import com.ridetrack.app.ui.rides.RidesScreen
import com.ridetrack.app.ui.summary.RideSummaryScreen
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType

object Routes {
    const val HOME = "home"
    const val RIDES = "rides"
    const val STUDIO = "studio"
    const val BIKE = "bike"
    const val PROFILE = "profile"
    const val LIVE = "live"
    const val SUMMARY = "summary/{rideId}"
    const val DETAIL = "ride/{rideId}"
    const val BIKE_EDIT = "bike/edit?bikeId={bikeId}"
    const val CALIBRATE = "calibrate/{bikeId}"
    const val HUD_SETTINGS = "hud-settings"
    const val PROFILE_PAGE = "profile/{page}"
    fun profilePage(page: ProfilePage) = "profile/${page.route}"
    const val RECENTLY_DELETED = "recently-deleted?rideId={rideId}"
    fun recentlyDeleted(rideId: String? = null) = if (rideId == null) "recently-deleted" else "recently-deleted?rideId=$rideId"
    const val RIDES_MAP = "rides-map"
    /** Keep moving: plan the clearest route and start the ride (test builds). */
    const val KEEP_MOVING = "keep-moving?auto={auto}&resume={resume}"
    /** Where to? then the plan; [autoSeconds]: a hands-free start rides plain if nothing is tapped; [resume]: this ride's destination. */
    fun keepMoving(autoSeconds: Int? = null, resume: Boolean = false) = "keep-moving?" +
        listOfNotNull(autoSeconds?.let { "auto=$it" }, "resume=true".takeIf { resume }).joinToString("&")
    /** Keep moving › Your roads: what your own rides taught it (step 4). */
    const val YOUR_ROADS = "keep-moving-roads"
    /** Keep moving's directions (Google's navigation) during a ride. */
    const val KEEP_MOVING_NAV = "keep-moving-nav"
    const val SHARE = "share/{rideId}?mode={mode}&reel={reel}"
    fun share(id: String) = "share/$id"
    /** The Studio feed with this ride picked: where every "Studio" for a ride lands, as the tab does. */
    const val STUDIO_FOR = "studio-feed/{rideId}"
    fun studioFor(id: String) = "studio-feed/$id"
    /** A ride's Studio in the editor: one of its ideas, a saved Reel, or its clips your own way. */
    const val RIDE_STUDIO = "studio/{rideId}?reel={reel}&idea={idea}&make={make}&edit={edit}&own={own}"
    /** A ride's clips straight in the editor, made your own way (no idea to start from). */
    fun ownWay(id: String) = "studio/$id?own=true"
    /** One of a ride's ideas, straight in the editor (or made now, in the background). */
    fun idea(rideId: String, title: String, make: Boolean = false) = "studio/$rideId?idea=${android.net.Uri.encode(title)}" + if (make) "&make=true" else ""
    /** A saved Reel, opened in its ride's Studio. */
    fun savedReel(rideId: String, reelId: String, edit: Boolean = false) = "studio/$rideId?reel=$reelId" + if (edit) "&edit=true" else ""
    /** Studio › Library. */
    const val REELS = "reels"
    /** Studio › Your style. */
    const val STUDIO_STYLE = "studio-style"
    /** Studio › Styles: every style, the brand kit, the style editor. */
    const val STYLES = "styles"
    /** Studio › Settings. */
    const val STUDIO_SETTINGS = "studio-settings"
    /** A series' folder (its episodes) and its settings; [NEW_SERIES] makes one. */
    /** Ready videos full screen to share, one after another; at [reel], or only [ride]'s. */
    const val REVIEW = "studio-review?reel={reel}&ride={ride}"
    fun review(reel: String? = null, ride: String? = null) = "studio-review" + listOfNotNull(reel?.let { "reel=$it" }, ride?.let { "ride=$it" }).joinToString("&").let { if (it.isEmpty()) "" else "?$it" }
    const val SERIES = "studio-series/{id}"
    /** Every series (Studio › ⋯ › Series). */
    const val SERIES_LIST = "studio-series-list"
    /** Change a Reel by saying what to change (its history, other ideas, Edit it yourself). */
    const val CHANGE = "studio-change/{reel}"
    fun change(reelId: String) = "studio-change/$reelId"
    const val IDEA_CHAT = "studio-idea-chat/{ride}?title={title}"
    fun ideaChat(rideId: String, title: String) = "studio-idea-chat/$rideId?title=${android.net.Uri.encode(title)}"
    const val NEW_SERIES = "new"
    fun series(id: String) = "studio-series/$id"
    /** Studio › Search: what was said or seen in every clip. */
    const val STUDIO_SEARCH = "studio-search"
    /** One search for rides, moments, what was said and Reels; [scope] picks the kind shown first. */
    const val SEARCH = "search?scope={scope}"
    fun search(scope: com.ridetrack.app.search.Found? = null) = "search" + (scope?.let { "?scope=${it.name}" } ?: "")
    /** Keppo Moto Pro: the paywall. */
    const val PAYWALL = "pro"
    /** Studio with videos from the phone only (no ride). */
    const val STUDIO_PHONE = "studio-phone?reel={reel}&edit={edit}"
    fun studioPhone(reelId: String?, edit: Boolean = false) = "studio-phone" + (reelId?.let { "?reel=$it" + if (edit) "&edit=true" else "" } ?: "")
    /** Studio › Storyboard: Reel projects (one board each), gear, the animatic, Shoot mode and filling a template's shots. */
    const val STORYBOARD = "storyboard"
    const val STORYBOARD_CHAT = "storyboard/{chatId}"
    fun storyboardChat(id: String) = "storyboard/$id"
    const val STORYBOARD_PLAY = "storyboard-play/{chatId}"
    fun storyboardPlay(id: String) = "storyboard-play/$id"
    const val STORYBOARD_SHOOT = "storyboard-shoot/{reelId}/{shots}"
    fun storyboardShoot(reelId: String, shots: List<String>) = "storyboard-shoot/$reelId/" + shots.joinToString(",")
    const val STORYBOARD_GEAR = "storyboard-gear"
    const val STORYBOARD_FILL = "storyboard-fill/{reelId}/{shotId}"
    fun storyboardFill(reelId: String, shotId: String) = "storyboard-fill/$reelId/$shotId"
    const val STORYBOARD_LINES = "storyboard-lines/{reelId}"
    fun storyboardLines(reelId: String) = "storyboard-lines/$reelId"
    const val MOMENTS = "moments/{rideId}/{momentId}?t={t}"
    /** A ride's moments at [momentId]; [atMs] starts its clip there (a note in Keppo Journal). */
    fun moments(rideId: String, momentId: String, atMs: Long? = null) = "moments/$rideId/$momentId" + (atMs?.let { "?t=$it" } ?: "")
    const val MOMENT_SHARE = "moment-share/{rideId}/{momentId}"
    fun momentShare(rideId: String, momentId: String) = "moment-share/$rideId/$momentId"

    fun summary(id: String) = "summary/$id"
    fun detail(id: String) = "ride/$id"
    /** Make more from a ride, over Studio. */
    const val MAKE_MORE = "make-more/{rideId}"
    fun makeMore(rideId: String) = "make-more/$rideId"
    fun bikeEdit(id: String? = null) = if (id == null) "bike/edit" else "bike/edit?bikeId=$id"
    fun calibrate(bikeId: String) = "calibrate/$bikeId"
    /** A bike's fuel: fill-ups, mileage, stops to confirm. */
    const val FUEL = "fuel/{bikeId}"
    fun fuel(bikeId: String) = "fuel/$bikeId"
    /** Bike › OBD: pair the adapter, test the bike, fault codes, alerts. */
    const val OBD = "obd/{bikeId}"
    fun obd(bikeId: String) = "obd/$bikeId"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Outlined.Home),
    Tab(Routes.RIDES, "Rides", Icons.Outlined.History),
    Tab(Routes.STUDIO, "Studio", Icons.Outlined.Movie),
    // You holds the bike, safety and settings (Bike and Profile were two tabs).
    Tab(Routes.PROFILE, "You", Icons.Outlined.Person),
)

/** Opens a route from deep inside a screen (e.g. Studio › Your style). */
val LocalNavigate = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Unit> { {} }

/** What an "open this ride" request may look like: [prefix:]id[#reel], ids of letters, digits, '-', '_' and '.'. */
internal val OPEN_RIDE_SHAPE = Regex("^(?:[a-z]+:)?[A-Za-z0-9._-]{0,100}(?:#[A-Za-z0-9._-]{1,100})?$")

@Composable
fun RideTrackNavHost(
    openRideId: String? = null,
    onOpenRideHandled: () -> Unit = {},
    quickStart: Boolean = false,
    onQuickStartHandled: () -> Unit = {},
) {
    val nav = rememberNavController()
    val container = appContainer()
    // A made Reel opens on Watch; one with no video yet (being made) on its Reel page.
    fun openReel(reel: String, ride: String?) =
        nav.navigate(if (container.reels.video(reel).isFile) Routes.review(reel, ride) else Routes.change(reel))
    val session = container.session
    val context = LocalContext.current
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBottomBar = tabs.any { it.route == route }

    // If a ride is in progress (e.g. the activity was recreated), go straight back to it.
    LaunchedEffect(Unit) {
        if (session.state.value.isActive) nav.navigate(Routes.LIVE) { launchSingleTop = true }
    }

    // Badges earned off the bike (a Reel, a fill-up): a quiet note when the app opens.
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(4_000)
        if (session.state.value.isActive) return@LaunchedEffect
        runCatching {
            val seen = com.ridetrack.app.ui.profile.BadgeSeen(context)
            val fresh = seen.fresh(com.ridetrack.app.ui.profile.Achievements.of(com.ridetrack.app.ui.profile.loadAchievementInputs(container, factsBudget = 0)))
            if (fresh.isNotEmpty()) {
                seen.markShown(fresh)
                val a = fresh.first()
                Toast.makeText(context, "New badge: ${a.title}${a.tier?.let { " · ${it.label}" } ?: ""}${if (fresh.size > 1) " and ${fresh.size - 1} more" else ""} · Rides › Your riding", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Start a ride from the widget, shortcut, tile or the Assistant: a 3 s countdown, then the live screen.
    // With Keep moving on, a quick start asks Where to? first, riding plain after 10 s untouched.
    val keepMovingOn by container.keepMovingPrefs.enabled.collectAsStateWithLifecycle()
    val keepMovingQuick = quickStart && keepMovingOn && com.ridetrack.app.BuildConfig.TEST_BUILD &&
        container.trafficLog.available
    LaunchedEffect(keepMovingQuick) {
        if (keepMovingQuick && !session.state.value.isActive) {
            onQuickStartHandled()
            nav.navigate(Routes.keepMoving(autoSeconds = 10)) { launchSingleTop = true }
        }
    }
    if (quickStart && !keepMovingQuick) {
        com.ridetrack.app.ui.home.QuickStartDialog(
            onStarted = {
                onQuickStartHandled()
                nav.navigate(Routes.LIVE) { launchSingleTop = true }
            },
            onClose = onQuickStartHandled,
        )
    }

    // A video shared to Keppo Moto: Styles, making a style like it.
    val shared by com.ridetrack.app.studio.SharedStyleVideo.uri.collectAsStateWithLifecycle()
    LaunchedEffect(shared) {
        if (shared != null && !session.state.value.isActive) nav.navigate(Routes.STYLES) { launchSingleTop = true }
    }
    // OPEN_RIDE from Keppo Journal (or any app): the ride, Recently deleted, or the rides list.
    LaunchedEffect(openRideId) {
        val asked = openRideId ?: return@LaunchedEffect
        onOpenRideHandled()
        // From other apps and notifications: only plain ids, so nothing odd ends up in a page address.
        if (!OPEN_RIDE_SHAPE.matches(asked)) return@LaunchedEffect
        if (session.state.value.isActive) return@LaunchedEffect
        // "Today's post": ready videos full screen, at that one.
        if (asked.startsWith(com.ridetrack.app.MainActivity.REVIEW_PREFIX)) {
            nav.navigate(Routes.review(asked.removePrefix(com.ridetrack.app.MainActivity.REVIEW_PREFIX)))
            return@LaunchedEffect
        }
        if (asked.startsWith(com.ridetrack.app.MainActivity.SHARE_PREFIX)) {
            val ride = asked.removePrefix(com.ridetrack.app.MainActivity.SHARE_PREFIX)
            if (container.rides.lookup(ride) == RideLookup.LIVE) nav.navigate(Routes.share(ride))
            return@LaunchedEffect
        }
        // A note in Keppo Journal: that moment, from the second it was said.
        if (asked.startsWith(com.ridetrack.app.MainActivity.MOMENT_PREFIX)) {
            val rest = asked.removePrefix(com.ridetrack.app.MainActivity.MOMENT_PREFIX)
            val ride = rest.substringBefore('#')
            val moment = rest.substringAfter('#', "").substringBefore('.')
            val at = rest.substringAfter('#', "").substringAfter('.', "").toLongOrNull()
            when (container.rides.lookup(ride)) {
                RideLookup.LIVE -> nav.navigate(if (moment.isNotEmpty()) Routes.moments(ride, moment, at) else Routes.detail(ride))
                RideLookup.DELETED -> nav.navigate(Routes.recentlyDeleted(ride))
                RideLookup.MISSING -> {
                    nav.navigate(Routes.RIDES) { popUpTo(Routes.HOME); launchSingleTop = true }
                    Toast.makeText(context, "That ride isn't on this phone", Toast.LENGTH_SHORT).show()
                }
            }
            return@LaunchedEffect
        }
        val studio = asked.startsWith(com.ridetrack.app.MainActivity.STUDIO_PREFIX)
        val id = asked.removePrefix(com.ridetrack.app.MainActivity.STUDIO_PREFIX).substringBefore('#')
        // A Reel (from "How did it do?"): open it.
        asked.substringAfter('#', "").takeIf { studio && it.isNotEmpty() }?.let { reel ->
            openReel(reel, id.ifEmpty { null })
            return@LaunchedEffect
        }
        when (container.rides.lookup(id)) {
            RideLookup.LIVE -> nav.navigate(if (studio) Routes.studioFor(id) else Routes.detail(id))
            RideLookup.DELETED -> nav.navigate(Routes.recentlyDeleted(id))
            RideLookup.MISSING -> {
                nav.navigate(Routes.RIDES) { popUpTo(Routes.HOME); launchSingleTop = true }
                Toast.makeText(context, "That ride isn't on this phone", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Keep moving guiding: the bar to get back to the directions, on every screen but them.
    val guiding by container.keepMoving.active.collectAsStateWithLifecycle()
    val showGuideBar = guiding && route != Routes.KEEP_MOVING_NAV
    Scaffold(
        containerColor = RtColors.Background,
        topBar = {
            if (showGuideBar) com.ridetrack.app.ui.keepmoving.KeepMovingTopBar(onOpen = { nav.navigate(Routes.KEEP_MOVING_NAV) { launchSingleTop = true } })
        },
        bottomBar = { if (showBottomBar) BottomBar(nav, route) },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
                // Under the bar, screens don't add the status bar's space again.
                .then(
                    if (showGuideBar) Modifier.padding(top = padding.calculateTopPadding()).consumeWindowInsets(androidx.compose.foundation.layout.WindowInsets.statusBars)
                    else Modifier,
                ),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalNavigate provides { r -> nav.navigate(r) }) {
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                enterTransition = { fadeIn(tween(180)) },
                exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { fadeOut(tween(120)) },
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onRideStarted = { nav.navigate(Routes.LIVE) { launchSingleTop = true } },
                        onKeepMoving = { nav.navigate(Routes.keepMoving()) { launchSingleTop = true } },
                        onReturnToRide = { nav.navigate(Routes.LIVE) { launchSingleTop = true } },
                        onOpenProfile = { nav.switchTab(Routes.PROFILE) },
                        onOpenSafety = { nav.navigate(Routes.profilePage(com.ridetrack.app.ui.profile.ProfilePage.SAFETY)) },
                        onOpenAchievements = { nav.navigate(Routes.profilePage(com.ridetrack.app.ui.profile.ProfilePage.ACHIEVEMENTS)) },
                        onAddBike = { nav.navigate(Routes.bikeEdit()) },
                        onEditBike = { nav.navigate(Routes.bikeEdit(it)) },
                        onOpenRide = { nav.navigate(Routes.detail(it)) },
                        onShareRide = { nav.navigate(Routes.share(it)) },
                        onMakeReel = { nav.navigate(Routes.studioFor(it)) },
                        onOpenBike = { nav.navigate(Routes.BIKE) { launchSingleTop = true } },
                    )
                }
                composable(Routes.RIDES) {
                    RidesScreen(
                        onOpenRide = { nav.navigate(Routes.detail(it)) },
                        onStartRide = { nav.switchTab(Routes.HOME) },
                        onOpenMap = { nav.navigate(Routes.RIDES_MAP) },
                        onOpenYourRiding = { nav.navigate(Routes.profilePage(ProfilePage.STATISTICS)) },
                        onSearch = { nav.navigate(Routes.search(com.ridetrack.app.search.Found.RIDE)) },
                    )
                }
                composable(Routes.STUDIO) {
                    // Dark like the rest of Studio (and the prototype), whatever the phone's theme.
                    DarkRoute { com.ridetrack.app.studio.StudioHomeScreen(
                        onOwnWay = { nav.navigate(Routes.ownWay(it)) },
                        onOpenSaved = { ride, reel -> nav.navigate(Routes.savedReel(ride, reel, edit = true)) },
                        onOpenIdea = { ride, title, make -> nav.navigate(Routes.idea(ride, title, make)) },
                        onOpenPhone = { reel -> nav.navigate(Routes.studioPhone(reel)) },
                        onOpenReels = { nav.navigate(Routes.REELS) },
                        onOpenStyles = { nav.navigate(Routes.STYLES) },
                        onOpenSearch = { nav.navigate(Routes.STUDIO_SEARCH) },
                        onOpenSettings = { nav.navigate(Routes.STUDIO_SETTINGS) },
                        onOpenPaywall = { nav.navigate(Routes.PAYWALL) },
                        onOpenStoryboard = { nav.navigate(Routes.STORYBOARD) },
                        onOpenReview = { reel, ride -> openReel(reel, ride) },
                    ) }
                }
                composable(Routes.STUDIO_FOR, arguments = listOf(navArgument("rideId") { type = NavType.StringType })) { entry ->
                    DarkRoute { com.ridetrack.app.studio.StudioHomeScreen(
                        onOwnWay = { nav.navigate(Routes.ownWay(it)) },
                        onOpenSaved = { ride, reel -> nav.navigate(Routes.savedReel(ride, reel, edit = true)) },
                        onOpenIdea = { ride, title, make -> nav.navigate(Routes.idea(ride, title, make)) },
                        onOpenPhone = { reel -> nav.navigate(Routes.studioPhone(reel)) },
                        onOpenReels = { nav.navigate(Routes.REELS) },
                        onOpenStyles = { nav.navigate(Routes.STYLES) },
                        onOpenSearch = { nav.navigate(Routes.STUDIO_SEARCH) },
                        onOpenSettings = { nav.navigate(Routes.STUDIO_SETTINGS) },
                        onOpenPaywall = { nav.navigate(Routes.PAYWALL) },
                        startRide = entry.arguments?.getString("rideId"),
                        onBack = { nav.popBackStack() },
                        onOpenStoryboard = { nav.navigate(Routes.STORYBOARD) },
                        onOpenReview = { reel, ride -> openReel(reel, ride) },
                    ) }
                }
                composable(Routes.RIDES_MAP) {
                    RidesMapScreen(onBack = { nav.popBackStack() }, onOpenRide = { nav.navigate(Routes.detail(it)) })
                }
                composable(
                    Routes.KEEP_MOVING,
                    arguments = listOf(
                        navArgument("auto") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("resume") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    // Dark like the other riding screens, whatever the phone's theme (its map is dark too).
                    DarkRoute { com.ridetrack.app.ui.keepmoving.KeepMovingScreen(
                        autoStartSeconds = entry.arguments?.getString("auto")?.toIntOrNull(),
                        resume = entry.arguments?.getString("resume") == "true",
                        onBack = { nav.popBackStack() },
                        onStarted = { nav.navigate(Routes.LIVE) { popUpTo(Routes.KEEP_MOVING) { inclusive = true }; launchSingleTop = true } },
                        onGuiding = { nav.navigate(Routes.KEEP_MOVING_NAV) { popUpTo(Routes.KEEP_MOVING) { inclusive = true }; launchSingleTop = true } },
                    ) }
                }
                composable(Routes.YOUR_ROADS) {
                    DarkRoute { com.ridetrack.app.ui.keepmoving.YourRoadsScreen(onBack = { nav.popBackStack() }) }
                }
                composable(Routes.KEEP_MOVING_NAV) {
                    DarkRoute { com.ridetrack.app.ui.keepmoving.KeepMovingNavScreen(
                        onRideScreen = { nav.navigate(Routes.LIVE) { launchSingleTop = true } },
                        onEnded = { nav.navigate(Routes.LIVE) { popUpTo(Routes.KEEP_MOVING_NAV) { inclusive = true }; launchSingleTop = true } },
                    ) }
                }
                composable(Routes.BIKE) {
                    BikeScreen(
                        onBack = { nav.popBackStack() },
                        onAddBike = { nav.navigate(Routes.bikeEdit()) },
                        onEditBike = { nav.navigate(Routes.bikeEdit(it)) },
                        onCalibrate = { nav.navigate(Routes.calibrate(it)) },
                    )
                }
                composable(Routes.PROFILE) {
                    ProfileScreen(
                        onOpenPage = { nav.navigate(Routes.profilePage(it)) },
                        onOpenBike = { nav.navigate(Routes.BIKE) { launchSingleTop = true } },
                    )
                }
                composable(Routes.PAYWALL) {
                    DarkRoute { com.ridetrack.app.ui.pro.PaywallScreen(onClose = { nav.popBackStack() }) }
                }
                composable(
                    Routes.RECENTLY_DELETED,
                    arguments = listOf(navArgument("rideId") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entry ->
                    RecentlyDeletedScreen(focusRideId = entry.arguments?.getString("rideId"), onBack = { nav.popBackStack() })
                }
                composable(Routes.HUD_SETTINGS) { HudSettingsScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.PROFILE_PAGE, arguments = listOf(navArgument("page") { type = NavType.StringType })) { entry ->
                    val page = ProfilePage.of(entry.arguments?.getString("page"))
                    if (page == null) {
                        LaunchedEffect(Unit) { nav.popBackStack() }
                    } else {
                        ProfilePageScreen(
                            page,
                            onBack = { nav.popBackStack() },
                            onOpenPage = { nav.navigate(Routes.profilePage(it)) },
                            onOpenHudSettings = { nav.navigate(Routes.HUD_SETTINGS) },
                            onOpenRecentlyDeleted = { nav.navigate(Routes.recentlyDeleted()) },
                            onOpenPaywall = { nav.navigate(Routes.PAYWALL) },
                        )
                    }
                }
                composable(
                    Routes.LIVE,
                    // The start button "opens up" into the live screen.
                    enterTransition = {
                        fadeIn(tween(300)) + scaleIn(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.92f)
                    },
                    exitTransition = { ExitTransition.None },
                ) {
                    DarkRoute { LiveRideScreen(
                        onRideSaved = { id ->
                            nav.navigate(Routes.summary(id)) { popUpTo(Routes.HOME) }
                        },
                        onExit = { nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } } },
                        onDirections = if (com.ridetrack.app.BuildConfig.TEST_BUILD && container.trafficLog.available) ({
                            when {
                                container.keepMoving.active.value -> nav.navigate(Routes.KEEP_MOVING_NAV) { launchSingleTop = true }
                                // Directions stopped this ride: straight back to this ride's destination.
                                container.keepMoving.resumeTo != null -> nav.navigate(Routes.keepMoving(resume = true)) { launchSingleTop = true }
                                else -> nav.navigate(Routes.keepMoving()) { launchSingleTop = true }
                            }
                        }) else null,
                    ) }
                }
                composable(
                    Routes.SUMMARY,
                    arguments = listOf(navArgument("rideId") { type = NavType.StringType }),
                    enterTransition = { fadeIn(tween(400)) },
                ) { entry ->
                    val id = entry.arguments?.getString("rideId").orEmpty()
                    RideSummaryScreen(
                        rideId = id,
                        onDone = { nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } } },
                        onOpenDetail = { nav.navigate(Routes.detail(id)) { popUpTo(Routes.HOME) } },
                        onShare = { nav.navigate(Routes.share(id)) },
                        onMakeReel = { nav.navigate(Routes.studioFor(id)) },
                        onOpenMoment = { nav.navigate(Routes.moments(id, it)) },
                        onOpenAchievements = { nav.navigate(Routes.profilePage(com.ridetrack.app.ui.profile.ProfilePage.ACHIEVEMENTS)) },
                    )
                }
                composable(Routes.DETAIL, arguments = listOf(navArgument("rideId") { type = NavType.StringType })) { entry ->
                    val id = entry.arguments?.getString("rideId").orEmpty()
                    RideDetailScreen(
                        rideId = id,
                        onBack = { nav.popBackStack() },
                        onShare = { nav.navigate(Routes.share(id)) },
                        onStudio = { nav.navigate(Routes.studioFor(id)) },
                        onOpenMoment = { nav.navigate(Routes.moments(id, it)) },
                    )
                }
                composable(
                    Routes.MOMENTS,
                    arguments = listOf(
                        navArgument("rideId") { type = NavType.StringType },
                        navArgument("momentId") { type = NavType.StringType },
                        navArgument("t") { type = NavType.LongType; defaultValue = -1L },
                    ),
                ) { entry ->
                    val rideId = entry.arguments?.getString("rideId").orEmpty()
                    DarkRoute {
                        MomentViewerScreen(
                            rideId = rideId,
                            startId = entry.arguments?.getString("momentId"),
                            startAtMs = entry.arguments?.getLong("t")?.takeIf { it >= 0 },
                            onBack = { nav.popBackStack() },
                            onShareMoment = { nav.navigate(Routes.momentShare(rideId, it)) },
                        )
                    }
                }
                composable(
                    Routes.MOMENT_SHARE,
                    arguments = listOf(
                        navArgument("rideId") { type = NavType.StringType },
                        navArgument("momentId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    DarkRoute {
                        MomentShareScreen(
                            rideId = entry.arguments?.getString("rideId").orEmpty(),
                            momentId = entry.arguments?.getString("momentId").orEmpty(),
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
                composable(Routes.REELS) {
                    DarkRoute {
                        com.ridetrack.app.studio.ReelsScreen(
                            onBack = { nav.popBackStack() },
                            onOpenReel = { ride, reel, edit -> if (edit) nav.navigate(Routes.savedReel(ride, reel, true)) else openReel(reel, ride) },
                            onOpenPhone = { reel, edit -> if (edit) nav.navigate(Routes.studioPhone(reel, true)) else openReel(reel, null) },
                            onStyle = { nav.navigate(Routes.STUDIO_STYLE) },
                            onSeries = { nav.navigate(Routes.series(it)) },
                            onSearch = { nav.navigate(Routes.search(com.ridetrack.app.search.Found.REEL)) },
                        )
                    }
                }
                composable(Routes.MAKE_MORE, arguments = listOf(navArgument("rideId") { type = NavType.StringType })) { entry ->
                    DarkRoute { com.ridetrack.app.studio.MakeMoreScreen(rideId = entry.arguments?.getString("rideId").orEmpty(), onBack = { nav.popBackStack() }) }
                }
                // Studio's "Search your clips" is the one search, on what was said.
                composable(Routes.STUDIO_SEARCH) {
                    DarkRoute { SearchRoute(nav, com.ridetrack.app.search.Found.SAID) }
                }
                composable(Routes.SEARCH, arguments = listOf(navArgument("scope") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                    val scope = entry.arguments?.getString("scope")?.let { n -> com.ridetrack.app.search.Found.entries.firstOrNull { it.name == n } }
                    SearchRoute(nav, scope)
                }
                composable(
                    Routes.REVIEW,
                    arguments = listOf(
                        navArgument("reel") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("ride") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    DarkRoute {
                        com.ridetrack.app.studio.ReviewScreen(
                            start = entry.arguments?.getString("reel"),
                            rideId = entry.arguments?.getString("ride"),
                            onBack = { nav.popBackStack() },
                            onChange = { p ->
                                val back = nav.previousBackStackEntry
                                if (back?.destination?.route == Routes.CHANGE && back.arguments?.getString("reel") == p.id) nav.popBackStack() else nav.navigate(Routes.change(p.id))
                            },
                        )
                    }
                }
                composable(Routes.SERIES, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                    DarkRoute {
                        com.ridetrack.app.studio.SeriesScreen(
                            id = entry.arguments?.getString("id").orEmpty(),
                            onBack = { nav.popBackStack() },
                            onOpenReel = { ride, reel -> openReel(reel, ride) },
                            onOpenPhone = { reel -> openReel(reel, null) },
                        )
                    }
                }
                composable(Routes.STORYBOARD) {
                    DarkRoute { com.ridetrack.app.studio.storyboard.StoryboardListScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.storyboardChat(it)) }, onGear = { nav.navigate(Routes.STORYBOARD_GEAR) }) }
                }
                composable(Routes.STORYBOARD_CHAT, arguments = listOf(navArgument("chatId") { type = NavType.StringType })) { entry ->
                    val id = entry.arguments?.getString("chatId").orEmpty()
                    DarkRoute {
                        com.ridetrack.app.studio.storyboard.StoryboardProjectScreen(
                            id, onBack = { nav.popBackStack() },
                            onFill = { reel, shot -> nav.navigate(Routes.storyboardFill(reel, shot)) },
                            onReadLines = { nav.navigate(Routes.storyboardLines(it)) },
                            onOpenTemplate = { nav.navigate(Routes.studioPhone(it, edit = true)) },
                            onPlay = { nav.navigate(Routes.storyboardPlay(it)) },
                            onShoot = { reel, shots -> nav.navigate(Routes.storyboardShoot(reel, shots)) },
                        )
                    }
                }
                composable(Routes.STORYBOARD_PLAY, arguments = listOf(navArgument("chatId") { type = NavType.StringType })) { entry ->
                    DarkRoute { com.ridetrack.app.studio.storyboard.AnimaticScreen(entry.arguments?.getString("chatId").orEmpty(), onBack = { nav.popBackStack() }) }
                }
                composable(Routes.STORYBOARD_SHOOT, arguments = listOf(navArgument("reelId") { type = NavType.StringType }, navArgument("shots") { type = NavType.StringType })) { entry ->
                    DarkRoute {
                        com.ridetrack.app.studio.storyboard.ShootModeScreen(
                            entry.arguments?.getString("reelId").orEmpty(),
                            entry.arguments?.getString("shots").orEmpty().split(',').filter { it.isNotBlank() },
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
                composable(Routes.STORYBOARD_LINES, arguments = listOf(navArgument("reelId") { type = NavType.StringType })) { entry ->
                    DarkRoute { com.ridetrack.app.studio.storyboard.VoiceLinesScreen(entry.arguments?.getString("reelId").orEmpty(), onBack = { nav.popBackStack() }) }
                }
                composable(Routes.STORYBOARD_GEAR) {
                    DarkRoute { com.ridetrack.app.studio.storyboard.GearScreen(onBack = { nav.popBackStack() }) }
                }
                composable(Routes.STORYBOARD_FILL, arguments = listOf(navArgument("reelId") { type = NavType.StringType }, navArgument("shotId") { type = NavType.StringType })) { entry ->
                    DarkRoute { com.ridetrack.app.studio.storyboard.FillScreen(entry.arguments?.getString("reelId").orEmpty(), entry.arguments?.getString("shotId").orEmpty(), onBack = { nav.popBackStack() }) }
                }
                composable(Routes.STUDIO_SETTINGS) {
                    DarkRoute { com.ridetrack.app.studio.StudioSettingsScreen(onBack = { nav.popBackStack() }) }
                }
                composable(Routes.IDEA_CHAT, arguments = listOf(navArgument("ride") { type = NavType.StringType }, navArgument("title") { type = NavType.StringType; defaultValue = "" })) { entry ->
                    DarkRoute {
                        com.ridetrack.app.studio.IdeaChatScreen(
                            rideId = entry.arguments?.getString("ride").orEmpty(),
                            title = entry.arguments?.getString("title").orEmpty(),
                            onBack = { nav.popBackStack() },
                            onEdit = { nav.navigate(Routes.idea(entry.arguments?.getString("ride").orEmpty(), entry.arguments?.getString("title").orEmpty(), false)) },
                            onWatch = { reel -> nav.navigate(Routes.review(reel, entry.arguments?.getString("ride"))) { popUpTo(Routes.IDEA_CHAT) { inclusive = true } } },
                        )
                    }
                }
                composable(Routes.CHANGE, arguments = listOf(navArgument("reel") { type = NavType.StringType })) { entry ->
                    DarkRoute {
                        com.ridetrack.app.studio.ChangeScreen(
                            reelId = entry.arguments?.getString("reel").orEmpty(),
                            onBack = { nav.popBackStack() },
                            onEdit = { p -> nav.navigate(p.rideId?.let { Routes.savedReel(it, p.id, edit = true) } ?: Routes.studioPhone(p.id, edit = true)) },
                            // Came here from Watch: go back to it, rather than stacking Watch, Reel page, Watch…
                            onWatch = { p -> if (nav.previousBackStackEntry?.destination?.route == Routes.REVIEW) nav.popBackStack() else nav.navigate(Routes.review(p.id, p.rideId)) },
                            onExport = { p -> nav.navigate(p.rideId?.let { Routes.savedReel(it, p.id) } ?: Routes.studioPhone(p.id)) },
                        )
                    }
                }
                composable(Routes.SERIES_LIST) {
                    DarkRoute { com.ridetrack.app.studio.SeriesListScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.series(it)) }) }
                }
                composable(Routes.STYLES) {
                    val video = androidx.compose.runtime.remember { com.ridetrack.app.studio.SharedStyleVideo.take() }
                    DarkRoute { com.ridetrack.app.studio.StylesScreen(onBack = { nav.popBackStack() }, sharedVideo = video) }
                }
                composable(Routes.STUDIO_STYLE) {
                    DarkRoute { com.ridetrack.app.studio.StyleScreen(onBack = { nav.popBackStack() }) }
                }
                composable(
                    Routes.STUDIO_PHONE,
                    arguments = listOf(
                        navArgument("reel") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("edit") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    DarkRoute {
                        com.ridetrack.app.studio.PhoneStudioScreen(reelId = entry.arguments?.getString("reel"), onBack = { nav.popBackStack() }, editNow = entry.arguments?.getString("edit") == "true", onUnlock = { nav.navigate(Routes.PAYWALL) })
                    }
                }
                composable(
                    Routes.SHARE,
                    arguments = listOf(
                        navArgument("rideId") { type = NavType.StringType },
                        navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("reel") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    DarkRoute {
                        ShareRideScreen(
                            rideId = entry.arguments?.getString("rideId").orEmpty(),
                            onBack = { nav.popBackStack() },
                            startMode = entry.arguments?.getString("mode"),
                        )
                    }
                }
                composable(
                    Routes.RIDE_STUDIO,
                    arguments = listOf(
                        navArgument("rideId") { type = NavType.StringType },
                        navArgument("reel") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("idea") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("make") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("edit") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("own") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    DarkRoute {
                        com.ridetrack.app.studio.RideStudioScreen(
                            rideId = entry.arguments?.getString("rideId").orEmpty(),
                            reelId = entry.arguments?.getString("reel"),
                            idea = entry.arguments?.getString("idea"),
                            makeNow = entry.arguments?.getString("make") == "true",
                            editNow = entry.arguments?.getString("edit") == "true",
                            ownWay = entry.arguments?.getString("own") == "true",
                            onBack = { nav.popBackStack() },
                            onUnlock = { nav.navigate(Routes.PAYWALL) },
                        )
                    }
                }
                composable(
                    Routes.BIKE_EDIT,
                    arguments = listOf(navArgument("bikeId") { type = NavType.StringType; nullable = true; defaultValue = null }),
                    enterTransition = { EnterTransition.None },
                ) { entry ->
                    BikeEditScreen(
                        bikeId = entry.arguments?.getString("bikeId"),
                        onDone = { nav.popBackStack() },
                    )
                }
                composable(Routes.CALIBRATE, arguments = listOf(navArgument("bikeId") { type = NavType.StringType })) { entry ->
                    CalibrationScreen(bikeId = entry.arguments?.getString("bikeId").orEmpty(), onDone = { nav.popBackStack() })
                }
                composable(Routes.OBD, arguments = listOf(navArgument("bikeId") { type = NavType.StringType })) { entry ->
                    com.ridetrack.app.ui.bike.ObdScreen(bikeId = entry.arguments?.getString("bikeId").orEmpty(), onBack = { nav.popBackStack() })
                }
                composable(Routes.FUEL, arguments = listOf(navArgument("bikeId") { type = NavType.StringType })) { entry ->
                    com.ridetrack.app.ui.bike.FuelScreen(bikeId = entry.arguments?.getString("bikeId").orEmpty(), onBack = { nav.popBackStack() })
                }
            }
            }
        }
    }
}

@Composable
private fun SearchRoute(nav: NavHostController, scope: com.ridetrack.app.search.Found?) {
    com.ridetrack.app.search.SearchScreen(
        scope = scope,
        onBack = { nav.popBackStack() },
        onOpenRide = { nav.navigate(Routes.detail(it)) },
        onOpenMoment = { ride, moment, at -> nav.navigate(Routes.moments(ride, moment, at)) },
        onOpenReel = { reel, ride -> nav.navigate(Routes.review(reel, ride)) },
    )
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun BottomBar(nav: NavHostController, current: String?) {
    Column {
        HorizontalDivider(thickness = 1.dp, color = RtColors.Hairline)
        NavigationBar(containerColor = RtColors.Background, tonalElevation = 0.dp) {
            tabs.forEach { tab ->
                val selected = current == tab.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { nav.switchTab(tab.route) },
                    icon = { Icon(tab.icon, contentDescription = null) },
                    label = { Text(tab.label, style = RtType.caption.copy(fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = RtColors.Primary,
                        selectedTextColor = RtColors.TextPrimary,
                        indicatorColor = RtColors.Primary.copy(alpha = 0.16f),
                        unselectedIconColor = RtColors.TextSecondary,
                        unselectedTextColor = RtColors.TextSecondary,
                    ),
                )
            }
        }
    }
}

/**
 * Riding and media screens: dark in every theme (true colours for photos and video, no glare
 * while riding), with light status-bar icons while shown.
 */
@Composable
private fun DarkRoute(content: @Composable () -> Unit) {
    val view = LocalView.current
    val appDark = LocalRtPalette.current.isDark
    DisposableEffect(appDark) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = !appDark
            bars?.isAppearanceLightNavigationBars = !appDark
        }
    }
    RideDark {
        Box(Modifier.fillMaxSize().background(DarkPalette.background)) { content() }
    }
}
