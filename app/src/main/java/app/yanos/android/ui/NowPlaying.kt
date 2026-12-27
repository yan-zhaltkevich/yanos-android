package app.yanos.android.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.yanos.android.R
import app.yanos.android.data.Me
import app.yanos.android.play.PlayerState
import kotlinx.coroutines.delay

/** The full player: a big cover that settles back when paused, the timeline and the controls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    p: PlayerState,
    position: () -> Long,
    onDismiss: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: (Boolean) -> Unit,
    onRepeat: () -> Unit,
) {
    val c = Y.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.solid,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    ) {
        val pos by produceState(0L, p.id, p.playing) {
            while (true) { value = position(); delay(250) }
        }
        var dragging by remember { mutableStateOf<Float?>(null) }
        val cover by animateFloatAsState(if (p.playing) 1f else 0.86f, spring(dampingRatio = 0.62f, stiffness = 260f), label = "cover")
        val duration = p.duration.coerceAtLeast(1)

        Column(Modifier.navigationBarsPadding().padding(horizontal = 28.dp).padding(bottom = 24.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Artwork(
                    p.artwork,
                    Modifier.fillMaxWidth().aspectRatio(1f).scale(cover)
                        .shadow(if (p.playing) 28.dp else 10.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = Color.Black),
                    corner = 28.dp,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(p.title.orEmpty(), style = MaterialTheme.typography.headlineSmall, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.artist ?: stringResource(R.string.unknown_artist), style = MaterialTheme.typography.bodyLarge, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(14.dp))

            val shown = dragging ?: (pos.toFloat() / duration).coerceIn(0f, 1f)
            Slider(
                value = shown,
                onValueChange = { dragging = it },
                onValueChangeFinished = { dragging?.let { onSeek((it * duration).toLong()) }; dragging = null },
                colors = SliderDefaults.colors(thumbColor = c.fg, activeTrackColor = c.fg, inactiveTrackColor = c.fill2),
            )
            Row(Modifier.fillMaxWidth()) {
                val at = (shown * duration).toLong()
                Text(formatTime(at), style = MaterialTheme.typography.labelMedium, color = c.muted)
                Spacer(Modifier.weight(1f))
                Text(if (p.duration > 0) formatTime(p.duration) else "", style = MaterialTheme.typography.labelMedium, color = c.muted)
            }
            Spacer(Modifier.height(18.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                RoundButton(YIcons.Shuffle, stringResource(R.string.shuffle), { onShuffle(!p.shuffle) }, tint = if (p.shuffle) c.a1 else c.muted)
                RoundButton(YIcons.Previous, stringResource(R.string.prev), onPrevious, size = 56.dp, iconSize = 30.dp)
                RoundButton(
                    if (p.playing) YIcons.Pause else YIcons.Play,
                    stringResource(if (p.playing) R.string.pause else R.string.play),
                    onToggle, size = 78.dp, iconSize = 34.dp, tint = Color.White, background = c.accent,
                )
                RoundButton(YIcons.Next, stringResource(R.string.next), onNext, size = 56.dp, iconSize = 30.dp)
                Box(contentAlignment = Alignment.TopEnd) {
                    RoundButton(YIcons.Repeat, stringResource(R.string.repeat), onRepeat, tint = if (p.repeat != Player.REPEAT_MODE_OFF) c.a1 else c.muted)
                    if (p.repeat == Player.REPEAT_MODE_ONE) Text("1", style = MaterialTheme.typography.labelMedium, color = c.a1, modifier = Modifier.padding(end = 4.dp))
                }
            }
        }
    }
}
