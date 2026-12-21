package site.atensystems.m700hub.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF090B10)
val SurfaceDark = Color(0xFF11141C)
val SurfaceElevated = Color(0xFF181C26)
val BorderSubtle = Color(0xFF252B3B)

val Emerald = Color(0xFF10B981)
val Sky = Color(0xFF38BDF8)
val Amber = Color(0xFFF59E0B)
val Violet = Color(0xFFA78BFA)
val Rose = Color(0xFFF43F5E)
val Coral = Color(0xFFEF4444)

val TextPrimary = Color(0xFFF4F4F5)
val TextSecondary = Color(0xFF9CA3AF)

enum class AccentPreset(val key: String, val label: String, val color: Color, val onColor: Color) {
    EMERALD("emerald", "Emerald", Emerald, Color(0xFF032217)),
    SKY("sky", "Sky", Sky, Color(0xFF042434)),
    VIOLET("violet", "Violet", Violet, Color(0xFF1E1038)),
    AMBER("amber", "Amber", Amber, Color(0xFF2B1900)),
    ROSE("rose", "Rose", Rose, Color.White);

    companion object {
        fun fromKey(key: String?): AccentPreset =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: EMERALD
    }
}

@Composable
fun NodePulseTheme(
    accent: AccentPreset = AccentPreset.EMERALD,
    content: @Composable () -> Unit,
) {
    val scheme = darkColorScheme(
        primary = accent.color,
        onPrimary = accent.onColor,
        primaryContainer = accent.color.copy(alpha = 0.22f),
        onPrimaryContainer = accent.color,
        secondary = Sky,
        onSecondary = Color(0xFF042434),
        secondaryContainer = Color(0xFF0F293B),
        onSecondaryContainer = Color(0xFF7DD3FC),
        tertiary = Violet,
        onTertiary = Color(0xFF1E1038),
        background = BgDark,
        onBackground = TextPrimary,
        surface = SurfaceDark,
        onSurface = TextPrimary,
        surfaceVariant = SurfaceElevated,
        onSurfaceVariant = TextSecondary,
        surfaceContainerLow = SurfaceDark,
        surfaceContainer = SurfaceElevated,
        surfaceContainerHigh = Color(0xFF1E2330),
        outline = BorderSubtle,
        outlineVariant = Color(0xFF1E2433),
        error = Coral,
        onError = Color.White,
        errorContainer = Color(0xFF3B1219),
        onErrorContainer = Color(0xFFFCA5A5),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
