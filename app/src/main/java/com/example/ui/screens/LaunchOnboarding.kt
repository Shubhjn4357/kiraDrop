package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.core.feedback.FeedbackCue
import com.example.core.model.AccentPalette
import com.example.core.model.FluxSettings
import com.example.core.model.ThemePreference
import com.example.core.network.LocalNetworkAccess
import com.example.ui.components.FluxDropEmblem
import com.example.ui.components.ReferenceCapsuleSwitch
import com.example.ui.components.kiraPressScale
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.OceanPrimaryDark
import com.example.ui.theme.TealPrimaryDark
import com.example.ui.theme.VioletPrimaryDark
import com.example.ui.viewmodel.FluxDropViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LaunchSplashScreen(
    animate: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val emblemScale = remember { Animatable(0.45f) }
    val emblemAlpha = remember { Animatable(0f) }
    val introTwist = remember { Animatable(-70f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(24f) }

    LaunchedEffect(Unit) {
        if (!animate) {
            emblemScale.snapTo(1f)
            emblemAlpha.snapTo(1f)
            introTwist.snapTo(0f)
            titleAlpha.snapTo(1f)
            titleOffsetY.snapTo(0f)
            delay(500)
            onFinished()
            return@LaunchedEffect
        }
        launch { emblemAlpha.animateTo(1f, tween(340)) }
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
            )
        }
        launch {
            introTwist.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(260)
            titleAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        }
        launch {
            delay(260)
            titleOffsetY.animateTo(0f, tween(460, easing = FastOutSlowInEasing))
        }
        delay(1650)
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable { onFinished() }
            .testTag("launch_splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            FluxDropEmblem(
                size = 172.dp,
                animate = animate,
                modifier = Modifier
                    .scale(emblemScale.value)
                    .alpha(emblemAlpha.value)
                    .graphicsLayer { rotationZ = introTwist.value },
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .alpha(titleAlpha.value)
                    .graphicsLayer { translationY = titleOffsetY.value },
            ) {
                Text(
                    text = "kiraDrop",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Local Wi-Fi · @Shubhjn4357",
                    style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 0.4.sp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private const val ONBOARDING_PAGE_COUNT = 4

@Composable
fun OnboardingScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })
    val scope = rememberCoroutineScope()
    var aliasDraft by remember(settings.deviceAlias) { mutableStateOf(settings.deviceAlias) }
    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }
    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    val animatedBg by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.background,
        animationSpec = tween(320),
        label = "onboarding_bg",
    )
    val animatedAccent by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.primary,
        animationSpec = tween(320),
        label = "onboarding_accent",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(animatedBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("onboarding_screen"),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle ambient theme glow tied to the user's selected accent palette
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(animatedAccent.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.24f),
                    radius = size.minDimension * 0.85f,
                ),
                radius = size.minDimension * 0.85f,
                center = Offset(size.width * 0.5f, size.height * 0.24f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Clean themed top bar
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "kiraDrop",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = animatedAccent,
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / $ONBOARDING_PAGE_COUNT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                AnimatedVisibility(visible = pagerState.currentPage < ONBOARDING_PAGE_COUNT - 1) {
                    TextButton(
                        onClick = {
                            if (aliasDraft.isNotBlank()) viewModel.updateAlias(aliasDraft)
                            onFinish()
                        },
                        modifier = Modifier.testTag("onboarding_skip_button"),
                    ) {
                        Text("Skip")
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { index ->
                val pageOffset = ((pagerState.currentPage - index) + pagerState.currentPageOffsetFraction)
                val absOffset = kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = pageOffset * 48f
                            alpha = 1f - absOffset * 0.45f
                            val scale = 1f - absOffset * 0.06f
                            scaleX = scale
                            scaleY = scale
                        },
                ) {
                    when (index) {
                        0 -> WelcomeOnboardingStep(animate = settings.animationsEnabled)
                        1 -> ThemeStudioOnboardingStep(
                            settings = settings,
                            onSelectTheme = { pref ->
                                viewModel.playCue(FeedbackCue.TAP)
                                viewModel.updateTheme(pref)
                            },
                            onSelectAccent = { pal ->
                                viewModel.playCue(FeedbackCue.TAP)
                                viewModel.updateAccent(pal)
                            },
                        )
                        2 -> SilentConnectOnboardingStep(
                            animate = settings.animationsEnabled,
                            onLocalNetworkGranted = { viewModel.onLocalNetworkPermissionResult(it) },
                        )
                        else -> DeviceSetupOnboardingStep(
                            settings = settings,
                            aliasDraft = aliasDraft,
                            onAliasChange = { aliasDraft = it },
                            viewModel = viewModel,
                        )
                    }
                }
            }

            // Animated spring dots indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 12.dp),
            ) {
                repeat(ONBOARDING_PAGE_COUNT) { idx ->
                    val selected = pagerState.currentPage == idx
                    val width by animateDpAsState(
                        targetValue = if (selected) 28.dp else 8.dp,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "pager_dot",
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(if (selected) animatedAccent else MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                }
            }

            val isLast = pagerState.currentPage == ONBOARDING_PAGE_COUNT - 1
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(visible = pagerState.currentPage > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.size(52.dp),
                    ) {
                        IconButton(
                            onClick = {
                                viewModel.playCue(FeedbackCue.TAP)
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Previous step",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        if (isLast) {
                            if (aliasDraft.isNotBlank()) viewModel.updateAlias(aliasDraft)
                            viewModel.playCue(FeedbackCue.SUCCESS)
                            onFinish()
                        } else {
                            viewModel.playCue(FeedbackCue.TAP)
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier.weight(1f).kiraPressScale(0.96f).testTag("onboarding_next_button"),
                ) {
                    AnimatedContent(
                        targetState = isLast,
                        transitionSpec = { fadeIn() + slideInVertically { it / 2 } togetherWith fadeOut() },
                        label = "onboarding_cta",
                    ) { last ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (last) "Start kiraDrop" else "Continue",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Icon(
                                imageVector = if (last) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomeOnboardingStep(animate: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        FluxDropEmblem(size = 148.dp, animate = animate)
        Spacer(Modifier.height(28.dp))
        Text(
            text = "Drop files at\nlocal Wi-Fi speed",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Share photos, folders, apps, and encrypted mesh messages directly between phones, laptops, and browsers.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OnboardingTagPill(icon = Icons.Rounded.Shield, label = "Zero cloud")
            OnboardingTagPill(icon = Icons.Rounded.Devices, label = "Cross-platform")
            OnboardingTagPill(icon = Icons.Rounded.Hub, label = "E2E Mesh")
        }
    }
}

@Composable
private fun ThemeStudioOnboardingStep(
    settings: FluxSettings,
    onSelectTheme: (ThemePreference) -> Unit,
    onSelectAccent: (AccentPalette) -> Unit,
) {
    val swatches = remember {
        listOf(
            AccentPalette.AMBER to AmberGold,
            AccentPalette.TEAL to TealPrimaryDark,
            AccentPalette.OCEAN to OceanPrimaryDark,
            AccentPalette.EMERALD to EmeraldPrimaryDark,
            AccentPalette.VIOLET to VioletPrimaryDark,
            AccentPalette.SYSTEM to null,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Pick your theme",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Everything updates live. You can change this anytime in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))

        // Live mode selector card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeModeChip(
                        label = "Dark",
                        icon = Icons.Rounded.DarkMode,
                        selected = settings.themePreference == ThemePreference.DARK,
                        onClick = { onSelectTheme(ThemePreference.DARK) },
                        modifier = Modifier.weight(1f).testTag("onboarding_theme_dark"),
                    )
                    ThemeModeChip(
                        label = "Light",
                        icon = Icons.Rounded.LightMode,
                        selected = settings.themePreference == ThemePreference.LIGHT,
                        onClick = { onSelectTheme(ThemePreference.LIGHT) },
                        modifier = Modifier.weight(1f).testTag("onboarding_theme_light"),
                    )
                    ThemeModeChip(
                        label = "System",
                        icon = Icons.Rounded.BrightnessAuto,
                        selected = settings.themePreference == ThemePreference.SYSTEM,
                        onClick = { onSelectTheme(ThemePreference.SYSTEM) },
                        modifier = Modifier.weight(1f).testTag("onboarding_theme_system"),
                    )
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Accent color",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    swatches.forEach { (palette, swatchColor) ->
                        val selected = settings.accentPalette == palette
                        val fill = swatchColor ?: MaterialTheme.colorScheme.primary
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .widthIn(min = 48.dp)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectAccent(palette) }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .testTag("onboarding_accent_${palette.name.lowercase()}"),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (swatchColor == null) MaterialTheme.colorScheme.surfaceContainerHighest else fill,
                                border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onBackground) else null,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "${palette.label} selected",
                                            tint = if (swatchColor == null) MaterialTheme.colorScheme.primary else Color(0xFF1A1610),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else if (swatchColor == null) {
                                        Icon(
                                            imageVector = Icons.Rounded.BrightnessAuto,
                                            contentDescription = palette.label,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = palette.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        // Mini live preview card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.deviceAlias,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${settings.themePreference.label} · ${settings.accentPalette.label} · Ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SilentConnectOnboardingStep(
    animate: Boolean,
    onLocalNetworkGranted: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    var wifiGranted by remember { mutableStateOf(LocalNetworkAccess.isGranted(context)) }
    val wifiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        wifiGranted = granted
        onLocalNetworkGranted(granted)
    }

    val pulseTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_progress",
    )
    val ringColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(164.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                val p1 = if (animate) pulse else 0.45f
                val p2 = if (animate) (pulse + 0.5f) % 1f else 0.85f
                drawCircle(
                    color = ringColor.copy(alpha = (1f - p1) * 0.42f),
                    radius = maxR * (0.34f + 0.66f * p1),
                    center = center,
                    style = Stroke(width = 3.dp.toPx()),
                )
                drawCircle(
                    color = ringColor.copy(alpha = (1f - p2) * 0.36f),
                    radius = maxR * (0.34f + 0.66f * p2),
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier.size(84.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = "Connects silently",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "kiraDrop auto-scans your local Wi-Fi, hotspot, and subnet in the background — showing live status inline with zero popup dialogs.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OnboardingTagPill(icon = Icons.Rounded.Wifi, label = "Auto-discovery")
            OnboardingTagPill(icon = Icons.Rounded.Check, label = "No startup popups")
            OnboardingTagPill(icon = Icons.Rounded.Shield, label = "Offline only")
        }
        if (LocalNetworkAccess.isRequiredOnThisOs()) {
            Spacer(Modifier.height(18.dp))
            if (wifiGranted) {
                OnboardingTagPill(icon = Icons.Rounded.Check, label = "Local Wi-Fi enabled")
            } else {
                OutlinedButton(
                    onClick = { wifiLauncher.launch(LocalNetworkAccess.PERMISSION) },
                    shape = CircleShape,
                    modifier = Modifier.testTag("onboarding_local_wifi_button"),
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Allow local Wi-Fi now")
                }
            }
        }
    }
}

@Composable
private fun DeviceSetupOnboardingStep(
    settings: FluxSettings,
    aliasDraft: String,
    onAliasChange: (String) -> Unit,
    viewModel: FluxDropViewModel,
) {
    val context = LocalContext.current
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsGranted = granted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Make it yours",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Choose how nearby devices see you on your Wi-Fi network.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    value = aliasDraft,
                    onValueChange = onAliasChange,
                    label = { Text("Device name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_alias_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Sound feedback", style = MaterialTheme.typography.bodyLarge)
                    ReferenceCapsuleSwitch(
                        checked = settings.soundFeedbackEnabled,
                        onCheckedChange = { viewModel.updateSoundEnabled(it) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Haptic feedback", style = MaterialTheme.typography.bodyLarge)
                    ReferenceCapsuleSwitch(
                        checked = settings.hapticFeedbackEnabled,
                        onCheckedChange = { viewModel.updateHapticEnabled(it) },
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !notificationsGranted) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsNone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text("Transfer alerts", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (notificationsGranted) "Enabled for background drops" else "Optional · Tap to allow",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (notificationsGranted) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Notifications enabled",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.playCue(FeedbackCue.SUCCESS) },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Test Sound & Haptic")
                }
            }
        }
    }
}

@Composable
private fun ThemeModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OnboardingTagPill(
    icon: ImageVector,
    label: String,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
