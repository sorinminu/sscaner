package ro.sorin.sscaner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** Cele cinci nuanțe de accent: aplicația și iconițele se colorează cu cea aleasă din setări. */
val FolderAccents: List<Color> = listOf(
    Color(0xFFB85A3F),
    Color(0xFF6E7F68),
    Color(0xFF3D4E5C),
    Color(0xFF9C805E),
    Color(0xFF2B2622),
)

/** Indexul nuanței implicite: Albastru Ardezie Stins. */
const val DEFAULT_ACCENT = 2

val LocalFolderAccent = compositionLocalOf { FolderAccents[DEFAULT_ACCENT] }

/** Cât de mult se întunecă iconițele față de accent (0 = aceeași nuanță). */
private const val ICON_DARKEN = 0.25f

/**
 * Iconițe de folder: 0 = folder simplu desenat; 1–5 = iconițele exacte din set, fiecare cu culoarea ei.
 */
val FolderIconNames: List<String> = listOf(
    "Simplu", "Creion", "Marcaj căutare", "Etichetă colorată", "Închidere prin capsă", "Clip birou",
)

private val FolderIconRes: Map<Int, Int> = mapOf(
    1 to R.drawable.ic_folder_acte,
    2 to R.drawable.ic_folder_facturi,
    3 to R.drawable.ic_folder_personal,
    4 to R.drawable.ic_folder_serviciu,
    5 to R.drawable.ic_folder_intretinere,
)

@Composable
fun FolderGlyph(modifier: Modifier, variant: Int = 0) {
    val res = FolderIconRes[variant]
    // Iconițele sunt o nuanță mai închise decât accentul, pentru contrast mai bun.
    val tint = lerp(LocalFolderAccent.current, Color.Black, ICON_DARKEN)
    if (res != null) {
        // Fiecare iconiță e desenată într-o singură culoare, deci o colorăm cu nuanța închisă.
        Image(
            painter = painterResource(res),
            contentDescription = null,
            modifier = modifier,
            colorFilter = ColorFilter.tint(tint),
        )
    } else {
        Canvas(modifier = modifier) { drawPlainFolder(tint) }
    }
}

/** Folderul simplu: tab, corp umplut discret și contur fin, în stilul paginii tipărite. */
private fun DrawScope.drawPlainFolder(line: Color) {
    val w = size.width
    val h = size.height
    val stroke = 1.6.dp.toPx()
    val radius = CornerRadius(minOf(w, h) * 0.16f)
    val tabWidth = w * 0.36f
    val tabTop = h * 0.10f
    val bodyTop = h * 0.26f
    val bodyHeight = h * 0.66f
    val fill = line.copy(alpha = 0.08f)

    drawRoundRect(fill, Offset(0f, tabTop), Size(tabWidth, bodyTop - tabTop + radius.x), radius)
    drawRoundRect(line, Offset(0f, tabTop), Size(tabWidth, bodyTop - tabTop + radius.x), radius, style = Stroke(stroke))
    drawRoundRect(fill, Offset(0f, bodyTop), Size(w, bodyHeight), radius)
    drawRoundRect(line, Offset(0f, bodyTop), Size(w, bodyHeight), radius, style = Stroke(stroke))
}
