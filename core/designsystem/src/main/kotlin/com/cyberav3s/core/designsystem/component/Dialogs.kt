package com.cyberav3s.core.designsystem.component

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.cyberav3s.core.designsystem.theme.FilesTheme

@Composable
fun FilesDialog(
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    dismissible: Boolean = true,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = FilesTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = dismissible, dismissOnClickOutside = dismissible),
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val view = LocalView.current
            val blurPx = with(LocalDensity.current) { 24.dp.roundToPx() }
            SideEffect {
                val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = blurPx }
            }
        }
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 32.dp)) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(shape = shape, elevation = 24.dp, darkAlpha = 0.78f, lightAlpha = 0.82f)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                content?.invoke(this)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { actions() }
            }
        }
    }
}

enum class DialogButtonStyle { Secondary, Primary, Danger }

@Composable
fun RowScope.DialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: DialogButtonStyle = DialogButtonStyle.Secondary,
    enabled: Boolean = true,
) {
    val colors = FilesTheme.colors
    val (bg, fg) = when (style) {
        DialogButtonStyle.Secondary -> colors.surfaceHigh to colors.textPrimary
        DialogButtonStyle.Primary -> colors.brand to colors.onBrand
        DialogButtonStyle.Danger -> colors.danger to colors.onBrand
    }
    Box(
        modifier = modifier.weight(1f).clip(CircleShape).alpha(if (enabled) 1f else 0.4f).background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = fg)
    }
}

@Composable
fun FilesDeleteProgressDialog(
    title: String,
    done: Int,
    total: Int,
    currentName: String,
) {
    val colors = FilesTheme.colors
    val safeTotal = total.coerceAtLeast(1)
    val fraction = (done.toFloat() / safeTotal).coerceIn(0f, 1f)
    FilesDialog(
        onDismissRequest = {},
        dismissible = false,
        title = title,
        body = currentName.ifEmpty { null },
        content = {
            FilesProgressBar(fraction)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$done / $safeTotal", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
            }
        },
        actions = {},
    )
}
