package app.yanos.android.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.yanos.android.Config
import app.yanos.android.R
import app.yanos.android.data.DriveFile
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The glyph and colour for a kind of file, as in the web app. */
fun fileLook(f: DriveFile): Pair<ImageVector, String> {
    val m = f.mime
    val n = f.name.lowercase()
    return when {
        m.startsWith("image/") -> YIcons.Image to "teal"
        m.startsWith("video/") -> YIcons.Film to "violet"
        f.isAudio -> YIcons.Wave to "pink"
        m == "application/pdf" || n.endsWith(".pdf") -> YIcons.Pdf to "red"
        m.contains("sheet") || m.contains("excel") || n.endsWith(".csv") || n.endsWith(".xlsx") -> YIcons.Sheet to "green"
        m.contains("zip") || m.contains("compressed") || m.contains("tar") || n.endsWith(".rar") || n.endsWith(".7z") -> YIcons.Zip to "slate"
        m.startsWith("text/") || m.contains("document") || m.contains("word") || n.endsWith(".docx") -> YIcons.Doc to "blue"
        else -> YIcons.File to "slate"
    }
}

/** Drive: folders and files in the person's Telegram, with search, upload and everything a file can do. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriveScreen(vm: AppViewModel) {
    val c = Y.colors
    val context = LocalContext.current
    val drive: DriveModel = viewModel()
    val folder by drive.folder.collectAsStateWithLifecycle()
    val listing by drive.listing.collectAsStateWithLifecycle()
    val loading by drive.loading.collectAsStateWithLifecycle()
    val failed by drive.failed.collectAsStateWithLifecycle()
    val opening by drive.opening.collectAsStateWithLifecycle()
    val storedQuery by drive.query.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(storedQuery) }
    var fileMenu by remember { mutableStateOf<DriveFile?>(null) }
    var folderMenu by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<DriveDialog?>(null) }
    var viewing by remember { mutableStateOf<DriveFile?>(null) }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.uploads.start(uris, folder, music = false)
    }
    LaunchedEffect(query) {
        delay(350)
        drive.search(query)
    }
    BackHandler(folder.isNotEmpty() || query.isNotEmpty()) {
        if (query.isNotEmpty()) query = "" else drive.up()
    }

    val open = { f: DriveFile ->
        when {
            !f.openable -> fileMenu = f
            f.isImage -> viewing = f
            f.isVideo -> scope.launch { drive.url(f)?.let { VideoActivity.start(context, it, f.name) } }
            f.isAudio -> vm.player.play(listOf(f), 0)
            else -> drive.openElsewhere(context, f)
        }
        Unit
    }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = loading && listing != null, onRefresh = drive::load, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
                item {
                    val l = listing
                    Header(
                        stringResource(R.string.drive),
                        if (l != null) pluralStringResource(R.plurals.usage, l.count, l.count, formatSize(context, l.bytes)) + " · Telegram" else null,
                    ) {
                        GlassButton(YIcons.FolderPlus, stringResource(R.string.new_folder), { dialog = DriveDialog.NewFolder })
                    }
                }
                item { SearchField(query, { query = it }, stringResource(R.string.find_file)) }
                if (query.isBlank()) item { Crumbs(folder, drive::go) } else item { Spacer(Modifier.height(14.dp)) }

                val l = listing
                when {
                    l == null && failed -> item {
                        EmptyCard(stringResource(R.string.offline_t), stringResource(R.string.offline)) { PrimaryButton(stringResource(R.string.retry), drive::load) }
                    }
                    l == null -> item { Box(Modifier.fillMaxWidth().height(240.dp)) { Spinner() } }
                    l.folders.isEmpty() && l.files.isEmpty() -> item {
                        val searching = query.isNotBlank()
                        EmptyCard(
                            stringResource(if (searching) R.string.nothing_found else R.string.drive_empty),
                            if (searching) stringResource(R.string.nothing_found_s) else stringResource(R.string.drive_empty_s, Config.BOT),
                            top = { Tile(YIcons.Upload, Gradients.of("tg"), size = 60.dp) },
                        ) { if (!searching) PrimaryButton(stringResource(R.string.upload), { pick.launch(arrayOf("*/*")) }, icon = YIcons.Upload) }
                    }
                    else -> {
                        val rows = l.folders.size + l.files.size
                        itemsIndexed(l.folders, key = { _, f -> "d:" + f.name }) { i, f ->
                            val path = if (folder.isEmpty()) f.name else "$folder/${f.name}"
                            RowBox(i, rows) {
                                Item(
                                    f.name, sub = pluralStringResource(R.plurals.n_files, f.count, f.count),
                                    icon = YIcons.Drive, brush = Gradients.of("orange"),
                                    trailing = { RoundButton(YIcons.More, stringResource(R.string.more), { folderMenu = path }, size = 36.dp, iconSize = 20.dp, tint = c.muted) },
                                    onClick = { drive.go(path) },
                                )
                            }
                        }
                        itemsIndexed(l.files, key = { _, f -> f.id }) { i, f ->
                            RowBox(l.folders.size + i, rows) {
                                FileRow(f, searching = query.isNotBlank(), busy = opening == f.id, onOpen = { open(f) }, onMenu = { fileMenu = f })
                            }
                        }
                    }
                }
            }
        }

        // Upload, floating above the tab bar.
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = LocalBottomSpace.current + 4.dp)
                .size(58.dp).shadow(14.dp, CircleShape).clip(CircleShape).background(c.accent).press({ pick.launch(arrayOf("*/*")) }),
            contentAlignment = Alignment.Center,
        ) { Icon(YIcons.Upload, stringResource(R.string.upload), Modifier.size(26.dp), tint = Color.White) }
    }

    fileMenu?.let { f -> FileSheet(f, drive, vm, onOpen = { fileMenu = null; open(f) }, onDialog = { fileMenu = null; dialog = it }) { fileMenu = null } }
    folderMenu?.let { p ->
        Sheet({ folderMenu = null }) {
            Item(p.substringAfterLast('/'), sub = p, icon = YIcons.Drive, brush = Gradients.of("orange"))
            SheetAction(YIcons.Edit, stringResource(R.string.rename), { folderMenu = null; dialog = DriveDialog.RenameFolder(p) })
            SheetAction(YIcons.Move, stringResource(R.string.move), { folderMenu = null; dialog = DriveDialog.MoveFolder(p) })
            SheetAction(YIcons.Trash, stringResource(R.string.delete_folder), { folderMenu = null; dialog = DriveDialog.DeleteFolder(p) }, color = Danger)
        }
    }
    when (val d = dialog) {
        null -> Unit
        DriveDialog.NewFolder -> Prompt(stringResource(R.string.new_folder), "", stringResource(R.string.ok), drive::newFolder, { dialog = null })
        is DriveDialog.Rename -> Prompt(stringResource(R.string.rename), d.f.name, stringResource(R.string.ok), { drive.rename(d.f, it) }, { dialog = null })
        is DriveDialog.Move -> Prompt(stringResource(R.string.move), d.f.folder, stringResource(R.string.move), { drive.move(d.f, it) }, { dialog = null }, hint = stringResource(R.string.move_hint), allowEmpty = true)
        is DriveDialog.Delete -> Confirm(stringResource(R.string.delete_q), d.f.name, stringResource(R.string.delete), { drive.delete(d.f) }, { dialog = null })
        is DriveDialog.RenameFolder -> Prompt(stringResource(R.string.rename), d.path.substringAfterLast('/'), stringResource(R.string.ok), { drive.renameFolder(d.path, it) }, { dialog = null })
        is DriveDialog.MoveFolder -> Prompt(stringResource(R.string.move), d.path.substringBeforeLast('/', ""), stringResource(R.string.move), { drive.moveFolder(d.path, it) }, { dialog = null }, hint = stringResource(R.string.move_hint), allowEmpty = true)
        is DriveDialog.DeleteFolder -> Confirm(stringResource(R.string.delete_folder) + "?", d.path, stringResource(R.string.delete), { drive.deleteFolder(d.path) }, { dialog = null })
    }
    viewing?.let { f -> ImageViewer(f, drive) { viewing = null } }
}

sealed interface DriveDialog {
    data object NewFolder : DriveDialog
    data class Rename(val f: DriveFile) : DriveDialog
    data class Move(val f: DriveFile) : DriveDialog
    data class Delete(val f: DriveFile) : DriveDialog
    data class RenameFolder(val path: String) : DriveDialog
    data class MoveFolder(val path: String) : DriveDialog
    data class DeleteFolder(val path: String) : DriveDialog
}

/** One glass list made of separate rows: round corners on the first and the last. */
@Composable
private fun RowBox(i: Int, n: Int, content: @Composable () -> Unit) {
    val c = Y.colors
    val shape = when {
        n == 1 -> RoundedCornerShape(24.dp)
        i == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        i == n - 1 -> RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
        else -> RoundedCornerShape(0.dp)
    }
    Column(Modifier.padding(horizontal = 16.dp).clip(shape).background(c.glass)) {
        if (i > 0) Line()
        content()
    }
}

@Composable
private fun Crumbs(folder: String, go: (String) -> Unit) {
    val c = Y.colors
    val parts = if (folder.isEmpty()) emptyList() else folder.split('/')
    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        item {
            Text(
                stringResource(R.string.drive), style = MaterialTheme.typography.labelLarge, color = if (parts.isEmpty()) c.fg else c.a1,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).press({ go("") }).padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        itemsIndexed(parts) { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(YIcons.Chevron, null, Modifier.size(14.dp), tint = c.hint)
                Text(
                    p, style = MaterialTheme.typography.labelLarge, color = if (i == parts.lastIndex) c.fg else c.a1,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).press({ go(parts.take(i + 1).joinToString("/")) }).padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun FileThumb(f: DriveFile, size: androidx.compose.ui.unit.Dp) {
    val (icon, color) = fileLook(f)
    if (f.thumb != null) {
        Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Gradients.of(color))) {
            AsyncImage(f.thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    } else Tile(icon, Gradients.of(color), size = size)
}

@Composable
private fun FileRow(f: DriveFile, searching: Boolean, busy: Boolean, onOpen: () -> Unit, onMenu: () -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    Item(
        f.name,
        sub = listOfNotNull(formatSize(context, f.size), formatDate(f.created), f.folder.takeIf { searching && it.isNotEmpty() }).joinToString(" · "),
        leading = { FileThumb(f, 40.dp) },
        trailing = {
            if (busy) CircularProgressIndicator(Modifier.padding(8.dp).size(20.dp), color = c.a1, strokeWidth = 2.dp)
            else RoundButton(YIcons.More, stringResource(R.string.more), onMenu, size = 36.dp, iconSize = 20.dp, tint = c.muted)
        },
        onClick = onOpen,
    )
}

@Composable
private fun FileSheet(f: DriveFile, drive: DriveModel, vm: AppViewModel, onOpen: () -> Unit, onDialog: (DriveDialog) -> Unit, onDismiss: () -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    Sheet(onDismiss) {
        if (f.isImage && f.thumb != null) {
            AsyncImage(
                f.thumb, null,
                Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(200.dp).clip(Y.card).background(c.fill),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.height(8.dp))
        }
        Item(f.name, sub = listOf(formatSize(context, f.size), formatDate(f.created)).joinToString(" · "), leading = { FileThumb(f, 44.dp) })
        if (!f.openable) {
            Text(stringResource(R.string.big_file_app), style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        } else {
            SheetAction(if (f.isAudio) YIcons.Play else YIcons.External, stringResource(if (f.isAudio) R.string.play else R.string.open), onOpen)
            SheetAction(YIcons.Download, stringResource(R.string.download), { onDismiss(); drive.download(f) })
        }
        SheetAction(YIcons.Telegram, stringResource(R.string.send_tg), { onDismiss(); drive.sendToTelegram(f) })
        SheetAction(YIcons.Edit, stringResource(R.string.rename), { onDialog(DriveDialog.Rename(f)) })
        SheetAction(YIcons.Move, stringResource(R.string.move), { onDialog(DriveDialog.Move(f)) })
        SheetAction(YIcons.Trash, stringResource(R.string.delete), { onDialog(DriveDialog.Delete(f)) }, color = Danger)
    }
}
