package com.cyberav3s.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme

@Composable
fun FileTile(icon: Int, modifier: Modifier = Modifier, size: Dp = 52.dp, iconSize: Dp = 20.dp, tint: Color? = null) {
    val colors = FilesTheme.colors
    val glow = if (tint == null) colors.tileGlow
    else androidx.compose.ui.graphics.lerp(if (colors.isDark) Color(0xFF242424) else Color(0xFFE6E8EC), tint, if (colors.isDark) 0.16f else 0.22f)
    Box(
        modifier.size(size).clip(RoundedCornerShape(8.dp)).drawBehind {
            drawRect(colors.tile)
            innerShadow(glow, blur = 9.dp.toPx(), spread = 6.dp.toPx(), radius = 8.dp.toPx())
        },
        contentAlignment = Alignment.Center,
    ) { FilesIcon(icon, null, Modifier.size(iconSize), tint = tint ?: colors.textPrimary) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.innerShadow(color: Color, blur: Float, spread: Float, radius: Float) {
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = spread * 2f
            this.color = color.toArgb()
            if (blur > 0f) maskFilter = android.graphics.BlurMaskFilter(blur, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radius, radius, paint)
    }
}

@Composable
fun SelectionCheck(modifier: Modifier = Modifier) {
    Box(modifier.size(24.dp).background(FilesTheme.colors.brand, CircleShape), contentAlignment = Alignment.Center) {
        FilesIcon(FilesIcons.Check, null, Modifier.size(16.dp), tint = FilesTheme.colors.onBrand)
    }
}

@Composable
fun FilesSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, label = "switch")
    Box(
        modifier.size(width = 48.dp, height = 28.dp).clip(CircleShape)
            .background(if (checked) colors.brand else colors.surfaceHigh)
            .toggleable(value = checked, enabled = onCheckedChange != null, role = Role.Switch, onValueChange = { onCheckedChange?.invoke(it) }),
    ) {
        Box(Modifier.offset(x = x).align(Alignment.CenterStart).size(24.dp).background(Color.White, CircleShape))
    }
}

@Composable
fun ControlChip(icon: Int, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = true) {
    val colors = FilesTheme.colors
    Row(
        modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(8.dp)).background(if (selected) colors.surfaceHigh else colors.chip)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIcon(icon, null, Modifier.size(16.dp), tint = colors.textPrimary)
        Text(text, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
    }
}

@Composable
fun Breadcrumb(segments: List<String>, onSegmentClick: (index: Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    val scroll = rememberScrollState()
    LaunchedEffect(segments) { scroll.scrollTo(scroll.maxValue) }
    Row(modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        segments.forEachIndexed { i, name ->
            val last = i == segments.lastIndex
            Text(
                name, style = MaterialTheme.typography.labelMedium, color = if (last) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = !last) { onSegmentClick(i) }.padding(vertical = 8.dp, horizontal = 2.dp),
            )
            if (!last) FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(14.dp), tint = colors.textTertiary)
        }
    }
}

@Composable
fun FilesFab(icon: Int, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.bottomAction().size(56.dp).clip(RoundedCornerShape(16.dp)).background(FilesTheme.colors.brand).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { FilesIcon(icon, contentDescription, Modifier.size(24.dp), tint = FilesTheme.colors.onBrand) }
}

@Composable
fun FilesProgressBar(progress: Float, modifier: Modifier = Modifier, color: Color = FilesTheme.colors.brand) {
    val shown by androidx.compose.animation.core.animateFloatAsState(
        progress.coerceIn(0f, 1f),
        com.cyberav3s.core.designsystem.motion.FilesMotion.linear(com.cyberav3s.core.designsystem.motion.FilesMotion.PROGRESS_STEP, com.cyberav3s.core.designsystem.motion.reduceMotion),
        label = "progress",
    )
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(FilesTheme.colors.surfaceHigh)) {
        Box(Modifier.fillMaxWidth(shown).height(6.dp).clip(CircleShape).background(color))
    }
}

@Composable
fun FilesBanner(icon: Int, text: String, modifier: Modifier = Modifier, iconTint: Color? = null, bordered: Boolean = true) {
    val colors = FilesTheme.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surface)
            .then(if (bordered) Modifier.border(1.dp, colors.border, RoundedCornerShape(12.dp)) else Modifier).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIcon(icon, null, Modifier.size(20.dp), tint = iconTint ?: colors.textSecondary)
        Text(text, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
    }
}

data class ActionBarItem(val icon: Int, val label: String, val onClick: () -> Unit, val enabled: Boolean = true)

@Composable
fun FilesActionBar(items: List<ActionBarItem>, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    val shape = RoundedCornerShape(32.dp)
    Row(
        modifier
            .bottomAction()
            .liquidGlass(shape = shape, backdrop = LocalGlassBackdrop.current)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { item ->
            Column(
                Modifier.clip(RoundedCornerShape(24.dp)).alpha(if (item.enabled) 1f else 0.4f)
                    .clickable(enabled = item.enabled, role = Role.Button, onClick = item.onClick).padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                FilesIcon(item.icon, null, Modifier.size(22.dp), tint = colors.textPrimary)
                Text(item.label, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
fun FilesTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    error: String? = null,
    onDone: () -> Unit = {},
    focusRequester: FocusRequester? = null,
    password: Boolean = false,
    /** Shown in the empty field, e.g. "Folder name". */
    placeholder: String? = null,
) {
    val colors = FilesTheme.colors
    val shape = RoundedCornerShape(12.dp)
    var reveal by remember { mutableStateOf(false) }
    // The suffix (a file's extension) is drawn as part of the text, so it sits right after the name with no gap.
    val suffixColor = colors.textSecondary
    val suffixTransform = remember(suffix, suffixColor) { suffix?.let { SuffixTransformation(it, suffixColor) } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(shape).background(colors.chip)
                .border(1.dp, if (error != null) colors.danger else colors.border, shape).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value, onValueChange = onValueChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.brand),
                visualTransformation = when {
                    password && !reveal -> androidx.compose.ui.text.input.PasswordVisualTransformation()
                    suffixTransform != null && !password -> suffixTransform
                    else -> androidx.compose.ui.text.input.VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = if (password) androidx.compose.ui.text.input.KeyboardType.Password else androidx.compose.ui.text.input.KeyboardType.Text),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (placeholder != null && value.text.isEmpty()) {
                            Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.textTertiary, maxLines = 1)
                        }
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).let { if (focusRequester != null) it.focusRequester(focusRequester) else it },
            )
            if (password) FilesIcon(FilesIcons.Visibility, null, Modifier.size(22.dp).clickable(role = Role.Button) { reveal = !reveal }, tint = colors.textSecondary)
        }
        if (error != null) Text(error, style = MaterialTheme.typography.labelMedium, color = colors.danger)
    }
}

/** Appends a non-editable suffix in a secondary colour; the cursor can't move into it. */
private class SuffixTransformation(private val suffix: String, private val color: Color) : androidx.compose.ui.text.input.VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): androidx.compose.ui.text.input.TransformedText {
        val out = androidx.compose.ui.text.buildAnnotatedString {
            append(text)
            pushStyle(androidx.compose.ui.text.SpanStyle(color = color))
            append(suffix)
            pop()
        }
        val length = text.length
        return androidx.compose.ui.text.input.TransformedText(out, object : androidx.compose.ui.text.input.OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset
            override fun transformedToOriginal(offset: Int) = offset.coerceAtMost(length)
        })
    }
}

@Composable
fun SettingsRow(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = {
        FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = FilesTheme.colors.textTertiary)
    },
) {
    val colors = FilesTheme.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        }
        trailing?.invoke()
    }
}

@Composable
fun FilesSnackbar(
    message: String,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = FilesTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val content: @Composable (Modifier) -> Unit = { m ->
        Row(
            m.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(colors.surface).border(1.dp, colors.border, shape).padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(message, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            if (actionLabel != null) Text(actionLabel, Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyLarge, color = colors.brand)
        }
    }
    if (onDismiss == null) {
        content(modifier)
    } else {
        val dismissState = androidx.compose.material3.rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                if (value != androidx.compose.material3.SwipeToDismissBoxValue.Settled) {
                    onDismiss()
                    true
                } else false
            },
        )
        androidx.compose.material3.SwipeToDismissBox(
            state = dismissState,
            modifier = modifier,
            backgroundContent = {},
            content = { content(Modifier) },
        )
    }
}
