package app.yanos.android.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AppRoot(vm: AppViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val screen by vm.screen.collectAsStateWithLifecycle()
    val signingIn by vm.signingIn.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        Notes.flow.collect { n ->
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar(Notes.text(context, n))
        }
    }
    LifecycleResumeEffect(vm) {
        vm.checkLink()
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop()
        AnimatedContent(
            targetState = screen,
            contentKey = { it::class },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "screen",
        ) { s ->
            when (s) {
                Screen.Loading -> Spinner()
                Screen.SignedOut -> SignInScreen(signingIn) { activity?.let(vm::signIn) }
                Screen.Offline -> OfflineScreen(vm::loadMe)
                Screen.Banned -> BannedScreen(vm::signOut)
                is Screen.Ready -> Shell(vm, s.me)
            }
        }
        // Notes show at the top, clear of the tab bar and the player.
        SnackbarHost(snack, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp)) {
            Snackbar(it, containerColor = Y.colors.fg, contentColor = Y.colors.bg, shape = Y.control)
        }
    }
}
