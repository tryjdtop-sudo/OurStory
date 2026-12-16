package app.ourstory.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.ourstory.model.StoryThemeId

internal data class StoryPalette(
    val background: Color, val surface: Color, val elevated: Color, val border: Color,
    val petal: Color, val muted: Color, val glow: Color,
)

internal fun StoryThemeId.palette() = when (this) {
    StoryThemeId.MERLOT -> StoryPalette(Color(0xFF17111A), Color(0xFF261C29), Color(0xFF48293C),
        Color(0xFF745365), Color(0xFFF9B5CA), Color(0xFFE0BCCB), Color(0xFF3F263B))
    StoryThemeId.PLUM -> StoryPalette(Color(0xFF171222), Color(0xFF251E33), Color(0xFF423351),
        Color(0xFF726186), Color(0xFFDEC4FB), Color(0xFFD4C1E8), Color(0xFF382951))
    StoryThemeId.MIDNIGHT -> StoryPalette(Color(0xFF111824), Color(0xFF1F2A38), Color(0xFF2C4155),
        Color(0xFF526D85), Color(0xFFBFD9F5), Color(0xFFBACBE2), Color(0xFF263B51))
}

private val LocalPalette = staticCompositionLocalOf { StoryThemeId.MERLOT.palette() }
internal val Cream = Color(0xFFFFEDF3)
internal val TextOnPetal = Color(0xFF241820)
internal val Background @Composable get() = LocalPalette.current.background
internal val Muted @Composable get() = LocalPalette.current.muted
internal val Petal @Composable get() = LocalPalette.current.petal
internal val Surface @Composable get() = LocalPalette.current.surface
internal val Border @Composable get() = LocalPalette.current.border
internal val Glow @Composable get() = LocalPalette.current.glow
internal val Elevated @Composable get() = LocalPalette.current.elevated

@Composable
internal fun StoryTheme(theme: StoryThemeId, content: @Composable () -> Unit) {
    val p = theme.palette()
    val colors = darkColorScheme(
        primary = p.petal, onPrimary = TextOnPetal, primaryContainer = p.elevated, onPrimaryContainer = Cream,
        secondary = p.petal, onSecondary = TextOnPetal,
        background = p.background, onBackground = Cream, surface = p.surface, onSurface = Cream,
        surfaceVariant = p.elevated, onSurfaceVariant = p.muted, outline = p.border,
        error = Color(0xFFFFB4AE), onError = Color(0xFF521C20),
    )
    CompositionLocalProvider(LocalPalette provides p) { MaterialTheme(colorScheme = colors, content = content) }
}
