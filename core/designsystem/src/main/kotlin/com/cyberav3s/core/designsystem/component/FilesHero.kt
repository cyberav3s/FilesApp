package com.cyberav3s.core.designsystem.component

import com.cyberav3s.core.designsystem.icon.FilesIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.theme.FilesTheme

@Composable
fun FilesHero(
    icon: Int,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    iconTint: androidx.compose.ui.graphics.Color = FilesTheme.colors.textPrimary,
) {
    val tile = if (compact) 72.dp else 96.dp
    Column(
        modifier = modifier.width(if (compact) 260.dp else 280.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = if (compact) 4.dp else 0.dp)
                .size(tile)
                .clip(RoundedCornerShape(if (compact) 22.dp else 32.dp))
                .background(FilesTheme.colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            FilesIcon(id = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(if (compact) 34.dp else 48.dp))
        }
        Text(
            text = title,
            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            color = FilesTheme.colors.textPrimary, textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = FilesTheme.colors.textSecondary, textAlign = TextAlign.Center,
        )
    }
}
