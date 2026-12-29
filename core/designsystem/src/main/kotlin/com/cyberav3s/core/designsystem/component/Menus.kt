package com.cyberav3s.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme

@Composable
fun FilesMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = DpOffset(0.dp, 4.dp),
        shape = shape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = null,
    ) {
        Box(modifier = modifier.widthIn(min = 196.dp).liquidGlassSurface(shape = shape)) {
            Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

@Composable
fun FilesMenuItem(
    text: String,
    onClick: () -> Unit,
    icon: Int? = null,
    checked: Boolean? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val colors = FilesTheme.colors
    val tint = when {
        !enabled -> colors.textTertiary
        destructive -> colors.danger
        else -> colors.textPrimary
    }
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyMedium, color = tint) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = icon?.let { { FilesIcon(it, null, Modifier.size(20.dp), tint = if (destructive) colors.danger else colors.textSecondary) } },
        trailingIcon = if (checked == true) ({ FilesIcon(FilesIcons.Check, null, Modifier.size(18.dp), tint = colors.brand) }) else null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    )
}
