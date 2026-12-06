package ro.sorin.sscaner

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

// Paleta de e-paper: hârtie caldă, cerneală aproape neagră, gri pentru detalii.
private val Paper = Color(0xFFF4F1EA)
private val PaperDeep = Color(0xFFEAE6DC)
private val PaperSelected = Color(0xFFDCD6C7)
private val InkSoft = Color(0xFF5B5850)
private val Rule = Color(0xFFBDB8AB)

private val InkDark = Color(0xFFEDEAE2)
private val InkDarkSoft = Color(0xFFA7A296)
private val PaperDark = Color(0xFF151513)
private val PaperDarkDeep = Color(0xFF1F1E1B)
private val PaperDarkSelected = Color(0xFF3A3833)
private val RuleDark = Color(0xFF4A4840)

private fun lightScheme(ink: Color) = lightColorScheme(
    primary = ink,
    onPrimary = Paper,
    primaryContainer = ink,
    onPrimaryContainer = Paper,
    secondary = InkSoft,
    onSecondary = Paper,
    secondaryContainer = PaperSelected,
    onSecondaryContainer = ink,
    background = Paper,
    onBackground = ink,
    surface = Paper,
    onSurface = ink,
    surfaceVariant = PaperDeep,
    onSurfaceVariant = InkSoft,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Paper,
    surfaceContainer = Paper,
    surfaceContainerHigh = Paper,
    surfaceContainerHighest = PaperDeep,
    outline = InkSoft,
    outlineVariant = Rule,
)


private fun darkScheme(ink: Color) = darkColorScheme(
    primary = ink,
    onPrimary = PaperDark,
    primaryContainer = ink,
    onPrimaryContainer = PaperDark,
    secondary = InkDarkSoft,
    onSecondary = PaperDark,
    secondaryContainer = PaperDarkSelected,
    onSecondaryContainer = ink,
    background = PaperDark,
    onBackground = ink,
    surface = PaperDark,
    onSurface = ink,
    surfaceVariant = PaperDarkDeep,
    onSurfaceVariant = InkDarkSoft,
    surfaceContainerLowest = PaperDark,
    surfaceContainerLow = PaperDark,
    surfaceContainer = PaperDark,
    surfaceContainerHigh = PaperDark,
    surfaceContainerHighest = PaperDarkDeep,
    outline = InkDarkSoft,
    outlineVariant = RuleDark,
)

private val Serif = FontFamily(
    Font(R.font.newsreader_regular, FontWeight.Normal),
    Font(R.font.newsreader_medium, FontWeight.Medium),
    Font(R.font.newsreader_semibold, FontWeight.SemiBold),
    Font(R.font.newsreader_bold, FontWeight.Bold),
)

private val Sans = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

private val EpaperTypography = Typography(
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp),
    bodyLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.3.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

// Colțuri aproape drepte, ca o pagină tipărită.
private val EpaperShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

@Composable
fun SscanerTheme(dark: Boolean, accent: Color = FolderAccents[DEFAULT_ACCENT], content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) darkScheme(lerp(accent, Color.White, 0.35f)) else lightScheme(accent),
        typography = EpaperTypography,
        shapes = EpaperShapes,
    ) {
        CompositionLocalProvider(LocalFolderAccent provides accent, content = content)
    }
}
