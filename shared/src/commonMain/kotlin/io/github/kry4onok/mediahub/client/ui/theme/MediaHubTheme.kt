package io.github.kry4onok.mediahub.client.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kry4onok.mediahub.client.resources.Res
import io.github.kry4onok.mediahub.client.resources.roboto_condensed
import org.jetbrains.compose.resources.Font

private val colors =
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

@Composable
fun MediaHubTheme(content: @Composable () -> Unit) {
    val headings = FontFamily(Font(Res.font.roboto_condensed, FontWeight.Bold))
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
    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes =
            Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(22.dp),
            ),
        content = content,
    )
}
