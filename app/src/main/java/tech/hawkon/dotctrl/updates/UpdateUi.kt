package tech.hawkon.dotctrl.updates

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.dotctrl.BuildConfig
import tech.hawkon.dotctrl.R
import tech.hawkon.dotctrl.service.AutoClickAccessibilityService
import tech.hawkon.dotctrl.ui.SettingsRow

@Composable
internal fun UpdateSettingsRow(model: UpdateViewModel) {
    val context = LocalContext.current
    SettingsRow(context.getString(R.string.ui_version), BuildConfig.VERSION_NAME,
        Icons.Outlined.Update, onClick = model::open)
}

/** Kept at the activity root so navigation does not interrupt downloads or permission results. */
@Composable
internal fun UpdateHost(model: UpdateViewModel) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val state by model.state.collectAsStateWithLifecycle()
    var permissionResultPending by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permissionResultPending = true
    }
    val installer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Cancellation leaves the verified file available for another explicit install attempt.
    }
    DisposableEffect(owner, model) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) model.setForeground(true)
            if (event == Lifecycle.Event.ON_PAUSE) model.setForeground(false)
        }
        owner.lifecycle.addObserver(observer)
        model.setForeground(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose { owner.lifecycle.removeObserver(observer); model.setForeground(false) }
    }
    LaunchedEffect(permissionResultPending, state.phase) {
        if (permissionResultPending && state.phase == UpdatePhase.READY) {
            permissionResultPending = false
            model.installPermissionReturned(context.packageManager.canRequestPackageInstalls())
        }
    }
    LaunchedEffect(state.installRequestId) {
        if (state.installRequested) {
            model.consumeInstallRequest()
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                try {
                    val uri = model.installerUri()
                    AutoClickAccessibilityService.instance?.stop(context.getString(R.string.update_stopped_for_install))
                    if (!context.packageManager.canRequestPackageInstalls()) {
                        permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                    } else {
                        installer.launch(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }
                } catch (failure: Exception) {
                    model.installFailed((failure as? UpdateException)?.error ?: UpdateError.INSTALL_UNAVAILABLE)
                }
            }
        }
    }
    if (state.dialogVisible) {
        UpdateDialog(state, model::dismiss, model::download, model::cancelDownload, model::requestInstall, model::check,
            onReleasePage = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.release?.pageUrl ?: RELEASES_URL))) }
                    .onFailure { model.installFailed(UpdateError.INSTALL_UNAVAILABLE) }
            })
    }
}

private val releaseHeading = Regex("^(#{1,6})\\s+(.+?)\\s*#*$")
private val releaseBullet = Regex("^[-*+]\\s+(.+)$")
private val releaseOrdered = Regex("^(\\d+)[.)]\\s+(.+)$")
private val releaseDivider = Regex("^([-*_])(?:\\s*\\1){2,}\\s*$")
private val releaseInline = Regex("\\[([^\\]]+)\\]\\(([^)\\s]+)\\)|\\*\\*([^*]+)\\*\\*|__([^_]+)__|`([^`]+)`")

private sealed class ReleaseNoteBlock {
    data class Heading(val level: Int, val text: String) : ReleaseNoteBlock()
    data class Paragraph(val text: String) : ReleaseNoteBlock()
    data class ListBlock(val items: List<ReleaseNoteItem>) : ReleaseNoteBlock()
    data class Code(val text: String) : ReleaseNoteBlock()
    object Divider : ReleaseNoteBlock()
}

private data class ReleaseNoteItem(val marker: String, val text: String)

private fun parseReleaseNotes(notes: String): List<ReleaseNoteBlock> {
    val blocks = mutableListOf<ReleaseNoteBlock>()
    val paragraph = mutableListOf<String>()
    val items = mutableListOf<ReleaseNoteItem>()
    val code = mutableListOf<String>()
    var inCode = false

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks += ReleaseNoteBlock.Paragraph(paragraph.joinToString("\n"))
            paragraph.clear()
        }
    }
    fun flushList() {
        if (items.isNotEmpty()) {
            blocks += ReleaseNoteBlock.ListBlock(items.toList())
            items.clear()
        }
    }

    for (rawLine in notes.replace("\r\n", "\n").replace('\r', '\n').lines()) {
        if (inCode) {
            if (rawLine.trimStart().startsWith("```")) {
                if (code.isNotEmpty()) blocks += ReleaseNoteBlock.Code(code.joinToString("\n"))
                code.clear()
                inCode = false
            } else {
                code += rawLine
            }
            continue
        }
        val line = rawLine.trim()
        if (line.startsWith("```")) {
            flushParagraph()
            flushList()
            inCode = true
            continue
        }
        if (line.isEmpty()) {
            flushParagraph()
            flushList()
            continue
        }
        val heading = releaseHeading.matchEntire(line)
        if (heading != null) {
            flushParagraph()
            flushList()
            blocks += ReleaseNoteBlock.Heading(heading.groupValues[1].length, heading.groupValues[2])
            continue
        }
        if (releaseDivider.matches(line)) {
            flushParagraph()
            flushList()
            blocks += ReleaseNoteBlock.Divider
            continue
        }
        val bullet = releaseBullet.matchEntire(line)
        if (bullet != null) {
            flushParagraph()
            items += ReleaseNoteItem("•", bullet.groupValues[1])
            continue
        }
        val ordered = releaseOrdered.matchEntire(line)
        if (ordered != null) {
            flushParagraph()
            items += ReleaseNoteItem(ordered.groupValues[1] + ".", ordered.groupValues[2])
            continue
        }
        flushList()
        paragraph += line
    }
    if (inCode && code.isNotEmpty()) blocks += ReleaseNoteBlock.Code(code.joinToString("\n"))
    flushParagraph()
    flushList()
    return blocks
}

private fun inlineReleaseMarkdown(text: String): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var cursor = 0
    for (match in releaseInline.findAll(text)) {
        if (match.range.first > cursor) builder.append(text.substring(cursor, match.range.first))
        val groups = match.groups
        val label = groups[1]?.value
        if (label != null) {
            // Keep the visible label of a Markdown link; release notes stay non-interactive here.
            builder.append(label)
        } else if (groups[3] != null) {
            builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            builder.append(groups[3]!!.value)
            builder.pop()
        } else if (groups[4] != null) {
            builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            builder.append(groups[4]!!.value)
            builder.pop()
        } else if (groups[5] != null) {
            builder.pushStyle(SpanStyle(fontFamily = FontFamily.Monospace))
            builder.append(groups[5]!!.value)
            builder.pop()
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) builder.append(text.substring(cursor))
    return builder.toAnnotatedString()
}

@Composable
private fun ReleaseNotes(notes: String, modifier: Modifier = Modifier) {
    val blocks = remember(notes) { parseReleaseNotes(notes) }
    val bodyStyle = MaterialTheme.typography.bodyMedium
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is ReleaseNoteBlock.Heading -> Text(
                    inlineReleaseMarkdown(block.text),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        3 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                is ReleaseNoteBlock.Paragraph -> Text(
                    inlineReleaseMarkdown(block.text),
                    style = bodyStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is ReleaseNoteBlock.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Text(item.marker, Modifier.width(18.dp), style = bodyStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                inlineReleaseMarkdown(item.text),
                                Modifier.weight(1f),
                                style = bodyStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                is ReleaseNoteBlock.Code -> Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Text(
                        block.text,
                        Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ReleaseNoteBlock.Divider -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            }
        }
    }
}

@Composable
internal fun UpdateDialog(state: UpdateState, onDismiss: () -> Unit, onDownload: () -> Unit,
    onCancel: () -> Unit, onInstall: () -> Unit, onCheck: () -> Unit, onReleasePage: () -> Unit) {
    val context = LocalContext.current
    val bodyHeight = (LocalConfiguration.current.screenHeightDp.dp - 240.dp).coerceIn(80.dp, 180.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(),
        title = { Text(context.getString(R.string.update_check)) },
        text = {
            Column(Modifier.fillMaxWidth().height(bodyHeight).verticalScroll(rememberScrollState()).heightIn(min = bodyHeight),
                verticalArrangement = Arrangement.spacedBy(12.dp,
                    if (state.release == null) Alignment.CenterVertically else Alignment.Top)) {
                state.release?.let { release ->
                    Text(context.getString(R.string.update_version_found, release.version), style = MaterialTheme.typography.titleMedium)
                    release.apk?.let { Text(Formatter.formatShortFileSize(context, it.size)) }
                }
                when (state.phase) {
                    UpdatePhase.IDLE, UpdatePhase.CHECKING -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(context.getString(R.string.update_checking))
                    }
                    UpdatePhase.CURRENT -> Text(context.getString(if (state.noRelease) R.string.update_no_release else R.string.update_current))
                    UpdatePhase.AVAILABLE -> {
                        ReleaseNotes(state.release?.notes?.ifBlank { context.getString(R.string.update_no_notes) }.orEmpty())
                        if (state.release?.apk == null) Text(context.getString(R.string.update_no_apk))
                    }
                    UpdatePhase.DOWNLOADING -> {
                        if (state.total > 0) LinearProgressIndicator(
                            progress = { (state.downloaded.toFloat() / state.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(context.getString(R.string.update_download_progress, Formatter.formatShortFileSize(context, state.downloaded),
                            Formatter.formatShortFileSize(context, state.total.coerceAtLeast(0))))
                        Text(context.getString(R.string.update_background_hint))
                    }
                    UpdatePhase.VERIFYING -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(context.getString(R.string.update_verifying))
                    }
                    UpdatePhase.READY -> Text(context.getString(R.string.update_ready))
                    UpdatePhase.ERROR -> Unit
                }
                state.error?.let { Text(context.getString(it.messageRes()), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            when (state.phase) {
                UpdatePhase.AVAILABLE -> if (state.release?.apk != null) {
                    Button(onClick = onDownload) { Text(context.getString(R.string.update_download_install)) }
                } else TextButton(onClick = onReleasePage) { Text(context.getString(R.string.update_release_page)) }
                UpdatePhase.DOWNLOADING -> TextButton(onClick = onCancel) { Text(context.getString(R.string.update_cancel_download)) }
                UpdatePhase.READY -> Button(onClick = onInstall) { Text(context.getString(R.string.update_install)) }
                UpdatePhase.ERROR -> TextButton(onClick = {
                    if (state.release?.apk != null && state.error?.canRetryDownload == true) onDownload() else onCheck()
                }) { Text(context.getString(R.string.update_retry)) }
                UpdatePhase.CURRENT -> TextButton(onClick = onDismiss) { Text(context.getString(R.string.ui_close)) }
                else -> Unit
            }
        },
        dismissButton = {
            Row {
                if (state.phase == UpdatePhase.ERROR && state.release != null)
                    TextButton(onClick = onReleasePage) { Text(context.getString(R.string.update_release_page)) }
                if (state.phase != UpdatePhase.CURRENT)
                    TextButton(onClick = onDismiss) { Text(context.getString(R.string.update_later)) }
            }
        },
    )
}

internal fun UpdateError.messageRes(): Int = when (this) {
    UpdateError.NETWORK -> R.string.update_error_network
    UpdateError.TIMEOUT -> R.string.update_error_timeout
    UpdateError.RATE_LIMIT -> R.string.update_error_rate_limit
    UpdateError.INVALID_RELEASE -> R.string.update_error_release
    UpdateError.DOWNLOAD_FAILED -> R.string.update_error_download
    UpdateError.NO_SPACE -> R.string.update_error_space
    UpdateError.FILE_MISSING -> R.string.update_error_missing
    UpdateError.INVALID_APK -> R.string.update_error_apk
    UpdateError.WRONG_PACKAGE -> R.string.update_error_package
    UpdateError.OLD_APK -> R.string.update_error_old
    UpdateError.SIGNATURE_MISMATCH -> R.string.update_error_signature
    UpdateError.INSTALL_PERMISSION -> R.string.update_error_permission
    UpdateError.INSTALL_UNAVAILABLE -> R.string.update_error_install
}
