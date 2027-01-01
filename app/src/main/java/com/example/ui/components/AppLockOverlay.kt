package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.example.R
import com.example.core.model.FluxSettings
import com.example.core.security.BiometricAuthHelper
import com.example.core.security.EncryptedVaultManager

@Composable
fun AppLockOverlay(
    settings: FluxSettings,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val shakeOffset = remember { Animatable(0f) }
    val activity = remember(context) { context.findActivity() }
    val biometricAvailable = remember(context) { BiometricAuthHelper.isAvailable(context) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var bioError by remember { mutableStateOf<String?>(null) }

    val triggerBiometric: () -> Unit = {
        if (activity != null && biometricAvailable) {
            bioError = null
            BiometricAuthHelper.authenticate(
                activity = activity,
                title = "Unlock kiraDrop",
                subtitle = "Authenticate to access your local transfers and messages",
                onSuccess = onUnlocked,
                onError = { msg -> if (msg != "Cancelled") bioError = msg },
            )
        }
    }

    LaunchedEffect(settings.appLockBiometricEnabled, biometricAvailable) {
        if (settings.appLockBiometricEnabled && biometricAvailable && activity != null) {
            triggerBiometric()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
            .testTag("app_lock_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .kiraStaggeredEntrance(0, offsetYPx = 28f)
                .graphicsLayer { translationX = shakeOffset.value },
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp),
                )
                Text(stringResource(R.string.app_lock_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = stringResource(R.string.app_lock_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                val attemptUnlock = {
                    val ok = EncryptedVaultManager.verifyPin(
                        pin = pinInput,
                        storedHash = settings.appLockPinHash,
                        storedSalt = settings.appLockPinSalt,
                    )
                    if (ok) {
                        pinInput = ""
                        pinError = false
                        onUnlocked()
                    } else {
                        pinError = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        scope.launch { shakeOffset.playErrorShake() }
                    }
                }
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        pinInput = it.filter(Char::isDigit).take(6)
                        pinError = false
                    },
                    label = { Text(stringResource(R.string.app_lock_pin_label)) },
                    singleLine = true,
                    isError = pinError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (pinInput.length >= 4) attemptUnlock() },
                    ),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("app_lock_pin_input"),
                )
                if (pinError) {
                    Text(
                        text = stringResource(R.string.app_lock_pin_error),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = { attemptUnlock() },
                    enabled = pinInput.length >= 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .kiraPressScale(0.96f)
                        .testTag("app_lock_unlock_button"),
                ) {
                    Text(stringResource(R.string.app_lock_unlock))
                }
                if (settings.appLockBiometricEnabled && biometricAvailable && activity != null) {
                    OutlinedButton(
                        onClick = triggerBiometric,
                        modifier = Modifier.fillMaxWidth().testTag("app_lock_biometric_button"),
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.app_lock_use_biometrics))
                    }
                    bioError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
