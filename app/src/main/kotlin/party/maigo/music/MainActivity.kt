package party.maigo.music

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import party.maigo.music.connectivity.ConnectivityBannerViewModel
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.startup.StartupState
import party.maigo.music.startup.StartupViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val startupViewModel: StartupViewModel by viewModels()
    private val bannerViewModel: ConnectivityBannerViewModel by viewModels()

    @Inject
    lateinit var outboxFlusher: OutboxFlusher

    // Set by the first composition. The in-app loader then takes over from the system splash.
    private var composed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { !composed }
        super.onCreate(savedInstanceState)
        // Dark only: light icons on transparent bars over the `background` canvas.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        // The pending favorites are sent once the data is open and a server is saved. The flusher runs on the
        // application scope, so it outlives this activity; start() is idempotent (a recreated activity calls it again).
        lifecycleScope.launch {
            startupViewModel.uiState.first { it is StartupState.Ready }
            outboxFlusher.start()
        }
        setContent {
            SideEffect { composed = true }
            MaigoTheme {
                val state by startupViewModel.uiState.collectAsStateWithLifecycle()
                val banner by bannerViewModel.state.collectAsStateWithLifecycle()
                MaigoApp(
                    state = state,
                    connectivity = banner,
                    onRetry = startupViewModel::retry,
                    onReset = startupViewModel::reset
                )
            }
        }
    }
}
