package com.tasbeeh.app

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.ui.navigation.SebhatyNavHost
import com.tasbeeh.app.ui.theme.SebhatyTheme
import com.tasbeeh.app.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as TasbeehApplication
        MainViewModel.factory(app, app.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()
            SebhatyTheme(themeMode = themeMode) {
                val resolvedOnboarding = onboardingCompleted
                if (resolvedOnboarding == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                } else {
                    SebhatyNavHost(
                        viewModel = viewModel,
                        initialOnboardingCompleted = resolvedOnboarding
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppForeground()
    }

    override fun onPause() {
        viewModel.flushPendingOnlyAsync()
        super.onPause()
    }

    override fun onStop() {
        viewModel.flushPendingWritesAsync()
        super.onStop()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (viewModel.isVolumeKeyCountingActive()) {
                if (event?.repeatCount == 0) {
                    viewModel.onVolumeKeyPressed()
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
