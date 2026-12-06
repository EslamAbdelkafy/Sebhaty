package com.tasbeeh.app

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.ui.navigation.SebhatyNavHost
import com.tasbeeh.app.ui.theme.SebhatyTheme
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as TasbeehApplication
        MainViewModel.factory(app, app.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as TasbeehApplication
        val initialOnboardingDone = runBlocking {
            app.settingsStore.getSettingsSync().onboardingCompleted
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            SebhatyTheme(themeMode = settings.themeMode) {
                SebhatyNavHost(
                    viewModel = viewModel,
                    initialOnboardingCompleted = initialOnboardingDone
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppForeground()
    }

    override fun onPause() {
        viewModel.flushPendingWritesAsync()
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
