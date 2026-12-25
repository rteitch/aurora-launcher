package app.aurora.launcher.core.designsystem

import android.provider.Settings
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.launcher.core.model.ThemeMode
import app.aurora.launcher.core.model.WallpaperStyle

@Immutable
data class AuroraPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val outline: Color,
    val error: Color,
    val glassFill: Color,
    val glassSolidFallback: Color,
    val glassHairline: Color,
    val iconLabelText: Color,
    val iconLabelScrim: Color,
    val badgeRed: Color = Color(0xFFC62828),
)

val AuroraLightPalette = AuroraPalette(
    isDark = false,
    background = Color(0xFFF6F5F0),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEAE8E0),
    onBackground = Color(0xFF11161F),
    onSurface = Color(0xFF11161F),
    onSurfaceSecondary = Color(0xFF434E5E),
    accent = Color(0xFF0B5C8A),
    onAccent = Color(0xFFFFFFFF),
    outline = Color(0xFF6E7B8B),
    error = Color(0xFFB42318),
    glassFill = Color(0x38FFFFFF),
    glassSolidFallback = Color(0xE8F6F5F0),
    glassHairline = Color(0x8CFFFFFF),
    iconLabelText = Color(0xFFF8FAFC),
    iconLabelScrim = Color(0xB8141A24),
)

val AuroraDarkPalette = AuroraPalette(
    isDark = true,
    background = Color(0xFF0C1017),
    surface = Color(0xFF161D29),
    surfaceVariant = Color(0xFF202938),
    onBackground = Color(0xFFF2F4F8),
    onSurface = Color(0xFFF2F4F8),
    onSurfaceSecondary = Color(0xFFA8B3C4),
    accent = Color(0xFF5CC8FF),
    onAccent = Color(0xFF08131E),
    outline = Color(0xFF6E7D94),
    error = Color(0xFFFF8A80),
    glassFill = Color(0x47080B10),
    glassSolidFallback = Color(0xEB141B26),
    glassHairline = Color(0x59FFFFFF),
    iconLabelText = Color(0xFFF8FAFC),
    iconLabelScrim = Color(0xB8141A24),
)

private data class AdaptiveAccentSpec(
    val accent: Color,
    val onAccent: Color,
    val glassFill: Color,
)

private fun adaptiveAccentSpecFor(
    style: WallpaperStyle,
    isDark: Boolean,
): AdaptiveAccentSpec? = when (style) {
    WallpaperStyle.BOREALIS_TWILIGHT -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFF5CC8FF),
            onAccent = Color(0xFF06131F),
            glassFill = Color(0x4708121C),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFF0B5C8A),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CF0F8FF),
        )
    }
    WallpaperStyle.SOLAR_FLARE -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFFFFB35C),
            onAccent = Color(0xFF1E0B04),
            glassFill = Color(0x4A18091E),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFFB53054),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CFFF5F2),
        )
    }
    WallpaperStyle.MIDNIGHT_AURORA -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFF4CE8D4),
            onAccent = Color(0xFF041A18),
            glassFill = Color(0x4A081020),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFF0C6661),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CF0FBF9),
        )
    }
    WallpaperStyle.AURA_FLOW -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFFD09BFF),
            onAccent = Color(0xFF180828),
            glassFill = Color(0x4A120A24),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFF7432B8),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CF8F2FF),
        )
    }
    WallpaperStyle.IRIDESCENT_STRATA -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFF6EE4F5),
            onAccent = Color(0xFF06171E),
            glassFill = Color(0x4A0C1226),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFF165E8A),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CF2F7FF),
        )
    }
    WallpaperStyle.OBSIDIAN_EMBER -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFFFFA857),
            onAccent = Color(0xFF210C04),
            glassFill = Color(0x4A1A0C10),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFFA83B18),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CFFF6F0),
        )
    }
    WallpaperStyle.NORDIC_PINE -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFF5CE5B2),
            onAccent = Color(0xFF041B13),
            glassFill = Color(0x4A071613),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFF0F6A4F),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CF0FAF6),
        )
    }
    WallpaperStyle.SLATE_HORIZON -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFF7BB4FF),
            onAccent = Color(0xFF061329),
            glassFill = Color(0x4A0A1326),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFF1E4FA8),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CF2F6FF),
        )
    }
    WallpaperStyle.IVORY_MIST -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFFF5C66B),
            onAccent = Color(0xFF1D1304),
            glassFill = Color(0x4A16130E),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFF8C5314),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CFFFDF7),
        )
    }
    WallpaperStyle.GLACIER_MORNING -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFF6BD5FF),
            onAccent = Color(0xFF051624),
            glassFill = Color(0x4A081420),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFF0A5F8F),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CF2FAFF),
        )
    }
    WallpaperStyle.NORDIC_DUNE -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFFFFAE73),
            onAccent = Color(0xFF210E04),
            glassFill = Color(0x4A1A120C),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFFA64617),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CFFF8F2),
        )
    }
    WallpaperStyle.PASTEL_SILK -> if (isDark) {
        AdaptiveAccentSpec(
            accent = Color(0xFFF79AC8),
            onAccent = Color(0xFF240615),
            glassFill = Color(0x4A160E1C),
        )
    } else {
        AdaptiveAccentSpec(
            accent = Color(0xFFA62C6B),
            onAccent = Color(0xFFFFFFFF),
            glassFill = Color(0x3CFFF5FA),
        )
    }
    WallpaperStyle.SYSTEM_WALLPAPER,
    WallpaperStyle.CUSTOM_IMAGE,
    -> null
}

/** Returns [base] unchanged when [enabled] is false or [style] is user/system supplied. */
fun resolveWallpaperAdaptivePalette(
    base: AuroraPalette,
    style: WallpaperStyle,
    enabled: Boolean,
): AuroraPalette {
    if (!enabled) return base
    val spec = adaptiveAccentSpecFor(style = style, isDark = base.isDark) ?: return base
    return base.copy(
        accent = spec.accent,
        onAccent = spec.onAccent,
        glassFill = spec.glassFill,
    )
}

object AuroraSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 16.dp
    val lg: Dp = 24.dp
    val xl: Dp = 32.dp
    val workspaceHorizontalMargin: Dp = 20.dp
    val minTouchTarget: Dp = 48.dp
}

object AuroraRadii {
    const val SquircleRatio: Float = 0.224f
    val dock: Dp = 28.dp
    val folder: Dp = 24.dp
    val card: Dp = 18.dp
    val input: Dp = 14.dp
}

object AuroraMotion {
    fun <T> defaultSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.8f,
        stiffness = 320f,
    )

    fun <T> folderSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 340f,
    )

    fun <T> sheetSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = 420f,
    )

    fun recessSpring(): SpringSpec<Float> = spring(
        dampingRatio = 0.92f,
        stiffness = 380f,
    )

    fun <T> snappySpring(): SpringSpec<T> = spring(
        dampingRatio = 0.85f,
        stiffness = 520f,
    )

    fun pagerFlingSnapSpec(): SpringSpec<Float> = spring(
        dampingRatio = 0.90f,
        stiffness = 340f,
    )

    fun <T> exitTween(durationMillis: Int = 140): TweenSpec<T> = tween(
        durationMillis = durationMillis,
        easing = FastOutLinearInEasing,
    )

    fun recessExitTween(): TweenSpec<Float> = tween(
        durationMillis = 150,
        easing = FastOutSlowInEasing,
    )
}

val AuroraTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
    ),
)

val LocalAuroraPalette = staticCompositionLocalOf { AuroraDarkPalette }
val LocalReduceMotion = staticCompositionLocalOf { false }

object AuroraTheme {
    val palette: AuroraPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalAuroraPalette.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current
}

@Composable
fun auroraSliderColors(
    palette: AuroraPalette = AuroraTheme.palette,
): SliderColors = SliderDefaults.colors(
    thumbColor = palette.accent,
    activeTrackColor = palette.accent,
    inactiveTrackColor = palette.outline.copy(alpha = 0.92f),
    activeTickColor = palette.onAccent,
    inactiveTickColor = palette.onSurfaceSecondary,
)

@Composable
fun AuroraLauncherTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    reduceMotionOverride: Boolean? = null,
    wallpaperStyle: WallpaperStyle = WallpaperStyle.BOREALIS_TWILIGHT,
    wallpaperAdaptiveAccent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val basePalette = if (useDark) AuroraDarkPalette else AuroraLightPalette
    val palette = remember(useDark, wallpaperStyle, wallpaperAdaptiveAccent) {
        resolveWallpaperAdaptivePalette(
            base = basePalette,
            style = wallpaperStyle,
            enabled = wallpaperAdaptiveAccent,
        )
    }
    val inverseAccent = remember(useDark, wallpaperStyle, wallpaperAdaptiveAccent) {
        resolveWallpaperAdaptivePalette(
            base = if (useDark) AuroraLightPalette else AuroraDarkPalette,
            style = wallpaperStyle,
            enabled = wallpaperAdaptiveAccent,
        ).accent
    }
    val context = LocalContext.current
    val systemReduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
    val effectiveReduceMotion = reduceMotionOverride ?: systemReduceMotion

    val materialScheme: ColorScheme = remember(useDark, palette, inverseAccent, wallpaperAdaptiveAccent) {
        if (useDark) {
            val primaryContainerColor = if (wallpaperAdaptiveAccent) {
                lerp(palette.surface, palette.accent, 0.22f)
            } else {
                Color(0xFF133A52)
            }
            val onPrimaryContainerColor = if (wallpaperAdaptiveAccent) {
                palette.onSurface
            } else {
                Color(0xFFD4F0FF)
            }
            darkColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                primaryContainer = primaryContainerColor,
                onPrimaryContainer = onPrimaryContainerColor,
                inversePrimary = inverseAccent,
                secondary = palette.onSurfaceSecondary,
                onSecondary = palette.background,
                secondaryContainer = Color(0xFF263244),
                onSecondaryContainer = palette.onSurface,
                tertiary = palette.accent,
                onTertiary = palette.onAccent,
                tertiaryContainer = primaryContainerColor,
                onTertiaryContainer = onPrimaryContainerColor,
                background = palette.background,
                onBackground = palette.onBackground,
                surface = palette.surface,
                onSurface = palette.onSurface,
                surfaceVariant = palette.surfaceVariant,
                onSurfaceVariant = palette.onSurfaceSecondary,
                surfaceTint = palette.accent,
                inverseSurface = Color(0xFFF6F5F0),
                inverseOnSurface = Color(0xFF11161F),
                surfaceContainerLowest = Color(0xFF080B10),
                surfaceContainerLow = Color(0xFF101620),
                surfaceContainer = palette.surface,
                surfaceContainerHigh = Color(0xFF1A2230),
                surfaceContainerHighest = palette.surfaceVariant,
                outline = palette.outline,
                outlineVariant = Color(0xFF2E3A4D),
                error = palette.error,
                onError = Color(0xFF4A0904),
                errorContainer = Color(0xFF5C1410),
                onErrorContainer = Color(0xFFFFDAD6),
            )
        } else {
            val primaryContainerColor = if (wallpaperAdaptiveAccent) {
                lerp(palette.surface, palette.accent, 0.14f)
            } else {
                Color(0xFFD4EAF7)
            }
            val onPrimaryContainerColor = if (wallpaperAdaptiveAccent) {
                palette.onSurface
            } else {
                Color(0xFF073A57)
            }
            lightColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                primaryContainer = primaryContainerColor,
                onPrimaryContainer = onPrimaryContainerColor,
                inversePrimary = inverseAccent,
                secondary = palette.onSurfaceSecondary,
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFE2E0D6),
                onSecondaryContainer = palette.onSurface,
                tertiary = palette.accent,
                onTertiary = palette.onAccent,
                tertiaryContainer = primaryContainerColor,
                onTertiaryContainer = onPrimaryContainerColor,
                background = palette.background,
                onBackground = palette.onBackground,
                surface = palette.surface,
                onSurface = palette.onSurface,
                surfaceVariant = palette.surfaceVariant,
                onSurfaceVariant = palette.onSurfaceSecondary,
                surfaceTint = palette.accent,
                inverseSurface = Color(0xFF161D29),
                inverseOnSurface = Color(0xFFF2F4F8),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFFAF9F5),
                surfaceContainer = palette.background,
                surfaceContainerHigh = palette.surface,
                surfaceContainerHighest = palette.surfaceVariant,
                outline = palette.outline,
                outlineVariant = Color(0xFFC7C5BC),
                error = palette.error,
                onError = Color(0xFFFFFFFF),
                errorContainer = Color(0xFFFADBD8),
                onErrorContainer = Color(0xFF7A1710),
            )
        }
    }

    CompositionLocalProvider(
        LocalAuroraPalette provides palette,
        LocalReduceMotion provides effectiveReduceMotion,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = AuroraTypography,
            content = content,
        )
    }
}
