package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.feedback.FeedbackCue
import com.example.core.model.FluxSettings
import com.example.ui.components.FluxDropEmblem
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

private data class RefOnboardingPage(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
)

@Composable
fun OnboardingScreen(
    viewModel: FluxDropViewModel,
    settings: FluxSettings,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = remember {
        listOf(
            RefOnboardingPage(
                icon = Icons.Rounded.Devices,
                title = "Share across every device",
                subtitle = "Send files, media, folders, apps, and text to Android, iOS, Windows, macOS, and web browsers over local Wi-Fi.",
            ),
            RefOnboardingPage(
                icon = Icons.Rounded.Lock,
                title = "Offline & private by design",
                subtitle = "Zero cloud servers, zero accounts, zero tracking. Every transfer stays directly inside your local network with SHA-256 verification.",
            ),
            RefOnboardingPage(
                icon = Icons.Rounded.Tune,
                title = "Make it yours",
                subtitle = "Choose your device name, optional sound chimes, and crisp haptic feedback.",
            ),
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    var aliasDraft by remember(settings.deviceAlias) { mutableStateOf(settings.deviceAlias) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("onboarding_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().widthIn(max = 520.dp).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("kiraDrop", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                AnimatedVisibility(visible = pagerState.currentPage < pages.lastIndex) {
                    TextButton(onClick = onFinish, modifier = Modifier.testTag("onboarding_skip_button")) {
                        Text("Skip")
                    }
                }
            }

            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth()) { index ->
                val p = pages[index]
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (index == 0) {
                        FluxDropEmblem(size = 132.dp, animate = settings.animationsEnabled)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(112.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(p.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    Text(p.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        p.subtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (index == 2) {
                        Spacer(Modifier.height(22.dp))
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = aliasDraft,
                                    onValueChange = { aliasDraft = it },
                                    label = { Text("Device name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("onboarding_alias_input"),
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Sound feedback", style = MaterialTheme.typography.bodyLarge)
                                    Switch(checked = settings.soundFeedbackEnabled, onCheckedChange = { viewModel.updateSoundEnabled(it) })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Haptic feedback", style = MaterialTheme.typography.bodyLarge)
                                    Switch(checked = settings.hapticFeedbackEnabled, onCheckedChange = { viewModel.updateHapticEnabled(it) })
                                }
                                OutlinedButton(onClick = { viewModel.playCue(FeedbackCue.SUCCESS) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Test Sound & Haptic")
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 14.dp)) {
                repeat(pages.size) { idx ->
                    val selected = pagerState.currentPage == idx
                    val width by animateDpAsState(
                        targetValue = if (selected) 26.dp else 8.dp,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "pager_dot",
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                }
            }

            val isLast = pagerState.currentPage == pages.lastIndex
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
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier.fillMaxWidth().testTag("onboarding_next_button"),
            ) {
                AnimatedContent(
                    targetState = isLast,
                    transitionSpec = { fadeIn() + slideInVertically { it / 2 } togetherWith fadeOut() },
                    label = "onboarding_cta",
                ) { last ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (last) "Start" else "Continue", style = MaterialTheme.typography.titleSmall)
                        Icon(if (last) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
