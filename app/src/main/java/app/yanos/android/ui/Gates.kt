package app.yanos.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.yanos.android.Config
import app.yanos.android.R

/** The first screen: the mark, what YanOS is in three lines, and the Google button. */
@Composable
fun SignInScreen(busy: Boolean, onSignIn: () -> Unit) {
    val c = Y.colors
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        LogoMark(88.dp)
        Spacer(Modifier.height(24.dp))
        Text("YanOS", style = MaterialTheme.typography.displaySmall, color = c.fg)
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.wl_tag), style = MaterialTheme.typography.bodyLarge, color = c.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Column(Modifier.fillMaxWidth().glass(Y.panel).padding(vertical = 6.dp)) {
            Point(YIcons.Drive, Gradients.of("tg"), R.string.wl_p1, R.string.wl_p1s)
            Line()
            Point(YIcons.Apps, Gradients.of("violet"), R.string.wl_p2, R.string.wl_p2s)
            Line()
            Point(YIcons.Phone, Gradients.of("green"), R.string.wl_p3, R.string.wl_p3s)
        }
        Spacer(Modifier.weight(1.2f))
        PrimaryButton(stringResource(R.string.signin_google), onSignIn, Modifier.fillMaxWidth(), busy = busy)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.wl_note), style = MaterialTheme.typography.bodySmall, color = c.hint, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Point(icon: ImageVector, brush: androidx.compose.ui.graphics.Brush, title: Int, text: Int, arg: String? = null) {
    Item(stringResource(title), sub = if (arg != null) stringResource(text, arg) else stringResource(text), icon = icon, brush = brush)
}

/** Drive and Music keep files in the person's own Telegram chat with the bot, so it is linked once. */
@Composable
fun TelegramCard(waiting: Boolean, onLink: () -> Unit) {
    val c = Y.colors
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(Y.panel).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Tile(YIcons.Telegram, Gradients.of("tg"), size = 68.dp)
        Spacer(Modifier.height(18.dp))
        Text(stringResource(R.string.tg_t), style = MaterialTheme.typography.headlineSmall, color = c.fg, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.tg_s), style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth()) {
            Point(YIcons.Drive, Gradients.of("tg"), R.string.tg_p1, R.string.tg_p1s)
            Point(YIcons.Telegram, Gradients.of("violet"), R.string.tg_p2, R.string.tg_p2s, Config.BOT)
            Point(YIcons.Lock, Gradients.of("green"), R.string.tg_p3, R.string.tg_p3s)
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(stringResource(R.string.tg_link), onLink, Modifier.fillMaxWidth(), icon = YIcons.Telegram)
        AnimatedVisibility(waiting, enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = c.a1, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.tg_waiting), style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }
    }
}

@Composable
fun OfflineScreen(onRetry: () -> Unit) = Message(stringResource(R.string.offline_t), stringResource(R.string.offline)) {
    PrimaryButton(stringResource(R.string.retry), onRetry)
}

@Composable
fun BannedScreen(onSignOut: () -> Unit) = Message(stringResource(R.string.banned), stringResource(R.string.banned_s)) {
    SoftButton(stringResource(R.string.signout), onSignOut, icon = YIcons.SignOut)
}

@Composable
private fun Message(title: String, text: String, action: @Composable () -> Unit) {
    val c = Y.colors
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = c.fg, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(26.dp))
        action()
    }
}
