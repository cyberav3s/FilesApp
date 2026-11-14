package com.cyberav3s.feature.safe.impl

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme

@Composable
internal fun PinDots(entered: Int, length: Int, error: Boolean, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    val description = stringResource(R.string.safe_pin_progress, entered, length)
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    val reduced = com.cyberav3s.core.designsystem.motion.reduceMotion
    androidx.compose.runtime.LaunchedEffect(error) {
        if (error && !reduced) {
            val d = com.cyberav3s.core.designsystem.motion.FilesMotion.SHAKE_DISTANCE
            for (target in listOf(d, -d, d, -d)) shake.animateTo(target, androidx.compose.animation.core.tween(com.cyberav3s.core.designsystem.motion.FilesMotion.SHAKE_STEP))
            shake.animateTo(0f, androidx.compose.animation.core.tween(com.cyberav3s.core.designsystem.motion.FilesMotion.SHAKE_STEP))
        }
    }
    Row(
        modifier.semantics { stateDescription = description }.offset { androidx.compose.ui.unit.IntOffset(shake.value.dp.roundToPx(), 0) },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(length) { i ->
            val filled = i < entered
            val tint = if (error) colors.danger else colors.textPrimary
            Box(
                Modifier.size(16.dp).clip(CircleShape)
                    .background(if (filled || error) tint else colors.surfaceHigh),
            )
        }
    }
}

@Composable
internal fun PinKeypad(onDigit: (Int) -> Unit, onBackspace: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier, onBiometric: (() -> Unit)? = null) {
    val haptics = LocalHapticFeedback.current
    val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-1, 0, -2))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                row.forEach { key ->
                    when (key) {
                        -1 -> if (onBiometric != null) {
                            KeyButton(true, stringResource(R.string.safe_bio_key), { onBiometric() }) {
                                FilesIcon(FilesIcons.Fingerprint, null, Modifier.size(28.dp), tint = FilesTheme.colors.brand)
                            }
                        } else Spacer(Modifier.size(72.dp))
                        -2 -> KeyButton(enabled, stringResource(R.string.safe_backspace), { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onBackspace() }) {
                            FilesIcon(FilesIcons.Backspace, null, Modifier.size(24.dp), tint = FilesTheme.colors.textPrimary)
                        }
                        else -> KeyButton(enabled, key.toString(), { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onDigit(key) }) {
                            Text(key.toString(), style = KeyText, color = FilesTheme.colors.textPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyButton(enabled: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(72.dp).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).background(FilesTheme.colors.surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

private val KeyText = TextStyle(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)

@Composable
internal fun PinHeader(title: String, subtitle: String?, showLock: Boolean, isError: Boolean, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (showLock) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(colors.surface), contentAlignment = Alignment.Center) {
                FilesIcon(FilesIcons.LockRound, null, Modifier.size(30.dp), tint = if (isError) colors.danger else colors.textSecondary)
            }
            Spacer(Modifier.height(20.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = if (isError) colors.danger else colors.textPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.TopCenter) {
            if (subtitle != null) Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
