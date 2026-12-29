package com.cyberav3s.core.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

internal val LocalFilesColors = staticCompositionLocalOf { DarkFilesColors }

object FilesTheme {
    val colors: FilesColors
        @Composable @ReadOnlyComposable get() = LocalFilesColors.current
}

@Composable
fun FilesAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkFilesColors else LightFilesColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.brand, onPrimary = colors.onBrand,
            background = colors.bgApp, onBackground = colors.textPrimary,
            surface = colors.surface, onSurface = colors.textPrimary,
            surfaceVariant = colors.chip, onSurfaceVariant = colors.textSecondary,
            outline = colors.divider, scrim = colors.scrim,
        )
    } else {
        lightColorScheme(
            primary = colors.brand, onPrimary = colors.onBrand,
            background = colors.bgApp, onBackground = colors.textPrimary,
            surface = colors.surface, onSurface = colors.textPrimary,
            surfaceVariant = colors.chip, onSurfaceVariant = colors.textSecondary,
            outline = colors.divider, scrim = colors.scrim,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val capped = androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE))
    CompositionLocalProvider(
        LocalFilesColors provides colors,
        io.github.itshedimisawi.vitro.LocalGlassDarkTheme provides darkTheme,
        androidx.compose.ui.platform.LocalDensity provides capped,
    ) {
        MaterialTheme(colorScheme = scheme, typography = FilesTypography, content = content)
    }
}

const val MAX_FONT_SCALE = 1.15f
const val MIN_FONT_SCALE = 0.85f

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
