package com.eczadolabi.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.eczadolabi.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Maketteki gibi sade yazı tipi (SIL OFL); telefonun yazı tipi ayarından etkilenmez. */
private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val Blue = Color(0xFF1E4E9C)
val OffWhite = Color(0xFFF5F8FD)
val DeepBlue = Color(0xFF123A7A)
val BrightBlue = Color(0xFF2F7BD8)

private val Light = lightColorScheme(
    primary = Blue, onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6F7), onPrimaryContainer = Color(0xFF0C2A5B),
    secondaryContainer = Color(0xFFDCE6F7), onSecondaryContainer = Color(0xFF0C2A5B),
    background = OffWhite, onBackground = Color(0xFF17202E),
    surface = OffWhite, onSurface = Color(0xFF17202E),
    onSurfaceVariant = Color(0xFF5B6576),
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFFB7BFCC), outlineVariant = Color(0xFFE1E8F4),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9C4FF), onPrimary = Color(0xFF062B63),
    primaryContainer = Color(0xFF22437D), onPrimaryContainer = Color(0xFFDCE6F7),
    secondaryContainer = Color(0xFF22437D), onSecondaryContainer = Color(0xFFDCE6F7),
    background = Color(0xFF0E1420), onBackground = Color(0xFFE6E9F0),
    surface = Color(0xFF0E1420), onSurface = Color(0xFFE6E9F0),
    onSurfaceVariant = Color(0xFFA7B1C2),
    surfaceContainer = Color(0xFF192131), surfaceContainerHigh = Color(0xFF192131),
    surfaceContainerHighest = Color(0xFF222C40),
    outline = Color(0xFF4A5468), outlineVariant = Color(0xFF2A3346),
)

@Composable
fun EczaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(24.dp),
        ),
        // Yaşlı gözler için yazılar standarttan bir boy büyük.
        typography = Typography().let {
            it.copy(
                displayLarge = it.displayLarge.copy(fontFamily = Inter),
                displaySmall = it.displaySmall.copy(fontFamily = Inter),
                headlineLarge = it.headlineLarge.copy(fontFamily = Inter),
                displayMedium = it.displayMedium.copy(fontFamily = Inter),
                headlineMedium = it.headlineMedium.copy(fontFamily = Inter),
                headlineSmall = it.headlineSmall.copy(fontFamily = Inter),
                titleLarge = it.titleLarge.copy(fontFamily = Inter),
                titleSmall = it.titleSmall.copy(fontFamily = Inter),
                labelMedium = it.labelMedium.copy(fontFamily = Inter),
                labelSmall = it.labelSmall.copy(fontFamily = Inter),
                bodyLarge = it.bodyLarge.copy(fontFamily = Inter, fontSize = 18.sp, lineHeight = 26.sp),
                bodyMedium = it.bodyMedium.copy(fontFamily = Inter, fontSize = 16.sp, lineHeight = 23.sp),
                bodySmall = it.bodySmall.copy(fontFamily = Inter, fontSize = 15.sp, lineHeight = 21.sp),
                labelLarge = it.labelLarge.copy(fontFamily = Inter, fontSize = 17.sp, lineHeight = 22.sp),
                titleMedium = it.titleMedium.copy(fontFamily = Inter, fontSize = 19.sp, lineHeight = 26.sp),
            )
        },
        content = content,
    )
}
