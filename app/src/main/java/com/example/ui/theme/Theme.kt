package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class OnyxExtendedColors(
    val hairlineSubtle: Color = HairlineSubtle,
    val hairlineStrong: Color = HairlineStrong,
    val autoAccent: Color = AutoSilver,
    val autoContainer: Color = AutoSilverBg,
    val thinkingAccent: Color = ThinkingAmber,
    val thinkingContainer: Color = ThinkingAmberBg,
    val readyAccent: Color = EmeraldReady,
    val readyContainer: Color = EmeraldBg,
    val hydrogenAccent: Color = HydrogenElectric,
    val hydrogenContainer: Color = HydrogenBg,
    val neonAccent: Color = NeonViolet,
    val neonContainer: Color = NeonVioletBg,
    val argonAccent: Color = ArgonGold,
    val argonContainer: Color = ArgonGoldBg,
    val codeBackground: Color = CodeCardBg,
    val codeHeader: Color = CodeHeaderBg,
    val syntaxKeyword: Color = SyntaxKeyword,
    val syntaxString: Color = SyntaxString,
    val syntaxComment: Color = SyntaxComment,
    val syntaxNumber: Color = SyntaxNumber,
    val syntaxType: Color = SyntaxType,
    val syntaxFunction: Color = SyntaxFunction,
    val syntaxOperator: Color = SyntaxOperator,
    val syntaxPlain: Color = SyntaxPlain
)

val LocalOnyxColors = staticCompositionLocalOf { OnyxExtendedColors() }

private val OnyxAmoledColorScheme = darkColorScheme(
    primary = GlacialCyan,
    onPrimary = PitchBlack,
    primaryContainer = GlacialCyanContainer,
    onPrimaryContainer = GlacialCyanBright,
    secondary = TextSecondary,
    onSecondary = PitchBlack,
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = ThinkingAmber,
    onTertiary = PitchBlack,
    tertiaryContainer = ThinkingAmberBg,
    onTertiaryContainer = ThinkingAmber,
    background = PitchBlack,
    onBackground = TextPrimary,
    surface = PitchBlack,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = PitchBlack,
    surfaceContainerLow = ObsidianLow,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = ObsidianHighest,
    outline = HairlineStrong,
    outlineVariant = HairlineSubtle,
    error = CrimsonError,
    onError = PitchBlack,
    errorContainer = CrimsonErrorBg,
    onErrorContainer = Color(0xFFFDA4AF)
)

private val OnyxShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun OnyxTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalOnyxColors provides OnyxExtendedColors()) {
        MaterialTheme(
            colorScheme = OnyxAmoledColorScheme,
            typography = OnyxTypography,
            shapes = OnyxShapes,
            content = content
        )
    }
}
