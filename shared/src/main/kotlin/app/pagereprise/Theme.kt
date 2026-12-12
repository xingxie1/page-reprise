package app.pagereprise

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

internal val ColorScheme.night get() = background.luminance() < .5f
internal val folioPaper: Color
    @Composable get() = if (MaterialTheme.colorScheme.night) Color(0xFF191F2E) else Color(0xFFFFFDF7)

internal val mintColors = lightColorScheme(
    primary = Color(0xFF116854), onPrimary = Color.White,
    primaryContainer = Color(0xFFE6F1EB), onPrimaryContainer = Color(0xFF1C302D),
    secondary = Color(0xFF47665F), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF0E9), onSecondaryContainer = Color(0xFF116854),
    tertiary = Color(0xFF784E32), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF8F2E8), onTertiaryContainer = Color(0xFF332D24),
    background = Color.White, onBackground = Color(0xFF1C302D),
    surface = Color.White, onSurface = Color(0xFF1C302D),
    surfaceVariant = Color(0xFFF1F6F4), onSurfaceVariant = Color(0xFF586C68),
    outline = Color(0xFF788F88), outlineVariant = Color(0xFFDFE7E4),
    inverseSurface = Color(0xFF20453E), inverseOnSurface = Color(0xFFF0F7F3),
    inversePrimary = Color(0xFF9DD9C4), surfaceTint = Color(0xFF116854),
    surfaceDim = Color(0xFFE0EAE6), surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F9F8),
    surfaceContainer = Color(0xFFEFF4F2), surfaceContainerHigh = Color(0xFFE9F1EE),
    surfaceContainerHighest = Color(0xFFDCEBE2)
)

internal val nightColors = darkColorScheme(
    primary = Color(0xFFBDC5FF), onPrimary = Color(0xFF171A33),
    primaryContainer = Color(0xFF222942), onPrimaryContainer = Color(0xFFE4E8F6),
    secondary = Color(0xFFB0BBD4), onSecondary = Color(0xFF171A33),
    secondaryContainer = Color(0xFF333955), onSecondaryContainer = Color(0xFFD1D8FF),
    tertiary = Color(0xFFF2B58A), onTertiary = Color(0xFF362620),
    tertiaryContainer = Color(0xFF252B44), onTertiaryContainer = Color(0xFFE4E8F6),
    background = Color(0xFF101420), onBackground = Color(0xFFE4E8F6),
    surface = Color(0xFF1C2130), onSurface = Color(0xFFE4E8F6),
    surfaceVariant = Color(0xFF141824), onSurfaceVariant = Color(0xFFB0BBD4),
    outline = Color(0xFF8693AB), outlineVariant = Color(0xFF343C50),
    inverseSurface = Color(0xFFE4E8F6), inverseOnSurface = Color(0xFF141824),
    inversePrimary = Color(0xFF3E4978), surfaceTint = Color(0xFFBDC5FF),
    surfaceDim = Color(0xFF101420), surfaceBright = Color(0xFF30374A),
    surfaceContainerLowest = Color(0xFF101420), surfaceContainerLow = Color(0xFF151A28),
    surfaceContainer = Color(0xFF212739), surfaceContainerHigh = Color(0xFF272D3F),
    surfaceContainerHighest = Color(0xFF343B52)
)
