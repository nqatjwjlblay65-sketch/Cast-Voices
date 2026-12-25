package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val CastVoicesDarkColorScheme = darkColorScheme(
    primary = BrightBlue,
    onPrimary = PureWhite,
    primaryContainer = DeepBlueContainer,
    onPrimaryContainer = OnDeepBlueContainer,
    secondary = AzureGlow,
    onSecondary = ObsidianBlack,
    secondaryContainer = ElevatedSurface,
    onSecondaryContainer = SoftWhite,
    tertiary = SignalLiveBlue,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = PureWhite,
    surface = MidnightSurface,
    onSurface = PureWhite,
    surfaceVariant = SlateSurface,
    onSurfaceVariant = CoolMuted,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = ElevatedSurface,
    surfaceContainerHighest = HighestSurface,
    outline = SubtleOutline,
    outlineVariant = SubtleDivider,
    error = ErrorCrimson,
    onError = PureWhite,
    errorContainer = ErrorCrimsonDark,
    onErrorContainer = ErrorLightBg,
)

private val CastVoicesLightColorScheme = lightColorScheme(
    primary = BlueLightPrimary,
    onPrimary = PureWhite,
    primaryContainer = BlueLightContainer,
    onPrimaryContainer = OnBlueLightContainer,
    secondary = ElectricBlue,
    onSecondary = PureWhite,
    secondaryContainer = SurfaceVariantLight,
    onSecondaryContainer = InkBlack,
    tertiary = BrightBlue,
    onTertiary = PureWhite,
    background = CrispCanvasLight,
    onBackground = InkBlack,
    surface = SurfaceLight,
    onSurface = InkBlack,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = SurfaceLight,
    surfaceContainerLow = CrispCanvasLight,
    surfaceContainer = SurfaceVariantLight,
    surfaceContainerHigh = SurfaceHighLight,
    surfaceContainerHighest = OutlineLight,
    outline = OutlineLight,
    outlineVariant = SurfaceVariantLight,
    error = ErrorCrimson,
    onError = PureWhite,
    errorContainer = ErrorLightBg,
    onErrorContainer = ErrorCrimsonDark,
)

private val CastVoicesShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CastVoicesTheme(
    darkTheme: Boolean = true,
    isArabic: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) CastVoicesDarkColorScheme else CastVoicesLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildCastVoicesTypography(isArabic = isArabic),
        shapes = CastVoicesShapes,
        content = content,
    )
}
