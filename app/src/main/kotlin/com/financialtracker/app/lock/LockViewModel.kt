package com.financialtracker.app.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/**
 * Survives rotation but not process death, and is deliberately not saved to instance state,
 * so a restarted app is always locked.
 */
class LockViewModel : ViewModel() {
    var unlocked by mutableStateOf(false)
        private set

    /** True when the prompt should open by itself: once each time the app comes to the front. */
    var promptPending by mutableStateOf(true)
        private set

    fun onPromptShown() {
        promptPending = false
    }

    fun unlock() {
        unlocked = true
    }

    fun lock() {
        unlocked = false
        promptPending = true
    }
}
