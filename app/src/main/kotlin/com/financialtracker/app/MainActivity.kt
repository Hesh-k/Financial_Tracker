package com.financialtracker.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import com.financialtracker.app.lock.LockScreen
import com.financialtracker.app.lock.LockViewModel
import com.financialtracker.app.ui.AppRoot
import com.financialtracker.app.ui.AppTheme

class MainActivity : ComponentActivity() {
    private val lock: LockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keeps balances out of screenshots and the recent apps view.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                // Remembers the open screen and anything half typed while the app is locked.
                val saved = rememberSaveableStateHolder()
                Surface(Modifier.fillMaxSize()) {
                    if (lock.unlocked) {
                        saved.SaveableStateProvider("app") { AppRoot() }
                    } else {
                        LockScreen(lock)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) lock.lock()
    }
}
