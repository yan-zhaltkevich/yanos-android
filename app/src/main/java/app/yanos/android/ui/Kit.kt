package app.yanos.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Shape
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yanos.android.R
import app.yanos.android.data.AppInfo
import coil3.compose.AsyncImage

val Danger = Color(0xFFFF453A)

/** What the floating bars blur: the tab's content behind them (see [frosted]). */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

/**
 * Frosted glass for the bars that float over content (the tab bar, the player): what passes under them is blurred
 * and veiled, so text behind never shows through sharp. Without a [LocalHaze] (or on Android 11 and older, where
 * there is no blur) it is the ordinary strong glass.
 */
@Composable
fun Modifier.frosted(shape: Shape): Modifier {
    val c = Y.colors
    val haze = LocalHaze.current ?: return this.glass(shape, strong = true)
    val style = HazeStyle(
        backgroundColor = c.bg,
        tint = HazeTint(if (c.dark) Color(0x9E17181F) else Color(0x9EFFFFFF)),
        blurRadius = 26.dp,
        noiseFactor = 0.03f,
        fallbackTint = HazeTint(c.glassStrong),
    )
    return this.clip(shape).hazeEffect(haze, style).border(1.dp, c.edge, shape)
}

/** How much room the floating tab bar and player take at the bottom; every list leaves this much space. */
val LocalBottomSpace = compositionLocalOf { 0.dp }

/** The padding a tab's list needs: under the status bar at the top, above the tab bar at the bottom. */
@Composable
fun pagePadding(): PaddingValues {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return PaddingValues(top = top + 12.dp, bottom = LocalBottomSpace.current + 20.dp)
}

/** A screen's big title, with a line under it and buttons on the right. */
@Composable
fun Header(title: String, sub: String? = null, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = Y.colors
    Row(
        modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** A round glass button with an icon, for headers and bars. */
@Composable
fun GlassButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 42.dp, tint: Color = Y.colors.fg) {
    Box(modifier.size(size).glass(CircleShape).press(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(size * 0.48f), tint = tint)
    }
}

/** A small grey heading over a group of rows. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 28.dp, end = 20.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), color = Y.colors.muted, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** Rows on one glass panel. Put [Line] between them. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(Y.card), content = content)
}

/** The fine line between two rows, starting after the icon. */
@Composable
fun Line(start: Dp = 62.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(1.dp).background(Y.colors.line))
}

/** A white icon on a coloured, rounded square, like the web app's list icons. */
@Composable
fun Tile(icon: ImageVector, brush: Brush, modifier: Modifier = Modifier, size: Dp = 34.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(brush), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.56f), tint = Color.White)
    }
}

/** One row: an icon, a title with a line under it, and something on the right (a chevron when it opens something). */
@Composable
fun Item(
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    icon: ImageVector? = null,
    brush: Brush? = null,
    color: Color = Y.colors.fg,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = Y.colors
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(onClick) else Modifier).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leading != null -> { leading(); Spacer(Modifier.width(14.dp)) }
            icon != null -> { Tile(icon, brush ?: c.accent); Spacer(Modifier.width(14.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        } else if (onClick != null) {
            Icon(YIcons.Chevron, null, Modifier.size(18.dp), tint = c.hint)
        }
    }
}

/** A small pill button inside a row. */
@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = true, color: Color? = null) {
    val c = Y.colors
    Box(
        modifier.height(34.dp).clip(CircleShape)
            .then(if (filled) Modifier.background(c.accent) else Modifier.background(c.fill))
            .press(onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp), color = color ?: if (filled) Color.White else c.a1, maxLines = 1)
    }
}

/** A search box on glass. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = Y.colors
    Row(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().height(46.dp).glass(Y.control).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(YIcons.Search, null, Modifier.size(18.dp), tint = c.muted)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = c.hint, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            BasicTextField(
                value, onChange, singleLine = true, modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = c.fg, fontSize = 16.sp), cursorBrush = SolidColor(c.a1),
            )
        }
        if (value.isNotEmpty()) RoundButton(YIcons.Close, stringResource(R.string.close), { onChange("") }, size = 30.dp, iconSize = 16.dp, tint = c.muted)
    }
}

/** Options side by side; the chosen one sits on a raised tile. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Y.colors
    Row(modifier.fillMaxWidth().height(40.dp).clip(Y.control).background(c.fill).padding(3.dp)) {
        options.forEachIndexed { i, s ->
            val bg by animateColorAsState(if (i == selected) c.solid else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(13.dp)).background(bg).press({ onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) { Text(s, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp), color = c.fg, maxLines = 1) }
        }
    }
}

/** A centred message on a glass panel: when a list is empty, or a part of YanOS needs something first. */
@Composable
fun EmptyCard(title: String, text: String?, modifier: Modifier = Modifier, top: @Composable () -> Unit = {}, action: (@Composable () -> Unit)? = null) {
    val c = Y.colors
    Column(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(Y.panel).padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        top()
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.fg, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (text != null) {
            Spacer(Modifier.height(6.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

/**
 * Text for a card of a fixed size: it gets smaller, down to [min], until it fits its lines (and its height, when the
 * card gives it one); if it still doesn't fit, it ends with "…". So every card in a row keeps the same frame.
 */
@Composable
fun FitText(text: String, style: TextStyle, color: Color, maxLines: Int, min: TextUnit, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier,
        style = style.copy(color = color, lineHeight = 1.25.em),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = min, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

/** A text field with its name above it, on a soft fill. */
@Composable
fun LabeledField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, singleLine: Boolean = true, placeholder: String? = null, enabled: Boolean = true) {
    val c = Y.colors
    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Box(Modifier.fillMaxWidth().clip(Y.control).background(c.fill).padding(horizontal = 12.dp, vertical = 11.dp)) {
            if (value.isEmpty() && placeholder != null) Text(placeholder, color = c.hint, fontSize = 15.sp, maxLines = 1)
            BasicTextField(
                value, onChange, singleLine = singleLine, minLines = if (singleLine) 1 else 3, enabled = enabled,
                textStyle = TextStyle(color = c.fg, fontSize = 15.sp), cursorBrush = SolidColor(c.a1), modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** An app's icon: its emoji or picture on its colour, as in the web app. */
@Composable
fun AppIcon(app: AppInfo, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(Gradients.of(app.color)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x40FFFFFF), Color.Transparent))))
        val url = app.iconUrl
        when {
            url != null -> AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            app.emoji != null -> Text(app.emoji!!, fontSize = (size.value * 0.48f).sp)
            else -> Icon(YIcons.Box, null, Modifier.size(size * 0.5f), tint = Color.White)
        }
    }
}

/** The YanOS bottom sheet: solid, rounded, with a grab bar; it stays above the system bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Y.colors.solid,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    ) {
        Column(Modifier.navigationBarsPadding().fillMaxWidth().padding(bottom = 16.dp), content = content)
    }
}

/** One action in a sheet: an icon and a word. */
@Composable
fun SheetAction(icon: ImageVector, text: String, onClick: () -> Unit, color: Color = Y.colors.fg) {
    Row(
        Modifier.fillMaxWidth().press(onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (color == Y.colors.fg) Y.colors.muted else color)
        Spacer(Modifier.width(18.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), color = color)
    }
}

/** Asks before something that can't be undone. */
@Composable
fun Confirm(title: String, text: String?, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true) {
    val c = Y.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.solid,
        shape = Y.card,
        title = { Text(title, color = c.fg, style = MaterialTheme.typography.titleLarge) },
        text = text?.let { { Text(it, color = c.muted, style = MaterialTheme.typography.bodyMedium) } },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(confirm, color = if (danger) Danger else c.a1, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = c.fg, style = MaterialTheme.typography.labelLarge) } },
    )
}

/**
 * Asks for a name. The part before the extension is selected, so typing replaces the name and keeps ".jpg".
 */
@Composable
fun Prompt(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit, hint: String? = null, allowEmpty: Boolean = false) {
    val c = Y.colors
    val dot = initial.lastIndexOf('.').takeIf { it > 0 } ?: initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, dot))) }
    val focus = remember { FocusRequester() }
    val done = { value.text.trim().takeIf { allowEmpty || it.isNotEmpty() }?.let { onDismiss(); onConfirm(it) }; Unit }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.solid,
        shape = Y.card,
        title = { Text(title, color = c.fg, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                if (hint != null) {
                    Text(hint, color = c.muted, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
                BasicTextField(
                    value, { value = it }, singleLine = true,
                    textStyle = TextStyle(color = c.fg, fontSize = 17.sp), cursorBrush = SolidColor(c.a1),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { done() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).clip(Y.control).background(c.fill).padding(horizontal = 14.dp, vertical = 13.dp),
                )
            }
        },
        confirmButton = { TextButton(done) { Text(confirm, color = c.a1, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = c.fg, style = MaterialTheme.typography.labelLarge) } },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}
