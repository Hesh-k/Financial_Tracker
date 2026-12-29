package com.financialtracker.app.lock

import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric
import androidx.biometric.AuthenticationResult
import androidx.biometric.BiometricPrompt
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.financialtracker.app.R
import kotlinx.coroutines.flow.first

@Composable
fun LockScreen(lock: LockViewModel) {
    var error by remember { mutableStateOf<String?>(null) }
    val launcher = rememberAuthenticationLauncher { result ->
        when (result) {
            is AuthenticationResult.Success -> lock.unlock()
            is AuthenticationResult.Error ->
                error = result.errString.toString().takeUnless { result.errorCode in CANCELLED }
            is AuthenticationResult.CustomFallbackSelected -> Unit
        }
    }

    val title = stringResource(R.string.unlock_title)
    // The phone's PIN, pattern or password is the fallback if the fingerprint reader fails.
    val request = remember(title) {
        AuthenticationRequest.biometricRequest(title, Biometric.Fallback.DeviceCredential) {
            setMinStrength(Biometric.Strength.Class3())
            setIsConfirmationRequired(false)
        }
    }

    // Being resumed is not enough: until the window has focus, Android can reject the prompt
    // because the app is "not foreground".
    val window = LocalWindowInfo.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lock.promptPending) {
        if (lock.promptPending) {
            snapshotFlow { window.isWindowFocused }.first { it }
            lifecycle.withResumed {
                lock.onPromptShown()
                launcher.launch(request)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Button(onClick = {
            error = null
            launcher.launch(request)
        }) {
            Text(stringResource(R.string.unlock))
        }
    }
}

private val CANCELLED = setOf(
    BiometricPrompt.ERROR_CANCELED,
    BiometricPrompt.ERROR_USER_CANCELED,
    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
)
