package app.yanos.android.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import coil3.compose.SubcomposeAsyncImage

/** A light tick under the finger, the way system controls answer a tap. */
@Composable
fun rememberTick(): () -> Unit {
    val view = LocalView.current
    return remember(view) { { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) } }
}

/** Shrinks a little while pressed, then springs back. */
@Composable
fun Modifier.press(onClick: () -> Unit, enabled: Boolean = true, role: Role = Role.Button): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "press")
    val tick = rememberTick()
    return this
        .scale(s)
        .clickable(interactionSource = source, indication = null, enabled = enabled, role = role) { tick(); onClick() }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, busy: Boolean = false) {
    val c = Y.colors
    Row(
        modifier
            .height(54.dp)
            .clip(CircleShape)
            .background(c.accent)
            .press(onClick, enabled = !busy)
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = Color.White)
        if (busy || icon != null) Box(Modifier.width(10.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val c = Y.colors
    Row(
        modifier
            .height(54.dp)
            .glass(CircleShape)
            .press(onClick)
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint = c.fg)
            Box(Modifier.width(10.dp))
        }
        Text(text, color = c.fg, style = MaterialTheme.typography.labelLarge)
    }
}

/** A round button with just an icon. */
@Composable
fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    tint: Color = Y.colors.fg,
    background: Brush? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .then(if (background != null) Modifier.background(background) else Modifier)
            .press(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(iconSize), tint = tint)
    }
}

/** A song's cover, or a coloured tile with a note when it has none. Its size comes from [modifier]. */
@Composable
fun Artwork(url: Any?, modifier: Modifier = Modifier, corner: Dp = 12.dp) {
    val fallback = @Composable {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFFF4D8D), Color(0xFFFF8A5C)))),
            contentAlignment = Alignment.Center,
        ) { Icon(YIcons.Music, null, Modifier.size(maxWidth * 0.42f), tint = Color.White) }
    }
    Box(modifier.clip(RoundedCornerShape(corner))) {
        if (url == null) fallback()
        else SubcomposeAsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { fallback() },
            error = { fallback() },
        )
    }
}

/** The person's Google photo, or their first letter. */
@Composable
fun Avatar(photo: String?, name: String?, modifier: Modifier = Modifier) {
    val letter = @Composable {
        BoxWithConstraints(Modifier.fillMaxSize().background(Y.colors.accent), contentAlignment = Alignment.Center) {
            Text(
                (name?.trim()?.firstOrNull() ?: 'Y').uppercase(),
                color = Color.White,
                fontSize = (maxWidth.value * 0.42f).sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
    Box(modifier.clip(CircleShape)) {
        if (photo == null) letter()
        else SubcomposeAsyncImage(
            model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            loading = { letter() }, error = { letter() },
        )
    }
}

/** The YanOS mark: the app icon, drawn. */
@Composable
fun LogoMark(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.25f))
            .background(Brush.linearGradient(listOf(Color(0xFF3C7BFF), Color(0xFF7B5CFF)))),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x6BFFFFFF), Color.Transparent))))
        Icon(YIcons.Logo, null, Modifier.size(size * 0.62f), tint = Color.White)
    }
}

@Composable
fun Spinner(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(32.dp), color = Y.colors.a1, strokeWidth = 3.dp)
    }
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
