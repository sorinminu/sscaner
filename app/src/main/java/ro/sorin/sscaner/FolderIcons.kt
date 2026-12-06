package ro.sorin.sscaner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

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
    if (res != null) {
        Image(painter = painterResource(res), contentDescription = null, modifier = modifier)
    } else {
        val line = MaterialTheme.colorScheme.onSurfaceVariant
        Canvas(modifier = modifier) { drawPlainFolder(line) }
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
