package com.serotonin.imageslider.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp

private val Colors = lightColorScheme(
    primary = Color(0xFF716AA6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E0F7),
    onPrimaryContainer = Color(0xFF3E385F),
    secondary = Color(0xFF687F9F),
    secondaryContainer = Color(0xFFDDEAF5),
    tertiary = Color(0xFFA16F91),
    tertiaryContainer = Color(0xFFF5DEE9),
    background = Color(0xFFF9F8FC),
    surface = Color(0xFFFFFCFF),
    surfaceVariant = Color(0xFFECEAF3),
    outline = Color(0xFF817C91),
    error = Color(0xFFBA1A1A),
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(38.dp),
)

@Composable
fun SerotoninTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, shapes = AppShapes, content = content)
}
