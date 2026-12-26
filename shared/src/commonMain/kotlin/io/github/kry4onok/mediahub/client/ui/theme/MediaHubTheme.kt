package io.github.kry4onok.mediahub.client.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kry4onok.mediahub.client.core.settings.AppAppearance
import io.github.kry4onok.mediahub.client.core.settings.ThemeMode
import io.github.kry4onok.mediahub.client.resources.Res
import io.github.kry4onok.mediahub.client.resources.roboto_condensed
import io.github.kry4onok.mediahub.client.ui.isAppleUI
import org.jetbrains.compose.resources.Font

private val darkColors =
    darkColorScheme(
        primary = Color(0xFFC5A3FF),
        onPrimary = Color(0xFF211735),
        primaryContainer = Color(0xFF3B2E55),
        onPrimaryContainer = Color(0xFFF0E4FF),
        secondary = Color(0xFFBDB0D6),
        secondaryContainer = Color(0xFF353047),
        onSecondaryContainer = Color(0xFFF0E8FF),
        background = Color(0xFF171626),
        surface = Color(0xFF171626),
        surfaceContainerLow = Color(0xFF222033),
        surfaceContainer = Color(0xFF26243B),
        surfaceContainerHigh = Color(0xFF302D46),
        surfaceVariant = Color(0xFF26243B),
        onSurface = Color(0xFFFAF5FF),
        onSurfaceVariant = Color(0xFFA7A0C2),
        outline = Color(0xFF79718F),
        outlineVariant = Color(0xFF454055),
        error = Color(0xFFFFB4AB),
        errorContainer = Color(0xFF512C34),
        onErrorContainer = Color(0xFFFFDAD6),
    )

private val lightColors =
    lightColorScheme(
        primary = Color(0xFF7040AD),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFEBDCFF),
        onPrimaryContainer = Color(0xFF2B114B),
        secondary = Color(0xFF655579),
        secondaryContainer = Color(0xFFEADFF4),
        onSecondaryContainer = Color(0xFF251A35),
        background = Color(0xFFFAF8FF),
        surface = Color(0xFFFAF8FF),
        surfaceContainerLow = Color(0xFFF4EFFA),
        surfaceContainer = Color(0xFFEDE7F4),
        surfaceContainerHigh = Color(0xFFE7E0EF),
        onSurface = Color(0xFF201B2D),
        onSurfaceVariant = Color(0xFF655D73),
        outline = Color(0xFF80758E),
        outlineVariant = Color(0xFFCEC3DB),
    )

// iOS semantic roles: grouped backgrounds, neutral surfaces and system blue.
private val appleLightColors =
    lightColorScheme(
        primary = Color(0xFF007AFF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE5F0FF),
        onPrimaryContainer = Color(0xFF004A99),
        secondary = Color(0xFF636366),
        secondaryContainer = Color(0xFFE5E5EA),
        onSecondaryContainer = Color.Black,
        background = Color(0xFFF2F2F7),
        surface = Color(0xFFF2F2F7),
        surfaceContainerLow = Color.White,
        surfaceContainer = Color(0xFFE5E5EA),
        surfaceContainerHigh = Color.White,
        onSurface = Color.Black,
        onSurfaceVariant = Color(0xFF636366),
        outline = Color(0xFF8E8E93),
        outlineVariant = Color(0xFFD1D1D6),
        error = Color(0xFFFF3B30),
        errorContainer = Color(0xFFFFE9E7),
        onErrorContainer = Color(0xFFA01810),
    )
private val appleDarkColors =
    darkColorScheme(
        primary = Color(0xFF0A84FF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF102E4D),
        onPrimaryContainer = Color(0xFF9DCCFF),
        secondary = Color(0xFFAEAEB2),
        secondaryContainer = Color(0xFF2C2C2E),
        onSecondaryContainer = Color.White,
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLow = Color(0xFF1C1C1E),
        surfaceContainer = Color(0xFF2C2C2E),
        surfaceContainerHigh = Color(0xFF3A3A3C),
        onSurface = Color.White,
        onSurfaceVariant = Color(0xFFAEAEB2),
        outline = Color(0xFF8E8E93),
        outlineVariant = Color(0xFF38383A),
        error = Color(0xFFFF453A),
        errorContainer = Color(0xFF3B1715),
        onErrorContainer = Color(0xFFFFB4AB),
    )

@Composable
fun isDarkAppearance(settings: AppAppearance): Boolean =
    when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

@Composable
fun MediaHubTheme(
    settings: AppAppearance = AppAppearance(),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val headings = if (isAppleUI) FontFamily.Default else FontFamily(Font(Res.font.roboto_condensed, FontWeight.Bold))
    val base = Typography()
    val typography =
        base.copy(
            headlineLarge =
                base.headlineLarge.copy(
                    fontFamily = headings,
                    fontWeight = FontWeight.Bold,
                    fontSize = 38.sp,
                    lineHeight = 42.sp,
                ),
            headlineMedium =
                base.headlineMedium.copy(
                    fontFamily = headings,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    lineHeight = 36.sp,
                ),
            titleLarge = base.titleLarge.copy(fontFamily = headings, fontWeight = FontWeight.Bold),
        )
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * if (settings.largeText) 1.15f else 1f)) {
        MaterialTheme(
            colorScheme =
                when {
                    isAppleUI && isDarkAppearance(settings) -> appleDarkColors
                    isAppleUI -> appleLightColors
                    isDarkAppearance(settings) -> darkColors
                    else -> lightColors
                },
            typography =
                if (isAppleUI) {
                    Typography(
                        headlineLarge = base.headlineLarge.copy(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold),
                        headlineMedium = base.headlineMedium.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
                        titleLarge = base.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
                        titleMedium = base.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                        titleSmall = base.titleSmall.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
                        bodyLarge = base.bodyLarge.copy(fontSize = 17.sp, lineHeight = 22.sp),
                        bodyMedium = base.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
                        bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        labelLarge = base.labelLarge.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                    )
                } else {
                    typography
                },
            shapes =
                Shapes(
                    small = RoundedCornerShape(10.dp),
                    medium = RoundedCornerShape(16.dp),
                    large = RoundedCornerShape(22.dp),
                ),
            content = content,
        )
    }
}
