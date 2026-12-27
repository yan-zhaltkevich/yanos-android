package app.yanos.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yanos.android.ui.AppRoot
import app.yanos.android.ui.AppViewModel
import app.yanos.android.ui.YanosTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val theme by vm.prefs.theme.collectAsStateWithLifecycle()
            val accent by vm.prefs.accent.collectAsStateWithLifecycle()
            YanosTheme(theme, accent) { AppRoot(vm) }
        }
    }
}
