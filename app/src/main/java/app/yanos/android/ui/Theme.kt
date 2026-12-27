package app.yanos.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import android.app.Activity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yanos.android.data.Accent
import app.yanos.android.data.ThemeMode

/** The YanOS palette, the same as the web app's (web/app.css): glass over a soft colour field, a blue to violet accent. */
@Immutable
data class YColors(
    val dark: Boolean,
    val bg: Color,
    val glass: Color,
    val glassStrong: Color,
    val solid: Color,
    val fill: Color,
    val fill2: Color,
    val fg: Color,
    val muted: Color,
    val hint: Color,
    val a1: Color,
    val a2: Color,
    val edge: Color,
    val line: Color,
    val blobs: List<Color>,
) {
    val accent get() = Brush.linearGradient(listOf(a1, a2))
}

private val Light = YColors(
    dark = false,
    bg = Color(0xFFEEF0F6), glass = Color(0x9EFFFFFF), glassStrong = Color(0xD1FFFFFF), solid = Color.White,
    fill = Color(0x1F767680), fill2 = Color(0x33767680),
    fg = Color(0xFF0C0C11), muted = Color(0xFF646472), hint = Color(0xFF9C9CAA),
    a1 = Color(0xFF3768FF), a2 = Color(0xFF7B5CFF),
    edge = Color(0xCCFFFFFF), line = Color(0x12102028),
    blobs = listOf(Color(0x8078A0FF), Color(0x6BFFB096), Color(0x6BAA8CFF), Color(0x5C82DCC8)),
)

private val Dark = YColors(
    dark = true,
    bg = Color(0xFF07080C), glass = Color(0x8F1E1F28), glassStrong = Color(0xCC24252E), solid = Color(0xFF1B1C23),
    fill = Color(0x33787887), fill2 = Color(0x4D787887),
    fg = Color(0xFFF5F5F8), muted = Color(0xFFA3A3B0), hint = Color(0xFF6E6E7A),
    a1 = Color(0xFF5B82FF), a2 = Color(0xFF9D7BFF),
    edge = Color(0x1AFFFFFF), line = Color(0x12FFFFFF),
    blobs = listOf(Color(0x524664FF), Color(0x33FF6E5A), Color(0x4D8C5AFF), Color(0x3328B4A0)),
)

val LocalY = staticCompositionLocalOf { Light }

object Y {
    val colors: YColors @Composable get() = LocalY.current
    val card = RoundedCornerShape(24.dp)
    val panel = RoundedCornerShape(30.dp)
    val control = RoundedCornerShape(16.dp)
}

@Composable
fun YanosTheme(mode: ThemeMode = ThemeMode.Auto, accent: Accent = Accent.Blue, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.Light -> false; ThemeMode.Dark -> true; ThemeMode.Auto -> isSystemInDarkTheme() }
    val base = if (dark) Dark else Light
    val c = if (accent == Accent.Blue) base else base.copy(a1 = Color(accent.from), a2 = Color(accent.to))
    val scheme = if (c.dark) {
        darkColorScheme(
            primary = c.a1, onPrimary = Color.White, secondary = c.a2, onSecondary = Color.White,
            background = c.bg, onBackground = c.fg, surface = c.solid, onSurface = c.fg,
            surfaceVariant = c.fill, onSurfaceVariant = c.muted, outline = c.line, outlineVariant = c.line,
            surfaceContainerLow = c.solid, surfaceContainer = c.solid, surfaceContainerHigh = c.solid,
            inverseSurface = c.fg, inverseOnSurface = c.bg,
        )
    } else {
        lightColorScheme(
            primary = c.a1, onPrimary = Color.White, secondary = c.a2, onSecondary = Color.White,
            background = c.bg, onBackground = c.fg, surface = c.solid, onSurface = c.fg,
            surfaceVariant = c.fill, onSurfaceVariant = c.muted, outline = c.line, outlineVariant = c.line,
            surfaceContainerLow = c.solid, surfaceContainer = c.solid, surfaceContainerHigh = c.solid,
            inverseSurface = c.fg, inverseOnSurface = c.bg,
        )
    }
    val t = Typography()
    val type = Typography(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
        headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
        headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge,
        bodyMedium = t.bodyMedium,
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
        labelMedium = t.labelMedium,
    )
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(30.dp),
    )
    // The status bar and navigation bar icons follow YanOS's theme, not the phone's: light icons on the dark theme.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalY provides c) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
    }
}

/** The soft colour field behind every screen: four wide glows, as on the web. */
@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    val c = Y.colors
    Canvas(modifier.fillMaxSize().background(c.bg)) {
        val w = size.width
        val h = size.height
        val spots = listOf(
            Offset(w * 0.1f, h * 0.06f) to w * 0.95f,
            Offset(w * 0.95f, h * 0.22f) to w * 0.8f,
            Offset(w * 0.2f, h * 0.7f) to w * 0.9f,
            Offset(w * 0.9f, h * 0.95f) to w * 0.85f,
        )
        spots.forEachIndexed { i, (center, radius) ->
            drawCircle(Brush.radialGradient(listOf(c.blobs[i], Color.Transparent), center, radius), radius, center)
        }
    }
}

/** A glass panel: a light, see-through fill with a fine bright edge. */
@Composable
fun Modifier.glass(shape: Shape = Y.card, strong: Boolean = false): Modifier {
    val c = Y.colors
    return this.clip(shape).background(if (strong) c.glassStrong else c.glass).border(1.dp, c.edge, shape)
}
