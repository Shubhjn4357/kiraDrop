package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.feedback.FeedbackCue
import com.example.ui.components.FilePreviewDialog
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LaunchSplashScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ReceiveScreen
import com.example.ui.screens.ReceiveViaLinkScreen
import com.example.ui.screens.SendScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FluxDropTheme
import com.example.ui.viewmodel.FluxDropViewModel

sealed class FluxDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    data object Receive : FluxDestination("receive", R.string.nav_receive, Icons.Rounded.Wifi, Icons.Outlined.Wifi, "nav_receive")
    data object Send : FluxDestination("send", R.string.nav_send, Icons.AutoMirrored.Rounded.Send, Icons.AutoMirrored.Outlined.Send, "nav_send")
    data object Settings : FluxDestination("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")

    companion object {
        // Computed getter avoids Kotlin sealed-class static init returning nulls.
        val all: List<FluxDestination>
            get() = listOf(Receive, Send, Settings)
    }
}

private const val ROUTE_RECEIVE_LINK = "receive_via_link"
private const val ROUTE_HISTORY = "history"

private enum class AppLaunchStage { SPLASH, ONBOARDING, MAIN }

class MainActivity : ComponentActivity() {

    private var pendingShareIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingShareIntent = intent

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

            val stage = when {
                !splashDone || !settingsLoaded -> AppLaunchStage.SPLASH
                !settings.onboardingCompleted -> AppLaunchStage.ONBOARDING
                else -> AppLaunchStage.MAIN
            }

            FluxDropTheme(
                themePreference = settings.themePreference,
                accentPalette = settings.accentPalette,
            ) {
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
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
                        AppLaunchStage.MAIN -> FluxDropApp(fluxViewModel = fluxViewModel)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingShareIntent = intent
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
        }
    }
}

@Composable
private fun FluxDropApp(fluxViewModel: FluxDropViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: FluxDestination.Receive.route
    val showBottomChrome = currentRoute in setOf(
        FluxDestination.Receive.route,
        FluxDestination.Send.route,
        FluxDestination.Settings.route,
    )

    val settings by fluxViewModel.settings.collectAsStateWithLifecycle()
    val fingerprint by fluxViewModel.fingerprint.collectAsStateWithLifecycle()
    val localIp by fluxViewModel.localIp.collectAsStateWithLifecycle()
    val activePort by fluxViewModel.activePort.collectAsStateWithLifecycle()
    val queuedItems by fluxViewModel.queuedItems.collectAsStateWithLifecycle()
    val peers by fluxViewModel.discoveredPeers.collectAsStateWithLifecycle()
    val trustedPeers by fluxViewModel.trustedPeers.collectAsStateWithLifecycle()
    val isAddingManual by fluxViewModel.isAddingManualPeer.collectAsStateWithLifecycle()
    val isServerRunning by fluxViewModel.isServerRunning.collectAsStateWithLifecycle()
    val serverError by fluxViewModel.serverError.collectAsStateWithLifecycle()
    val pendingIncoming by fluxViewModel.pendingIncoming.collectAsStateWithLifecycle()
    val activeTransfers by fluxViewModel.activeTransfers.collectAsStateWithLifecycle()
    val history by fluxViewModel.history.collectAsStateWithLifecycle()
    val bannerMessage by fluxViewModel.bannerMessage.collectAsStateWithLifecycle()
    val previewTarget by fluxViewModel.previewTarget.collectAsStateWithLifecycle()
    val pinPrompt by fluxViewModel.pinPrompt.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) runCatching { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            fluxViewModel.clearBanner()
        }
    }

    LaunchedEffect(pendingIncoming.size) {
        if (pendingIncoming.isNotEmpty() && currentRoute != FluxDestination.Receive.route) {
            navController.navigate(FluxDestination.Receive.route) {
                launchSingleTop = true
                restoreState = true
            }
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && showBottomChrome) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp,
                    ) {
                        FluxDestination.all.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(dest.route) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                    unselectedIconColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                                    unselectedTextColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                                ),
                                icon = {
                                    val badgeCount = if (dest == FluxDestination.Receive) pendingIncoming.size
                                    else if (dest == FluxDestination.Send) queuedItems.size else 0
                                    if (badgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text(badgeCount.toString()) } }) {
                                            Icon(
                                                if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes),
                                            )
                                        }
                                    } else {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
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

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = FluxDestination.Receive.route,
                        enterTransition = { fadeIn() },
                        exitTransition = { fadeOut() },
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
                                onOpenHistory = { navController.navigate(ROUTE_HISTORY) },
                                onOpenReceiveViaLink = { navController.navigate(ROUTE_RECEIVE_LINK) },
                            )
                        }
                        composable(FluxDestination.Send.route) {
                            SendScreen(
                                viewModel = fluxViewModel,
                                settings = settings,
                                localIp = localIp,
                                activePort = activePort,
                                queuedItems = queuedItems,
                                peers = peers,
                                trustedPeers = trustedPeers,
                                isAddingManual = isAddingManual,
                            )
                        }
                        composable(FluxDestination.Settings.route) {
                            SettingsScreen(
                                viewModel = fluxViewModel,
                                settings = settings,
                                activePort = activePort,
                                isServerRunning = isServerRunning,
                            )
                        }
                        composable(ROUTE_RECEIVE_LINK) {
                            ReceiveViaLinkScreen(
                                viewModel = fluxViewModel,
                                settings = settings,
                                fingerprint = fingerprint,
                                localIp = localIp,
                                activePort = activePort,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(ROUTE_HISTORY) {
                            HistoryScreen(
                                viewModel = fluxViewModel,
                                records = history,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }

    previewTarget?.let { target ->
        FilePreviewDialog(target = target, onDismiss = { fluxViewModel.closePreview() })
    }

    pinPrompt?.let { prompt ->
        var enteredPin by remember { mutableStateOf("") }
        AlertDialog(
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
}
