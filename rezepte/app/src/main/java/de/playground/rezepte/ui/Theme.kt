package de.playground.rezepte.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.playground.rezepte.model.Category

// ---------------------------------------------------------------- Pastell-Palette

private val Light = lightColorScheme(
    primary = Color(0xFFC0625A), // Koralle (kräftig genug für Text/Knöpfe)
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDCD5), // Pfirsich
    onPrimaryContainer = Color(0xFF4A1712),
    secondary = Color(0xFF5E8C76), // Salbei
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5EFE2), // Mint
    onSecondaryContainer = Color(0xFF173A2B),
    tertiary = Color(0xFF7A6BA8), // Lavendel
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE7E0F7),
    onTertiaryContainer = Color(0xFF2B2150),
    background = Color(0xFFFFF9F5), // Creme
    onBackground = Color(0xFF2E2522),
    surface = Color(0xFFFFF9F5),
    onSurface = Color(0xFF2E2522),
    surfaceVariant = Color(0xFFF6E8E2),
    onSurfaceVariant = Color(0xFF6F5F59),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF3ED),
    surfaceContainer = Color(0xFFFCEDE6),
    surfaceContainerHigh = Color(0xFFF8E7E0),
    surfaceContainerHighest = Color(0xFFF3E1DA),
    outline = Color(0xFFB7A39C),
    outlineVariant = Color(0xFFEAD9D2),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF4B4A9),
    onPrimary = Color(0xFF5A1D16),
    primaryContainer = Color(0xFF6E3A33),
    onPrimaryContainer = Color(0xFFFFDCD5),
    secondary = Color(0xFFA8D8BF),
    onSecondary = Color(0xFF113526),
    secondaryContainer = Color(0xFF2F4D3F),
    onSecondaryContainer = Color(0xFFD5EFE2),
    tertiary = Color(0xFFCBBEF0),
    onTertiary = Color(0xFF30245A),
    tertiaryContainer = Color(0xFF473D6B),
    onTertiaryContainer = Color(0xFFE7E0F7),
    background = Color(0xFF211C1F),
    onBackground = Color(0xFFF1E4E0),
    surface = Color(0xFF211C1F),
    onSurface = Color(0xFFF1E4E0),
    surfaceVariant = Color(0xFF3D3236),
    onSurfaceVariant = Color(0xFFD5C3BE),
    surfaceContainerLowest = Color(0xFF1B1619),
    surfaceContainerLow = Color(0xFF2A2327),
    surfaceContainer = Color(0xFF2F282C),
    surfaceContainerHigh = Color(0xFF3A3236),
    surfaceContainerHighest = Color(0xFF453C40),
    outline = Color(0xFF9C8B86),
    outlineVariant = Color(0xFF4E4347),
)

/** Zusätzliche Pastelltöne für Karten, Wochentage und Einkaufs-Kategorien. */
@Immutable
data class PastelColors(
    val tints: List<Color>,
    val onTint: Color,
    val produce: Color,
    val meat: Color,
    val dairy: Color,
    val other: Color,
    val butter: Color,
) {
    fun tint(i: Int) = tints[((i % tints.size) + tints.size) % tints.size]
    fun of(c: Category) = when (c) {
        Category.PRODUCE -> produce
        Category.MEAT -> meat
        Category.DAIRY -> dairy
        Category.OTHER -> other
    }
}

private val LightPastels = PastelColors(
    tints = listOf(
        Color(0xFFFFDCD5), // Pfirsich
        Color(0xFFD5EFE2), // Mint
        Color(0xFFE7E0F7), // Lavendel
        Color(0xFFFFF1C9), // Vanille
        Color(0xFFD6E9F8), // Himmelblau
        Color(0xFFF9DDEB), // Rosé
        Color(0xFFE6F2CF), // Pistazie
    ),
    onTint = Color(0xFF2E2522),
    produce = Color(0xFFD5EFE2),
    meat = Color(0xFFFFDCD5),
    dairy = Color(0xFFD6E9F8),
    other = Color(0xFFE7E0F7),
    butter = Color(0xFFFFF1C9),
)

private val DarkPastels = PastelColors(
    tints = listOf(
        Color(0xFF5A3A35), Color(0xFF2F4D3F), Color(0xFF473D6B), Color(0xFF5A4E2A),
        Color(0xFF2E4559), Color(0xFF5A3448), Color(0xFF3F4E2B),
    ),
    onTint = Color(0xFFF7ECE8),
    produce = Color(0xFF2F4D3F),
    meat = Color(0xFF5A3A35),
    dairy = Color(0xFF2E4559),
    other = Color(0xFF473D6B),
    butter = Color(0xFF4F4426),
)

val LocalPastels = staticCompositionLocalOf { LightPastels }

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private fun typography(): Typography {
    val base = Typography()
    val serif = FontFamily.Serif
    return base.copy(
        headlineLarge = base.headlineLarge.copy(fontFamily = serif, fontWeight = FontWeight.Bold),
        headlineMedium = base.headlineMedium.copy(fontFamily = serif, fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.copy(fontFamily = serif, fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontFamily = serif, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun RezepteTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalPastels provides if (dark) DarkPastels else LightPastels) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            shapes = AppShapes,
            typography = typography(),
            content = content,
        )
    }
}
