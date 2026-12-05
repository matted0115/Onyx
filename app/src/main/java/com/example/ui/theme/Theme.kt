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
import com.example.data.model.ModelProvider

@Immutable
data class OnyxExtendedColors(
    val hairlineSubtle: Color = HairlineSubtle,
    val hairlineStrong: Color = HairlineStrong,
    val specularRim: Color = SpecularRim,
    val userBubbleTop: Color = UserBubbleTop,
    val userBubbleBottom: Color = UserBubbleBottom,
    val sarvamAccent: Color = SarvamCoral,
    val sarvamContainer: Color = SarvamCoralBg,
    val geminiAccent: Color = GeminiBlue,
    val geminiContainer: Color = GeminiBlueBg,
    val anthropicAccent: Color = AnthropicAmber,
    val anthropicContainer: Color = AnthropicAmberBg,
    val cloudflareAccent: Color = CloudflareOrange,
    val cloudflareContainer: Color = CloudflareOrangeBg,
    val customAccent: Color = CustomTeal,
    val customContainer: Color = CustomTealBg,
    val thinkingAccent: Color = ThinkingAmber,
    val thinkingContainer: Color = ThinkingAmberBg,
    val successAccent: Color = SuccessMint,
    val successContainer: Color = SuccessMintBg,
    val codeBackground: Color = CodeCardBg,
    val codeHeader: Color = CodeHeaderBg,
    val syntaxKeyword: Color = SyntaxKeyword,
    val syntaxString: Color = SyntaxString,
    val syntaxComment: Color = SyntaxComment,
    val syntaxNumber: Color = SyntaxNumber,
    val syntaxType: Color = SyntaxType,
    val syntaxPlain: Color = SyntaxPlain
) {
    fun providerAccent(provider: ModelProvider): Color = when (provider) {
        ModelProvider.SARVAM -> sarvamAccent
        ModelProvider.GEMINI -> geminiAccent
        ModelProvider.ANTHROPIC -> anthropicAccent
        ModelProvider.CLOUDFLARE -> cloudflareAccent
        ModelProvider.CUSTOM -> customAccent
    }

    fun providerContainer(provider: ModelProvider): Color = when (provider) {
        ModelProvider.SARVAM -> sarvamContainer
        ModelProvider.GEMINI -> geminiContainer
        ModelProvider.ANTHROPIC -> anthropicContainer
        ModelProvider.CLOUDFLARE -> cloudflareContainer
        ModelProvider.CUSTOM -> customContainer
    }
}

private val DefaultOnyxExtendedColors = OnyxExtendedColors()
val LocalOnyxColors = staticCompositionLocalOf { DefaultOnyxExtendedColors }

private val OnyxAmoledColorScheme = darkColorScheme(
    primary = GeminiBlue,
    onPrimary = PitchBlack,
    primaryContainer = GeminiBlueBg,
    onPrimaryContainer = GeminiBlueBright,
    secondary = TextSecondary,
    onSecondary = PitchBlack,
    secondaryContainer = SurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = ThinkingAmber,
    onTertiary = PitchBlack,
    tertiaryContainer = ThinkingAmberBg,
    onTertiaryContainer = ThinkingAmber,
    background = PitchBlack,
    onBackground = TextPrimary,
    surface = PitchBlack,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceBase,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = PitchBlack,
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceBase,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHighest,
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
    CompositionLocalProvider(LocalOnyxColors provides DefaultOnyxExtendedColors) {
        MaterialTheme(
            colorScheme = OnyxAmoledColorScheme,
            typography = OnyxTypography,
            shapes = OnyxShapes,
            content = content
        )
    }
}
