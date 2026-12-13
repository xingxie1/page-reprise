package app.pagereprise

import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

internal val ColorScheme.night get() = background.luminance() < .5f

internal enum class ReadingTone(val label: String, val paper: Color) {
    WHITE("净白", Color.White),
    PAPER("纸色", Color(0xFFFFFEF9)),
    NIGHT("夜读", Color(0xFF141E2B))
}

internal val mintColors = lightColorScheme(
    primary = Color(0xFF096B59), onPrimary = Color.White,
    primaryContainer = Color(0xFFE4F2EB), onPrimaryContainer = Color(0xFF143D36),
    secondary = Color(0xFF3B675D), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F1E9), onSecondaryContainer = Color(0xFF096B59),
    tertiary = Color(0xFF835020), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFAF2E3), onTertiaryContainer = Color(0xFF492F21),
    error = Color(0xFF9F4122), errorContainer = Color(0xFFFDEFE6), onErrorContainer = Color(0xFF87391F),
    background = Color.White, onBackground = Color(0xFF1A302E),
    surface = Color.White, onSurface = Color(0xFF1A302E),
    surfaceVariant = Color(0xFFF2F6F4), onSurfaceVariant = Color(0xFF546964),
    outline = Color(0xFF768C85), outlineVariant = Color(0xFFDFE7E3),
    inverseSurface = Color(0xFF1A302E), inverseOnSurface = Color(0xFFF2F6F4),
    inversePrimary = Color(0xFF97DDCE), surfaceTint = Color(0xFF096B59),
    surfaceDim = Color(0xFFE0EAE6), surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7FAF8),
    surfaceContainer = Color(0xFFF2F6F4), surfaceContainerHigh = Color(0xFFE9F1EE),
    surfaceContainerHighest = Color(0xFFDCEBE2)
)

internal val nightColors = darkColorScheme(
    primary = Color(0xFF97DDCE), onPrimary = Color(0xFF102F2E),
    primaryContainer = Color(0xFF1E3047), onPrimaryContainer = Color(0xFFE0E9EE),
    secondary = Color(0xFFABC7C5), onSecondary = Color(0xFF102F2E),
    secondaryContainer = Color(0xFF253E43), onSecondaryContainer = Color(0xFFB9E8DA),
    tertiary = Color(0xFFF4C790), onTertiary = Color(0xFF38281C),
    tertiaryContainer = Color(0xFF2D2C30), onTertiaryContainer = Color(0xFFF4C790),
    error = Color(0xFFFFAC83), errorContainer = Color(0xFF402E2B), onErrorContainer = Color(0xFFFFBC9C),
    background = Color(0xFF111B28), onBackground = Color(0xFFE0E9EE),
    surface = Color(0xFF1C2838), onSurface = Color(0xFFE0E9EE),
    surfaceVariant = Color(0xFF151F2E), onSurfaceVariant = Color(0xFFB3C0CB),
    outline = Color(0xFF8899AB), outlineVariant = Color(0xFF313E4F),
    inverseSurface = Color(0xFFE0E9EE), inverseOnSurface = Color(0xFF141E2B),
    inversePrimary = Color(0xFF096B59), surfaceTint = Color(0xFF97DDCE),
    surfaceDim = Color(0xFF111B28), surfaceBright = Color(0xFF303D4F),
    surfaceContainerLowest = Color(0xFF111B28), surfaceContainerLow = Color(0xFF192331),
    surfaceContainer = Color(0xFF202D3D), surfaceContainerHigh = Color(0xFF243244),
    surfaceContainerHighest = Color(0xFF313E4F)
)
