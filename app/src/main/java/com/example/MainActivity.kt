package com.example

import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import com.example.ui.components.KiraBottomDrawer
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.feedback.FeedbackCue
import com.example.core.model.TransferDirection
import com.example.core.model.TransferStatus
import com.example.core.model.formatBytes
import com.example.core.nfc.NfcPairingHelper
import com.example.core.network.LocalNetworkAccess
import com.example.core.service.ReceiveWidgetProvider
import com.example.core.service.ShareShortcutHelper
import com.example.core.util.DeviceFormFactor
import com.example.ui.components.AppLockOverlay
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.FloatingSpringBottomBar
import com.example.ui.components.ReceiveProgressDrawer
import com.example.ui.components.UpdatePopupDialog
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LaunchSplashScreen
import com.example.ui.screens.MeshChatScreen
import com.example.ui.screens.NfcSendScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.ReceiveScreen
import com.example.ui.screens.ReceiveViaLinkScreen
import com.example.ui.screens.SendScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpeedTestScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.screens.StorageBackupScreen
import com.example.ui.screens.SupportScreen
import com.example.ui.screens.TvHomeScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.FluxDropTheme
import com.example.ui.viewmodel.FluxDropViewModel
import java.util.Locale

sealed class FluxDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    data object Receive : FluxDestination("receive", R.string.nav_receive, Icons.Rounded.Wifi, Icons.Outlined.Wifi, "nav_receive")
    data object Send : FluxDestination("send", R.string.nav_send, Icons.AutoMirrored.Rounded.Send, Icons.AutoMirrored.Outlined.Send, "nav_send")
    data object Mesh : FluxDestination("mesh", R.string.nav_mesh, Icons.Rounded.Hub, Icons.Outlined.Hub, "nav_mesh")
    data object Settings : FluxDestination("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")

    companion object {
        // Computed getter avoids Kotlin sealed-class static init returning nulls.
        val all: List<FluxDestination>
            get() = listOf(Receive, Send, Mesh, Settings)
    }
}

private const val ROUTE_RECEIVE_LINK = "receive_via_link"
private const val ROUTE_HISTORY = "history"
private const val ROUTE_VAULT = "vault"
private const val ROUTE_STATS = "stats"
private const val ROUTE_SUPPORT = "support"
private const val ROUTE_STORAGE_BACKUP = "storage_backup"
private const val ROUTE_RADAR = "radar"
private const val ROUTE_SPEED_TEST = "speed_test"
private const val ROUTE_NFC_SEND = "nfc_send"

private enum class AppLaunchStage { SPLASH, ONBOARDING, MAIN }

class MainActivity : ComponentActivity() {

    private var pendingShareIntent by mutableStateOf<Intent?>(null)
    private var pendingWidgetRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingShareIntent = intent
        pendingWidgetRoute = intent?.getStringExtra(ReceiveWidgetProvider.EXTRA_TARGET_ROUTE)
            ?: if (!intent?.getStringExtra(ShareShortcutHelper.EXTRA_TARGET_FINGERPRINT).isNullOrBlank()) "send" else null

        setContent {
            val fluxViewModel: FluxDropViewModel = viewModel()
            val settings by fluxViewModel.settings.collectAsStateWithLifecycle()
            val settingsLoaded by fluxViewModel.settingsLoaded.collectAsStateWithLifecycle()
            var splashDone by remember { mutableStateOf(false) }

            LaunchedEffect(pendingShareIntent) {
                pendingShareIntent?.let { incoming ->
                    consumeShareIntent(incoming, fluxViewModel)
                    pendingShareIntent = null
                }
            }

            // Apply reactive runtime locale override so every stringResource() updates immediately
            val activeLocaleCode = settings.language.code
            val targetLocale = remember(activeLocaleCode) {
                if (activeLocaleCode == "system") {
                    android.content.res.Resources.getSystem().configuration.locales.get(0) ?: Locale.getDefault()
                } else {
                    Locale.forLanguageTag(activeLocaleCode)
                }
            }
            val localizedConfiguration = remember(baseContext, targetLocale) {
                android.content.res.Configuration(baseContext.resources.configuration).apply {
                    setLocale(targetLocale)
                    setLayoutDirection(targetLocale)
                }
            }
            val localizedContext = remember(this@MainActivity, localizedConfiguration) {
                val resCtx = createConfigurationContext(localizedConfiguration)
                object : android.content.ContextWrapper(this@MainActivity) {
                    override fun getResources(): android.content.res.Resources = resCtx.resources
                    override fun getAssets(): android.content.res.AssetManager = resCtx.assets
                }
            }
            LaunchedEffect(targetLocale, settingsLoaded) {
                if (!settingsLoaded) return@LaunchedEffect
                Locale.setDefault(targetLocale)
                val appCfg = android.content.res.Configuration(resources.configuration).apply {
                    setLocale(targetLocale)
                    setLayoutDirection(targetLocale)
                }
                @Suppress("DEPRECATION")
                resources.updateConfiguration(appCfg, resources.displayMetrics)
            }

            val isTelevision = remember(this@MainActivity) {
                DeviceFormFactor.isTelevision(this@MainActivity)
            }
            val stage = when {
                !splashDone || !settingsLoaded -> AppLaunchStage.SPLASH
                !settings.onboardingCompleted && !isTelevision -> AppLaunchStage.ONBOARDING
                else -> AppLaunchStage.MAIN
            }

            var appLocked by remember { mutableStateOf(false) }
            var lastBackgroundMs by remember { mutableStateOf(0L) }
            val appLifecycleOwner = LocalLifecycleOwner.current

            LaunchedEffect(settingsLoaded, settings.appLockEnabled, settings.appLockPinHash) {
                if (settingsLoaded && settings.appLockEnabled && settings.appLockPinHash.isNotBlank() && lastBackgroundMs == 0L) {
                    appLocked = true
                }
            }

            DisposableEffect(appLifecycleOwner, settings.appLockEnabled, settings.appLockPinHash, settings.appLockTimeoutSeconds) {
                val observer = LifecycleEventObserver { _, event ->
                    val lockActive = settings.appLockEnabled && settings.appLockPinHash.isNotBlank()
                    if (!lockActive) return@LifecycleEventObserver
                    when (event) {
                        Lifecycle.Event.ON_STOP -> lastBackgroundMs = System.currentTimeMillis()
                        Lifecycle.Event.ON_START -> {
                            if (lastBackgroundMs > 0L) {
                                val elapsedSec = (System.currentTimeMillis() - lastBackgroundMs) / 1000L
                                if (elapsedSec >= settings.appLockTimeoutSeconds) {
                                    appLocked = true
                                }
                            }
                        }
                        else -> {}
                    }
                }
                appLifecycleOwner.lifecycle.addObserver(observer)
                onDispose { appLifecycleOwner.lifecycle.removeObserver(observer) }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
            ) {
                key(targetLocale.toLanguageTag()) {
                    FluxDropTheme(
                        themePreference = settings.themePreference,
                        accentPalette = settings.accentPalette,
                    ) {
                        AnimatedContent(
                            targetState = stage,
                            transitionSpec = {
                                (fadeIn(tween(260)) + scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = FastOutSlowInEasing))) togetherWith
                                    (fadeOut(tween(180)) + scaleOut(targetScale = 1.02f, animationSpec = tween(180)))
                            },
                            label = "launch_stage",
                        ) { currentStage ->
                            when (currentStage) {
                                AppLaunchStage.SPLASH -> LaunchSplashScreen(
                                    animate = settings.animationsEnabled,
                                    onFinished = { splashDone = true },
                                )
                                AppLaunchStage.ONBOARDING -> OnboardingScreen(
                                    viewModel = fluxViewModel,
                                    settings = settings,
                                    onFinish = { fluxViewModel.setOnboardingCompleted(true) },
                                )
                                AppLaunchStage.MAIN -> {
                                    if (appLocked && settings.appLockEnabled && settings.appLockPinHash.isNotBlank()) {
                                        AppLockOverlay(
                                            settings = settings,
                                            onUnlocked = {
                                                appLocked = false
                                                lastBackgroundMs = System.currentTimeMillis()
                                            },
                                        )
                                    } else {
                                        FluxDropApp(
                                            fluxViewModel = fluxViewModel,
                                            pendingRoute = pendingWidgetRoute,
                                            onRouteConsumed = { pendingWidgetRoute = null },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingShareIntent = intent
        val widgetRoute = intent.getStringExtra(ReceiveWidgetProvider.EXTRA_TARGET_ROUTE)
        if (!widgetRoute.isNullOrBlank()) {
            pendingWidgetRoute = widgetRoute
        } else if (!intent.getStringExtra(ShareShortcutHelper.EXTRA_TARGET_FINGERPRINT).isNullOrBlank()) {
            pendingWidgetRoute = "send"
        }
    }

    private fun consumeShareIntent(intent: Intent, viewModel: FluxDropViewModel) {
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (uri != null) viewModel.addPickedUris(listOf(uri))
                else if (!text.isNullOrBlank()) viewModel.addTextNoteToQueue(text)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!uris.isNullOrEmpty()) viewModel.addPickedUris(uris)
            }
            Intent.ACTION_VIEW -> {
                val dataStr = intent.dataString.orEmpty()
                if (dataStr.startsWith("kiradrop://", ignoreCase = true)) {
                    viewModel.handlePairingLink(dataStr)
                }
            }
            NfcAdapter.ACTION_NDEF_DISCOVERED -> {
                NfcPairingHelper.extractPairingLink(intent)?.let { link ->
                    viewModel.handlePairingLink(link)
                }
            }
        }
    }
}

@Composable
private fun FluxDropApp(
    fluxViewModel: FluxDropViewModel,
    pendingRoute: String? = null,
    onRouteConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: FluxDestination.Receive.route
    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        val validRoute = when (route) {
            "send" -> FluxDestination.Send.route
            "mesh" -> FluxDestination.Mesh.route
            "settings" -> FluxDestination.Settings.route
            "receive" -> FluxDestination.Receive.route
            else -> null
        }
        if (validRoute != null && currentRoute != validRoute) {
            navController.navigate(validRoute) {
                popUpTo(FluxDestination.Receive.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
        onRouteConsumed()
    }
    val showBottomChrome = currentRoute in setOf(
        FluxDestination.Receive.route,
        FluxDestination.Send.route,
        FluxDestination.Mesh.route,
        FluxDestination.Settings.route,
    )

    val settings by fluxViewModel.settings.collectAsStateWithLifecycle()
    val fingerprint by fluxViewModel.fingerprint.collectAsStateWithLifecycle()
    val localIp by fluxViewModel.localIp.collectAsStateWithLifecycle()
    val activePort by fluxViewModel.activePort.collectAsStateWithLifecycle()
    val queuedItems by fluxViewModel.queuedItems.collectAsStateWithLifecycle()
    val peers by fluxViewModel.discoveredPeers.collectAsStateWithLifecycle()
    val trustedPeers by fluxViewModel.trustedPeers.collectAsStateWithLifecycle()
    val meshMessages by fluxViewModel.meshMessages.collectAsStateWithLifecycle()
    val pendingMeshQueue by fluxViewModel.pendingMeshQueue.collectAsStateWithLifecycle()
    val typingPeers by fluxViewModel.typingPeers.collectAsStateWithLifecycle()
    val bleNearbyCount by fluxViewModel.bleNearbyCount.collectAsStateWithLifecycle()
    val selectedSwarmIds by fluxViewModel.selectedSwarmIds.collectAsStateWithLifecycle()
    val isRecordingVoice by fluxViewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val playingVoicePath by fluxViewModel.playingVoicePath.collectAsStateWithLifecycle()
    val isDictating by fluxViewModel.isDictating.collectAsStateWithLifecycle()
    val dictationPartial by fluxViewModel.dictationPartial.collectAsStateWithLifecycle()
    val peerPreferences by fluxViewModel.peerPreferences.collectAsStateWithLifecycle()
    val meshChannels by fluxViewModel.meshChannels.collectAsStateWithLifecycle()
    val clipboardHistory by fluxViewModel.clipboardHistory.collectAsStateWithLifecycle()
    val vaultItems by fluxViewModel.vaultItems.collectAsStateWithLifecycle()
    val wifiDirectState by fluxViewModel.wifiDirectState.collectAsStateWithLifecycle()
    val unreadMeshCount by fluxViewModel.unreadMeshCount.collectAsStateWithLifecycle()
    val speedHistory by fluxViewModel.speedHistory.collectAsStateWithLifecycle()
    val visibilityRemainingSec by fluxViewModel.visibilityRemainingSec.collectAsStateWithLifecycle()
    val isAddingManual by fluxViewModel.isAddingManualPeer.collectAsStateWithLifecycle()
    val isAutoScanning by fluxViewModel.isAutoScanning.collectAsStateWithLifecycle()
    val hasLocalNetworkPermission by fluxViewModel.hasLocalNetworkPermission.collectAsStateWithLifecycle()
    val isServerRunning by fluxViewModel.isServerRunning.collectAsStateWithLifecycle()
    val serverError by fluxViewModel.serverError.collectAsStateWithLifecycle()
    val pendingIncoming by fluxViewModel.pendingIncoming.collectAsStateWithLifecycle()
    val activeTransfers by fluxViewModel.activeTransfers.collectAsStateWithLifecycle()
    val history by fluxViewModel.history.collectAsStateWithLifecycle()
    val bannerMessage by fluxViewModel.bannerMessage.collectAsStateWithLifecycle()
    val updateState by fluxViewModel.updateState.collectAsStateWithLifecycle()
    val showUpdatePopup by fluxViewModel.showUpdatePopup.collectAsStateWithLifecycle()
    val geohashRelayStates by fluxViewModel.geohashRelayStates.collectAsStateWithLifecycle()
    val callState by fluxViewModel.callState.collectAsStateWithLifecycle()
    val localVideoTrack by fluxViewModel.localVideoTrack.collectAsStateWithLifecycle()
    val remoteVideoTrack by fluxViewModel.remoteVideoTrack.collectAsStateWithLifecycle()
    val walkieLiveState by fluxViewModel.walkieLiveState.collectAsStateWithLifecycle()
    val showWalkieScreen by fluxViewModel.showWalkieScreen.collectAsStateWithLifecycle()
    val walkieTargetChannel by fluxViewModel.walkieTargetChannel.collectAsStateWithLifecycle()
    val walkieTargetFp by fluxViewModel.walkieTargetFp.collectAsStateWithLifecycle()
    val walkieTargetLabel by fluxViewModel.walkieTargetLabel.collectAsStateWithLifecycle()
    val previewTarget by fluxViewModel.previewTarget.collectAsStateWithLifecycle()
    val pinPrompt by fluxViewModel.pinPrompt.collectAsStateWithLifecycle()
    val failedTransfers by fluxViewModel.failedTransfers.collectAsStateWithLifecycle()
    val peerCustomLabels by fluxViewModel.peerCustomLabels.collectAsStateWithLifecycle()
    val scheduledDrops by fluxViewModel.scheduledDrops.collectAsStateWithLifecycle()
    val expiringShareLinks by fluxViewModel.expiringShareLinks.collectAsStateWithLifecycle()
    val quickSnippets by fluxViewModel.quickSnippets.collectAsStateWithLifecycle()
    val selfDestructTargets by fluxViewModel.selfDestructTargets.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val localNetworkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        fluxViewModel.onLocalNetworkPermissionResult(granted)
    }
    val requestLocalNetwork: () -> Unit = {
        if (LocalNetworkAccess.isRequiredOnThisOs()) {
            localNetworkLauncher.launch(LocalNetworkAccess.PERMISSION)
        } else {
            fluxViewModel.onLocalNetworkPermissionResult(true)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                fluxViewModel.syncLocalNetworkPermission()
                fluxViewModel.resumePendingUpdateInstall()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            fluxViewModel.clearBanner()
        }
    }

    var dismissedIncomingId by remember { mutableStateOf<String?>(null) }
    var trackedReceiveSessionId by remember { mutableStateOf<String?>(null) }
    var minimizedReceiveSessionIds by remember { mutableStateOf(setOf<String>()) }
    var doneReceiveSessionIds by remember { mutableStateOf(setOf<String>()) }
    var initialReceiveIds by remember { mutableStateOf<Set<String>?>(null) }

    LaunchedEffect(pendingIncoming.map { it.sessionId }) {
        if (dismissedIncomingId != null && pendingIncoming.none { it.sessionId == dismissedIncomingId }) {
            dismissedIncomingId = null
        }
    }

    LaunchedEffect(activeTransfers) {
        val receiveTransfers = activeTransfers.filter { it.direction == TransferDirection.RECEIVE }
        if (initialReceiveIds == null) {
            initialReceiveIds = receiveTransfers
                .filter { it.status == TransferStatus.COMPLETED || it.status == TransferStatus.FAILED || it.status == TransferStatus.CANCELLED }
                .map { it.id }
                .toSet()
        }
        val seed = initialReceiveIds.orEmpty()
        val liveOrNew = receiveTransfers.filter { it.id !in seed }
        val activeCandidate = liveOrNew
            .filter {
                (it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAUSED) &&
                    it.sessionId !in minimizedReceiveSessionIds &&
                    it.sessionId !in doneReceiveSessionIds
            }
            .maxByOrNull { it.startedAtMs }
        val completedCandidate = liveOrNew
            .filter {
                it.status == TransferStatus.COMPLETED &&
                    it.sessionId !in minimizedReceiveSessionIds &&
                    it.sessionId !in doneReceiveSessionIds
            }
            .maxByOrNull { it.startedAtMs }

        val currentSessionStillTracked = trackedReceiveSessionId?.let { sid ->
            sid !in minimizedReceiveSessionIds &&
                sid !in doneReceiveSessionIds &&
                receiveTransfers.any { it.sessionId == sid && it.status != TransferStatus.CANCELLED }
        } == true

        if (activeCandidate != null && !currentSessionStillTracked) {
            trackedReceiveSessionId = activeCandidate.sessionId
        } else if (completedCandidate != null && !currentSessionStillTracked) {
            trackedReceiveSessionId = completedCandidate.sessionId
        } else if (!currentSessionStillTracked && trackedReceiveSessionId != null) {
            trackedReceiveSessionId = null
        }
    }

    fun navigateTab(route: String) {
        if (currentRoute != route) {
            fluxViewModel.playCue(FeedbackCue.TAP)
            navController.navigate(route) {
                popUpTo(FluxDestination.Receive.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val appCtx = LocalContext.current
    val isTv = remember(appCtx) { DeviceFormFactor.isTelevision(appCtx) }
    var useFullUiOnTv by remember { mutableStateOf(false) }

    if (isTv && !useFullUiOnTv) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { tvPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(tvPadding)) {
                TvHomeScreen(
                    viewModel = fluxViewModel,
                    settings = settings,
                    localIp = localIp,
                    activePort = activePort,
                    fingerprint = fingerprint,
                    isServerRunning = isServerRunning,
                    pendingRequests = pendingIncoming,
                    activeTransfers = activeTransfers,
                    peers = peers,
                    queuedItems = queuedItems,
                    history = history,
                    onOpenFullUi = { useFullUiOnTv = true },
                )
            }
        }
    } else {
        androidx.activity.compose.BackHandler(enabled = isTv && useFullUiOnTv && currentRoute == FluxDestination.Receive.route) {
            useFullUiOnTv = false
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            val useDualPane = maxWidth >= 840.dp
            val showFloatingDock = !useRail && showBottomChrome && !imeVisible
            var dockVisible by remember { mutableStateOf(true) }
            var scrollAccum by remember { mutableFloatStateOf(0f) }

            LaunchedEffect(currentRoute, showFloatingDock) {
                dockVisible = true
                scrollAccum = 0f
            }

            val dockScrollConnection = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        val dy = available.y
                        if (dy < -2f) {
                            scrollAccum = (scrollAccum + dy).coerceAtLeast(-96f)
                            if (scrollAccum <= -38f) dockVisible = false
                        } else if (dy > 2f) {
                            scrollAccum = (scrollAccum + dy).coerceAtMost(96f)
                            if (scrollAccum >= 22f) dockVisible = true
                        }
                        return Offset.Zero
                    }
                }
            }

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = if (showFloatingDock) 86.dp else 12.dp),
                    )
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                ) {
                    if (useRail && showBottomChrome) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            Spacer(Modifier.width(4.dp))
                            FluxDestination.all.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTab(dest.route) },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .nestedScroll(dockScrollConnection),
                    ) {
                        val tabOrder = remember {
                            FluxDestination.all.mapIndexed { i, d -> d.route to i }.toMap()
                        }
                        NavHost(
                            navController = navController,
                            startDestination = FluxDestination.Receive.route,
                            enterTransition = {
                                val fromIdx = tabOrder[initialState.destination.route]
                                val toIdx = tabOrder[targetState.destination.route]
                                val dir = when {
                                    fromIdx != null && toIdx != null -> if (toIdx >= fromIdx) 1 else -1
                                    else -> 1
                                }
                                slideInHorizontally(
                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                    initialOffsetX = { (it * 0.14f * dir).toInt() },
                                ) + fadeIn(tween(220))
                            },
                            exitTransition = {
                                val fromIdx = tabOrder[initialState.destination.route]
                                val toIdx = tabOrder[targetState.destination.route]
                                val dir = when {
                                    fromIdx != null && toIdx != null -> if (toIdx >= fromIdx) -1 else 1
                                    else -> -1
                                }
                                slideOutHorizontally(
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                    targetOffsetX = { (it * 0.10f * dir).toInt() },
                                ) + fadeOut(tween(160))
                            },
                            popEnterTransition = {
                                slideInHorizontally(
                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                    initialOffsetX = { -(it * 0.12f).toInt() },
                                ) + fadeIn(tween(200))
                            },
                            popExitTransition = {
                                slideOutHorizontally(
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                    targetOffsetX = { (it * 0.16f).toInt() },
                                ) + fadeOut(tween(160))
                            },
                        ) {
                            composable(FluxDestination.Receive.route) {
                                ReceiveScreen(
                                    viewModel = fluxViewModel,
                                    settings = settings,
                                    fingerprint = fingerprint,
                                    localIp = localIp,
                                    activePort = activePort,
                                    isServerRunning = isServerRunning,
                                    serverError = serverError,
                                    pendingRequests = pendingIncoming,
                                    activeTransfers = activeTransfers,
                                    speedHistory = speedHistory,
                                    visibilityRemainingSec = visibilityRemainingSec,
                                    peerCount = peers.size,
                                    isAutoScanning = isAutoScanning,
                                    hasLocalNetworkPermission = hasLocalNetworkPermission,
                                    onRequestLocalNetwork = requestLocalNetwork,
                                    onOpenHistory = { navController.navigate(ROUTE_HISTORY) },
                                    onOpenReceiveViaLink = { navController.navigate(ROUTE_RECEIVE_LINK) },
                                )
                            }
                            composable(FluxDestination.Send.route) {
                                if (useDualPane) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        SendScreen(
                                            viewModel = fluxViewModel,
                                            settings = settings,
                                            localIp = localIp,
                                            activePort = activePort,
                                            queuedItems = queuedItems,
                                            peers = peers,
                                            trustedPeers = trustedPeers,
                                            isAddingManual = isAddingManual,
                                            selectedSwarmIds = selectedSwarmIds,
                                            failedTransfers = failedTransfers,
                                            peerCustomLabels = peerCustomLabels,
                                            scheduledDrops = scheduledDrops,
                                            isAutoScanning = isAutoScanning,
                                            hasLocalNetworkPermission = hasLocalNetworkPermission,
                                            onRequestLocalNetwork = requestLocalNetwork,
                                            quickSnippets = quickSnippets,
                                            onOpenRadar = { navController.navigate(ROUTE_RADAR) },
                                            onOpenNfcSend = { navController.navigate(ROUTE_NFC_SEND) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        MeshChatScreen(
                                            viewModel = fluxViewModel,
                                            messages = meshMessages,
                                            peers = peers,
                                            selfAlias = settings.deviceAlias,
                                            pendingQueueCount = pendingMeshQueue.size,
                                            bleNearbyCount = bleNearbyCount,
                                            sharedClipboardEnabled = settings.sharedClipboardSync,
                                            trustedPeers = trustedPeers,
                                            isRecordingVoice = isRecordingVoice,
                                            playingVoicePath = playingVoicePath,
                                            isDictating = isDictating,
                                            dictationPartial = dictationPartial,
                                            peerPreferences = peerPreferences,
                                            meshChannels = meshChannels,
                                            clipboardHistory = clipboardHistory,
                                            typingPeers = typingPeers,
                                            selfFingerprint = fingerprint,
                                            quickSnippets = quickSnippets,
                                            walkieAutoPlay = settings.walkieAutoPlay,
                                            geohashRelayStates = geohashRelayStates,
                                            geohashRelayUrl = settings.geohashRelayUrl,
                                            bottomDockPadding = 12.dp,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                } else {
                                    SendScreen(
                                        viewModel = fluxViewModel,
                                        settings = settings,
                                        localIp = localIp,
                                        activePort = activePort,
                                        queuedItems = queuedItems,
                                        peers = peers,
                                        trustedPeers = trustedPeers,
                                        isAddingManual = isAddingManual,
                                        selectedSwarmIds = selectedSwarmIds,
                                        failedTransfers = failedTransfers,
                                        peerCustomLabels = peerCustomLabels,
                                        scheduledDrops = scheduledDrops,
                                        isAutoScanning = isAutoScanning,
                                        hasLocalNetworkPermission = hasLocalNetworkPermission,
                                        onRequestLocalNetwork = requestLocalNetwork,
                                        quickSnippets = quickSnippets,
                                        onOpenRadar = { navController.navigate(ROUTE_RADAR) },
                                        onOpenNfcSend = { navController.navigate(ROUTE_NFC_SEND) },
                                    )
                                }
                            }
                            composable(FluxDestination.Mesh.route) {
                                if (useDualPane) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        SendScreen(
                                            viewModel = fluxViewModel,
                                            settings = settings,
                                            localIp = localIp,
                                            activePort = activePort,
                                            queuedItems = queuedItems,
                                            peers = peers,
                                            trustedPeers = trustedPeers,
                                            isAddingManual = isAddingManual,
                                            selectedSwarmIds = selectedSwarmIds,
                                            failedTransfers = failedTransfers,
                                            peerCustomLabels = peerCustomLabels,
                                            scheduledDrops = scheduledDrops,
                                            isAutoScanning = isAutoScanning,
                                            hasLocalNetworkPermission = hasLocalNetworkPermission,
                                            onRequestLocalNetwork = requestLocalNetwork,
                                            quickSnippets = quickSnippets,
                                            onOpenRadar = { navController.navigate(ROUTE_RADAR) },
                                            onOpenNfcSend = { navController.navigate(ROUTE_NFC_SEND) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        MeshChatScreen(
                                            viewModel = fluxViewModel,
                                            messages = meshMessages,
                                            peers = peers,
                                            selfAlias = settings.deviceAlias,
                                            pendingQueueCount = pendingMeshQueue.size,
                                            bleNearbyCount = bleNearbyCount,
                                            sharedClipboardEnabled = settings.sharedClipboardSync,
                                            trustedPeers = trustedPeers,
                                            isRecordingVoice = isRecordingVoice,
                                            playingVoicePath = playingVoicePath,
                                            isDictating = isDictating,
                                            dictationPartial = dictationPartial,
                                            peerPreferences = peerPreferences,
                                            meshChannels = meshChannels,
                                            clipboardHistory = clipboardHistory,
                                            typingPeers = typingPeers,
                                            selfFingerprint = fingerprint,
                                            quickSnippets = quickSnippets,
                                            walkieAutoPlay = settings.walkieAutoPlay,
                                            geohashRelayStates = geohashRelayStates,
                                            geohashRelayUrl = settings.geohashRelayUrl,
                                            bottomDockPadding = 12.dp,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                } else {
                                    MeshChatScreen(
                                        viewModel = fluxViewModel,
                                        messages = meshMessages,
                                        peers = peers,
                                        selfAlias = settings.deviceAlias,
                                        pendingQueueCount = pendingMeshQueue.size,
                                        bleNearbyCount = bleNearbyCount,
                                        sharedClipboardEnabled = settings.sharedClipboardSync,
                                        trustedPeers = trustedPeers,
                                        isRecordingVoice = isRecordingVoice,
                                        playingVoicePath = playingVoicePath,
                                        isDictating = isDictating,
                                        dictationPartial = dictationPartial,
                                        peerPreferences = peerPreferences,
                                        meshChannels = meshChannels,
                                        clipboardHistory = clipboardHistory,
                                        typingPeers = typingPeers,
                                        selfFingerprint = fingerprint,
                                        quickSnippets = quickSnippets,
                                        walkieAutoPlay = settings.walkieAutoPlay,
                                        geohashRelayStates = geohashRelayStates,
                                        geohashRelayUrl = settings.geohashRelayUrl,
                                        bottomDockPadding = if (!useRail && showBottomChrome) 96.dp else 12.dp,
                                    )
                                }
                            }
                            composable(FluxDestination.Settings.route) {
                                SettingsScreen(
                                    viewModel = fluxViewModel,
                                    settings = settings,
                                    activePort = activePort,
                                    isServerRunning = isServerRunning,
                                    hasLocalNetworkPermission = hasLocalNetworkPermission,
                                    onRequestLocalNetwork = requestLocalNetwork,
                                    onOpenVault = { navController.navigate(ROUTE_VAULT) },
                                    onOpenStats = { navController.navigate(ROUTE_STATS) },
                                    onOpenStorageBackup = { navController.navigate(ROUTE_STORAGE_BACKUP) },
                                    onOpenSupport = { navController.navigate(ROUTE_SUPPORT) },
                                    onOpenRadar = { navController.navigate(ROUTE_RADAR) },
                                    onOpenSpeedTest = { navController.navigate(ROUTE_SPEED_TEST) },
                                    onOpenNfcSend = { navController.navigate(ROUTE_NFC_SEND) },
                                    peers = peers,
                                    bottomDockPadding = if (!useRail && showBottomChrome) 112.dp else 24.dp,
                                )
                            }
                            composable(ROUTE_RECEIVE_LINK) {
                                ReceiveViaLinkScreen(
                                    viewModel = fluxViewModel,
                                    settings = settings,
                                    fingerprint = fingerprint,
                                    localIp = localIp,
                                    activePort = activePort,
                                    wifiDirectState = wifiDirectState,
                                    expiringLinks = expiringShareLinks,
                                    queuedItems = queuedItems,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable(ROUTE_HISTORY) {
                                HistoryScreen(
                                    viewModel = fluxViewModel,
                                    records = history,
                                    onBack = { navController.popBackStack() },
                                    onOpenStats = { navController.navigate(ROUTE_STATS) },
                                    selfDestructTargets = selfDestructTargets,
                                )
                            }
                            composable(ROUTE_STATS) {
                                StatsScreen(
                                    records = history,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable(ROUTE_VAULT) {
                                VaultScreen(
                                    viewModel = fluxViewModel,
                                    settings = settings,
                                    vaultItems = vaultItems,
                                    peers = peers,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable(ROUTE_SUPPORT) {
                                SupportScreen(
                                    onBack = { navController.popBackStack() },
                                    onShowMessage = { msg -> fluxViewModel.showBanner(msg) },
                                )
                            }
                            composable(ROUTE_STORAGE_BACKUP) {
                                StorageBackupScreen(
                                    viewModel = fluxViewModel,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable(ROUTE_RADAR) {
                                RadarScreen(
                                    peers = peers,
                                    bleNearbyCount = bleNearbyCount,
                                    queuedCount = queuedItems.size,
                                    onBack = { navController.popBackStack() },
                                    onRescan = { fluxViewModel.refreshNetwork() },
                                    onSendToPeer = { peer -> fluxViewModel.sendToPeer(peer) },
                                )
                            }
                            composable(ROUTE_SPEED_TEST) {
                                SpeedTestScreen(
                                    peers = peers,
                                    onBack = { navController.popBackStack() },
                                    onRescan = { fluxViewModel.refreshNetwork() },
                                )
                            }
                            composable(ROUTE_NFC_SEND) {
                                NfcSendScreen(
                                    settings = settings,
                                    localIp = localIp,
                                    activePort = activePort,
                                    fingerprint = fingerprint,
                                    queuedItems = queuedItems,
                                    onBack = { navController.popBackStack() },
                                    onTagRead = { link -> fluxViewModel.handlePairingLink(link, autoSendQueue = queuedItems.isNotEmpty()) },
                                    onShowMessage = { msg -> fluxViewModel.showBanner(msg) },
                                )
                            }
                        }
                    }
                }
            }

            if (showFloatingDock) {
                FloatingSpringBottomBar(
                    destinations = FluxDestination.all,
                    currentRoute = currentRoute,
                    badgeCountFor = { dest ->
                        when (dest) {
                            FluxDestination.Receive -> pendingIncoming.size
                            FluxDestination.Send -> queuedItems.size
                            FluxDestination.Mesh -> unreadMeshCount
                            else -> 0
                        }
                    },
                    onSelect = { route ->
                        dockVisible = true
                        navigateTab(route)
                    },
                    visible = dockVisible,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
    }

    val activeIncoming = pendingIncoming.firstOrNull()
    if (!(isTv && !useFullUiOnTv) && activeIncoming != null && activeIncoming.sessionId != dismissedIncomingId) {
        KiraBottomDrawer(
            onDismissRequest = { dismissedIncomingId = activeIncoming.sessionId },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = if (activeIncoming.files.size == 1) "Incoming file"
                    else "Incoming ${activeIncoming.files.size} files",
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${activeIncoming.senderAlias} wants to send you files",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${activeIncoming.senderModel} · ${activeIncoming.senderIp} · ${formatBytes(activeIncoming.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            activeIncoming.files.take(4).forEach { file ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = file.fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = formatBytes(file.size),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (activeIncoming.files.size > 4) {
                                Text(
                                    text = "+${activeIncoming.files.size - 4} more file(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (pendingIncoming.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "1 of ${pendingIncoming.size} incoming requests waiting",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                dismissedIncomingId = null
                                fluxViewModel.respondIncoming(activeIncoming.sessionId, false)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("global_decline_incoming_button"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Decline")
                        }
                        Button(
                            onClick = {
                                val acceptedSessionId = activeIncoming.sessionId
                                dismissedIncomingId = null
                                minimizedReceiveSessionIds = minimizedReceiveSessionIds - acceptedSessionId
                                doneReceiveSessionIds = doneReceiveSessionIds - acceptedSessionId
                                trackedReceiveSessionId = acceptedSessionId
                                fluxViewModel.respondIncoming(acceptedSessionId, true)
                                if (currentRoute != FluxDestination.Receive.route) {
                                    navigateTab(FluxDestination.Receive.route)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("global_accept_incoming_button"),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Accept")
                        }
                    }
                }
            },
            confirmButton = {},
        )
    }

    val receiveDrawerSessionId = trackedReceiveSessionId
    val receiveDrawerTransfers = remember(activeTransfers, receiveDrawerSessionId) {
        if (receiveDrawerSessionId.isNullOrBlank()) emptyList()
        else activeTransfers
            .filter { it.direction == TransferDirection.RECEIVE && it.sessionId == receiveDrawerSessionId && it.status != TransferStatus.CANCELLED }
            .sortedBy { it.startedAtMs }
    }
    if (
        !(isTv && !useFullUiOnTv) &&
        (activeIncoming == null || activeIncoming.sessionId == dismissedIncomingId) &&
        receiveDrawerSessionId != null &&
        receiveDrawerTransfers.isNotEmpty()
    ) {
        ReceiveProgressDrawer(
            sessionTransfers = receiveDrawerTransfers,
            speedHistory = speedHistory,
            onTogglePause = { id -> fluxViewModel.toggleTransferPause(id) },
            onCancel = { id -> fluxViewModel.cancelTransfer(id) },
            onOpenFile = { transfer ->
                val uriStr = transfer.localUri
                if (!uriStr.isNullOrBlank()) {
                    val launched = runCatching {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(uriStr), transfer.mimeType.ifBlank { "*/*" })
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        appCtx.startActivity(intent)
                    }.isSuccess
                    if (!launched) {
                        fluxViewModel.showBanner("No viewer found — opening History")
                        navController.navigate(ROUTE_HISTORY)
                    }
                } else {
                    navController.navigate(ROUTE_HISTORY)
                }
            },
            onOpenHistory = { navController.navigate(ROUTE_HISTORY) },
            onMinimize = {
                minimizedReceiveSessionIds = minimizedReceiveSessionIds + receiveDrawerSessionId
                trackedReceiveSessionId = null
            },
            onDone = {
                doneReceiveSessionIds = doneReceiveSessionIds + receiveDrawerSessionId
                trackedReceiveSessionId = null
            },
        )
    }

    previewTarget?.let { target ->
        FilePreviewDialog(target = target, onDismiss = { fluxViewModel.closePreview() })
    }

    pinPrompt?.let { prompt ->
        var enteredPin by remember { mutableStateOf("") }
        KiraBottomDrawer(
            onDismissRequest = { fluxViewModel.dismissPinPrompt() },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("PIN Required") },
            text = {
                Column {
                    Text("${prompt.peer.alias} requires a PIN to accept files.")
                    Spacer(Modifier.padding(top = 8.dp))
                    OutlinedTextField(
                        value = enteredPin,
                        onValueChange = { enteredPin = it.filter(Char::isDigit).take(6) },
                        label = { Text("PIN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pin_prompt_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { fluxViewModel.sendToPeer(prompt.peer, pin = enteredPin) },
                    enabled = enteredPin.isNotBlank(),
                ) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { fluxViewModel.dismissPinPrompt() }) { Text("Cancel") } },
        )
    }

    if (showUpdatePopup) {
        UpdatePopupDialog(
            state = updateState,
            onDismiss = { fluxViewModel.dismissUpdatePopup() },
            onDownloadNow = { fluxViewModel.downloadAppUpdate() },
            onOpenDownloaded = { uri -> fluxViewModel.openDownloadedUpdate(uri) },
            onOpenReleasePage = { url -> fluxViewModel.openUpdateUrl(url) },
            onSkipVersion = { ver -> fluxViewModel.skipUpdateVersion(ver) },
            onRetry = { fluxViewModel.checkForAppUpdates(manual = true) },
        )
    }

    val callContext = androidx.compose.ui.platform.LocalContext.current
    var pendingAcceptVideo by remember { mutableStateOf<Boolean?>(null) }
    val acceptCallPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val wantVideo = pendingAcceptVideo ?: false
        pendingAcceptVideo = null
        val micOk = results[android.Manifest.permission.RECORD_AUDIO] == true ||
            androidx.core.content.ContextCompat.checkSelfPermission(callContext, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (micOk) {
            val camOk = androidx.core.content.ContextCompat.checkSelfPermission(callContext, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
            fluxViewModel.acceptIncomingCall(withVideo = wantVideo && camOk)
        } else {
            fluxViewModel.showBanner("Microphone permission required to answer call")
        }
    }

    com.example.ui.components.VideoCallOverlay(
        state = callState,
        eglBaseProvider = { fluxViewModel.videoCallManager.getOrCreateEglBase() },
        localTrack = localVideoTrack,
        remoteTrack = remoteVideoTrack,
        onAcceptVideo = {
            val micOk = androidx.core.content.ContextCompat.checkSelfPermission(callContext, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val camOk = androidx.core.content.ContextCompat.checkSelfPermission(callContext, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (micOk && camOk) {
                fluxViewModel.acceptIncomingCall(withVideo = true)
            } else {
                pendingAcceptVideo = true
                acceptCallPermLauncher.launch(arrayOf(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.CAMERA))
            }
        },
        onAcceptAudio = {
            val micOk = androidx.core.content.ContextCompat.checkSelfPermission(callContext, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (micOk) {
                fluxViewModel.acceptIncomingCall(withVideo = false)
            } else {
                pendingAcceptVideo = false
                acceptCallPermLauncher.launch(arrayOf(android.Manifest.permission.RECORD_AUDIO))
            }
        },
        onDecline = { fluxViewModel.declineIncomingCall() },
        onHangUp = { fluxViewModel.hangUpCall() },
        onToggleMute = { fluxViewModel.toggleCallMute() },
        onToggleCamera = { fluxViewModel.toggleCallCamera() },
        onSwitchCamera = { fluxViewModel.switchCallCamera() },
        onToggleSpeaker = { fluxViewModel.toggleCallSpeaker() },
    )

    if (showWalkieScreen) {
        com.example.ui.screens.WalkieTalkieScreen(
            state = walkieLiveState,
            channelLabel = walkieTargetLabel,
            peerCount = peers.size,
            onStartListening = { fluxViewModel.walkieLiveEngine.startListening(walkieTargetChannel) },
            onStopListening = { fluxViewModel.walkieLiveEngine.stopListening() },
            onStartTalking = { fluxViewModel.walkieLiveEngine.startTalking(walkieTargetChannel, walkieTargetFp) },
            onStopTalking = { fluxViewModel.walkieLiveEngine.stopTalking() },
            onToggleSpeaker = { fluxViewModel.walkieLiveEngine.toggleSpeaker() },
            onToggleMute = { fluxViewModel.walkieLiveEngine.toggleMute() },
            onBack = { fluxViewModel.closeWalkieScreen() },
        )
    }
}
