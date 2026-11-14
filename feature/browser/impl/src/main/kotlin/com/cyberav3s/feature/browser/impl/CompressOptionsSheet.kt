package com.cyberav3s.feature.browser.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.archive.ArchiveEngine
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSlider
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.ArchiveFormat
import com.cyberav3s.core.model.ArchiveOptions
import com.cyberav3s.core.model.CompressionLevel
import com.cyberav3s.core.model.SevenZipMethod
import com.cyberav3s.core.model.ZipEncryption
import com.cyberav3s.core.model.ZipMethod
import com.cyberav3s.core.ui.formatFileSize
import java.io.File
import kotlin.math.roundToInt

private enum class Kind(val label: String) { Zip("ZIP"), SevenZ("7z"), Tar("TAR"), Gz("GZ"), Bz2("BZ2"), Xz("XZ"), Rar("RAR") }
private enum class TarLayer(val label: String, val format: ArchiveFormat) { None("None (.tar)", ArchiveFormat.Tar), Gz("GZ", ArchiveFormat.TarGz), Bz2("BZ2", ArchiveFormat.TarBz2), Xz("XZ", ArchiveFormat.TarXz) }

@Composable
internal fun CompressOptionsSheet(
    paths: List<String>,
    defaultName: String,
    onDismiss: () -> Unit,
    onCreate: (name: String, format: ArchiveFormat, level: CompressionLevel, password: String?, splitMb: Int?, options: ArchiveOptions) -> Unit,
) {
    val colors = FilesTheme.colors
    val single = remember(paths) { paths.singleOrNull()?.let(::File)?.takeIf { it.isFile } }
    var kind by remember { mutableStateOf(Kind.Zip) }
    var name by remember { mutableStateOf(TextFieldValue(defaultName, TextRange(0, defaultName.length))) }
    var level by remember { mutableStateOf(CompressionLevel.Normal) }
    var zipMethod by remember { mutableStateOf(ZipMethod.Deflate) }
    var zipEnc by remember { mutableStateOf<ZipEncryption?>(null) }
    var szMethod by remember { mutableStateOf(SevenZipMethod.Lzma2) }
    var solid by remember { mutableStateOf(true) }
    var szPassword by remember { mutableStateOf(false) }
    var encryptNames by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf(TextFieldValue("")) }
    var split by remember { mutableStateOf(false) }
    var layer by remember { mutableStateOf(TarLayer.None) }
    var preserve by remember { mutableStateOf(true) }
    var follow by remember { mutableStateOf(false) }
    var numeric by remember { mutableIntStateOf(6) }
    var keepOriginal by remember { mutableStateOf(true) }
    var extreme by remember { mutableStateOf(false) }
    var memoryWarning by remember { mutableStateOf(false) }

    val format = when (kind) {
        Kind.Zip -> ArchiveFormat.Zip; Kind.SevenZ -> ArchiveFormat.SevenZ; Kind.Tar -> layer.format
        Kind.Gz -> ArchiveFormat.Gz; Kind.Bz2 -> ArchiveFormat.Bz2; Kind.Xz -> ArchiveFormat.Xz; Kind.Rar -> ArchiveFormat.Rar
    }
    val singleKind = kind == Kind.Gz || kind == Kind.Bz2 || kind == Kind.Xz
    val baseName = if (singleKind && single != null) single.name else name.text.trim()
    val needsPassword = (kind == Kind.Zip && zipEnc != null) || (kind == Kind.SevenZ && szPassword)
    val valid = kind != Kind.Rar && baseName.isNotBlank() && (!needsPassword || password.text.isNotEmpty())
    val levelLabel = stringResource(when (level) { CompressionLevel.Fast -> R.string.level_fast; CompressionLevel.Normal -> R.string.level_normal; CompressionLevel.Maximum -> R.string.level_maximum })

    fun create(xzPresetOverride: Int? = null) {
        val opts = ArchiveOptions(
            zipMethod = zipMethod, zipEncryption = zipEnc ?: ZipEncryption.Aes256, sevenZMethod = szMethod,
            solid = kind == Kind.SevenZ && solid, encryptNames = kind == Kind.SevenZ && szPassword && encryptNames,
            preservePermissions = preserve, followSymlinks = follow, keepOriginal = keepOriginal,
            numericLevel = if (singleKind) (xzPresetOverride ?: numeric) else null, xzExtreme = extreme,
        )
        onCreate(baseName, format, level, if (needsPassword) password.text else null, if (kind == Kind.Zip && split) 50 else null, opts)
    }

    FilesBottomSheet(onDismiss, expanded = true) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).imePadding().padding(bottom = 8.dp)) {
            SheetTitle(stringResource(R.string.compress_title))
            if (!singleKind) FilesTextField(name, { name = it }, suffix = "." + format.extension)
            else Text("${single?.name}.${format.extension}", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)

            Label(stringResource(R.string.compress_format))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val kinds = listOf(Kind.Zip, Kind.SevenZ, Kind.Tar) + (if (single != null) listOf(Kind.Gz, Kind.Bz2, Kind.Xz) else emptyList()) + Kind.Rar
                kinds.forEach { k ->
                    Chip(k.label, kind == k, muted = k == Kind.Rar) {
                        kind = k
                        numeric = when (k) { Kind.Bz2 -> 9; Kind.Gz, Kind.Xz -> 6; else -> numeric }
                    }
                }
            }

            when (kind) {
                Kind.Zip -> {
                    Label(stringResource(R.string.zip_method))
                    ChipRow(listOf(ZipMethod.Deflate to stringResource(R.string.zip_deflate), ZipMethod.Store to stringResource(R.string.zip_store)), zipMethod) { zipMethod = it }
                    if (zipMethod == ZipMethod.Deflate) LevelSlider(stringResource(R.string.compress_level, levelLabel), level) { level = it }
                    Label(stringResource(R.string.zip_encryption))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(stringResource(R.string.zip_enc_none), zipEnc == null) { zipEnc = null }
                        Chip("ZipCrypto", zipEnc == ZipEncryption.ZipCrypto) { zipEnc = ZipEncryption.ZipCrypto }
                        Chip("AES‑256", zipEnc == ZipEncryption.Aes256) { zipEnc = ZipEncryption.Aes256 }
                    }
                    if (zipEnc != null) {
                        FilesTextField(password, { password = it }, password = true, modifier = Modifier.padding(top = 8.dp))
                        Hint(stringResource(R.string.zip_enc_hint))
                    }
                    SwitchLine(stringResource(R.string.compress_split), null, split) { split = it }
                }
                Kind.SevenZ -> {
                    val nativeOnly = solid || szPassword
                    Label(stringResource(R.string.sz_method))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(SevenZipMethod.Lzma2, SevenZipMethod.Lzma).forEach { m -> Chip(m.label, szMethod == m, muted = nativeOnly && m != SevenZipMethod.Lzma2) { if (!nativeOnly || m == SevenZipMethod.Lzma2) szMethod = m } }
                        Chip("PPMd", false, muted = true) {}
                        Chip(SevenZipMethod.Bzip2.label, szMethod == SevenZipMethod.Bzip2, muted = nativeOnly) { if (!nativeOnly) szMethod = SevenZipMethod.Bzip2 }
                    }
                    if (nativeOnly) Hint(stringResource(R.string.sz_lzma2_only))
                    LevelSlider(stringResource(R.string.compress_level, levelLabel), level) { level = it }
                    SwitchLine(stringResource(R.string.sz_solid), stringResource(R.string.sz_solid_sub), solid) { solid = it; if (it) szMethod = SevenZipMethod.Lzma2 }
                    SwitchLine(stringResource(R.string.sz_password), null, szPassword) { szPassword = it; if (it) szMethod = SevenZipMethod.Lzma2 }
                    if (szPassword) {
                        FilesTextField(password, { password = it }, password = true)
                        SwitchLine(stringResource(R.string.sz_encrypt_names), stringResource(R.string.sz_encrypt_names_sub), encryptNames) { encryptNames = it }
                    }
                }
                Kind.Tar -> {
                    Label(stringResource(R.string.tar_layer))
                    ChipRow(TarLayer.entries.map { it to it.label }, layer) { layer = it }
                    Hint(stringResource(R.string.tar_layer_hint))
                    if (layer != TarLayer.None) LevelSlider(stringResource(R.string.compress_level, levelLabel), level) { level = it }
                    SwitchLine(stringResource(R.string.tar_preserve), stringResource(R.string.tar_preserve_sub), preserve) { preserve = it }
                    SwitchLine(stringResource(R.string.tar_follow), stringResource(R.string.tar_follow_sub), follow) { follow = it }
                }
                Kind.Gz -> {
                    FilesBanner(FilesIcons.Info, stringResource(R.string.gz_one_file), Modifier.padding(vertical = 8.dp))
                    NumericSlider(stringResource(R.string.gz_level, numeric), numeric, 1..9) { numeric = it }
                    KeepOriginal(single, keepOriginal) { keepOriginal = it }
                }
                Kind.Bz2 -> {
                    Label(stringResource(R.string.bz2_level))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1, 3, 5, 7, 9).forEach { n -> Chip(n.toString(), numeric == n) { numeric = n } } }
                    single?.let { f ->
                        val mbps = 8.0 - (numeric - 1) * 0.625
                        val seconds = (f.length() / (mbps * 1024 * 1024)).roundToInt()
                        Hint(stringResource(R.string.bz2_estimate, durationLabel(seconds), formatFileSize(f.length())))
                    }
                    KeepOriginal(single, keepOriginal) { keepOriginal = it }
                }
                Kind.Xz -> {
                    NumericSlider(stringResource(if (numeric == 6) R.string.xz_preset_default else R.string.xz_preset, numeric), numeric, 0..9) { numeric = it }
                    val (enc, dec) = remember(numeric, extreme) { runCatching { ArchiveEngine().xzMemory(numeric, extreme) }.getOrDefault(0L to 0L) }
                    val nine = remember { runCatching { ArchiveEngine().xzMemory(9, false).first }.getOrDefault(0L) }
                    Hint(stringResource(R.string.xz_memory, formatFileSize(enc), formatFileSize(dec), formatFileSize(nine)))
                    SwitchLine(stringResource(R.string.xz_extreme), stringResource(R.string.xz_extreme_sub), extreme) { extreme = it }
                    KeepOriginal(single, keepOriginal) { keepOriginal = it }
                }
                Kind.Rar -> FilesBanner(FilesIcons.Info, stringResource(R.string.rar_blocked), Modifier.padding(vertical = 8.dp))
            }

            Spacer(Modifier.height(12.dp))
            val createLabel = when {
                kind == Kind.Rar -> stringResource(R.string.compress_create_zip)
                singleKind && single != null -> stringResource(R.string.compress_create_named, "${single.name}.${format.extension}")
                else -> stringResource(R.string.compress_create_format, kind.label)
            }
            FilesPrimaryButton(createLabel, {
                when {
                    kind == Kind.Rar -> kind = Kind.Zip
                    kind == Kind.Xz && xzTooHeavy(numeric, extreme) -> memoryWarning = true
                    else -> create()
                }
            }, enabled = valid || kind == Kind.Rar)
        }
    }
    if (memoryWarning) {
        FilesDialog(
            onDismissRequest = { memoryWarning = false },
            title = stringResource(R.string.xz_mem_title, numeric),
            body = stringResource(R.string.xz_mem_body, formatFileSize(runCatching { ArchiveEngine().xzMemory(numeric, extreme).first }.getOrDefault(0L)), formatFileSize(Runtime.getRuntime().maxMemory())),
            actions = {
                DialogButton(stringResource(R.string.action_cancel), { memoryWarning = false })
                DialogButton(stringResource(R.string.xz_use_6), { memoryWarning = false; numeric = 6; create(xzPresetOverride = 6) }, style = DialogButtonStyle.Primary)
            },
        )
    }
}

private fun xzTooHeavy(preset: Int, extreme: Boolean): Boolean {
    val need = runCatching { ArchiveEngine().xzMemory(preset, extreme).first }.getOrDefault(0L)
    return need > Runtime.getRuntime().maxMemory() * 0.6
}

@Composable
private fun durationLabel(seconds: Int): String = when {
    seconds < 60 -> stringResource(R.string.duration_seconds, seconds.coerceAtLeast(1))
    else -> stringResource(R.string.duration_minutes, (seconds + 30) / 60)
}

@Composable
private fun Label(text: String) =
    Text(text, Modifier.padding(top = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textSecondary)

@Composable
private fun Hint(text: String) =
    Text(text, Modifier.padding(top = 6.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = FilesTheme.colors.textTertiary)

@Composable
private fun Chip(text: String, selected: Boolean, muted: Boolean = false, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Text(
        text,
        Modifier.alpha(if (muted) 0.45f else 1f).clip(RoundedCornerShape(8.dp)).background(if (selected) colors.surfaceHigh else colors.chip)
            .border(1.dp, if (selected) colors.brand else colors.border, RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge, color = colors.textPrimary,
    )
}

@Composable
private fun <T> ChipRow(items: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (v, label) -> Chip(label, v == selected) { onSelect(v) } }
    }
}

@Composable
private fun LevelSlider(label: String, level: CompressionLevel, onChange: (CompressionLevel) -> Unit) {
    Label(label)
    FilesSlider(
        value = when (level) { CompressionLevel.Fast -> 0f; CompressionLevel.Normal -> 0.5f; CompressionLevel.Maximum -> 1f },
        onValueChange = { v -> onChange(if (v < 0.25f) CompressionLevel.Fast else if (v < 0.75f) CompressionLevel.Normal else CompressionLevel.Maximum) },
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun NumericSlider(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Label(label)
    val span = (range.last - range.first).toFloat()
    FilesSlider(
        value = (value - range.first) / span,
        onValueChange = { v -> onChange((range.first + (v * span).roundToInt()).coerceIn(range)) },
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun SwitchLine(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = FilesTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        }
        FilesSwitch(checked, onChange)
    }
}

@Composable
private fun KeepOriginal(file: File?, checked: Boolean, onChange: (Boolean) -> Unit) =
    SwitchLine(stringResource(R.string.keep_original), if (checked) null else stringResource(R.string.keep_original_off, file?.name.orEmpty()), checked, onChange)
