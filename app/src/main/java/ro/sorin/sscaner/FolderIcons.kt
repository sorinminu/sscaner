package ro.sorin.sscaner

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Cele cinci nuanțe de accent pentru iconițele de folder și interfață. */
val FolderAccents: List<Pair<String, Color>> = listOf(
    "Terracotta Cald" to Color(0xFFB85A3F),
    "Oliv Sage Mat" to Color(0xFF6E7F68),
    "Albastru Ardezie Stins" to Color(0xFF3D4E5C),
    "Taupe Auriu Cald" to Color(0xFF9C805E),
    "Cărbune Espresso" to Color(0xFF2B2622),
)

/** Indexul nuanței implicite: Cărbune Espresso, aproape de butonul Scanează. */
const val DEFAULT_ACCENT = 4

val LocalFolderAccent = compositionLocalOf { FolderAccents[DEFAULT_ACCENT].second }

/** 0 = folder simplu; 1–5 = variantele desenate. */
val FolderIconNames: List<String> = listOf(
    "Simplu", "Creion", "Marcaj căutare", "Etichetă colorată", "Închidere prin capsă", "Clip birou",
)

@Composable
fun FolderGlyph(modifier: Modifier, variant: Int = 0) {
    val accent = LocalFolderAccent.current
    Canvas(modifier = modifier) { drawFolder(variant, accent) }
}

private fun DrawScope.drawFolder(variant: Int, line: Color) {
    val w = size.width
    val h = size.height
    val stroke = 1.6.dp.toPx()
    val radius = CornerRadius(minOf(w, h) * 0.16f)
    val tabWidth = w * 0.36f
    val tabTop = h * 0.10f
    val bodyTop = h * 0.26f
    val bodyHeight = h * 0.66f
    val bodyBottom = bodyTop + bodyHeight
    val fill = line.copy(alpha = 0.08f)

    // Tab-ul și corpul, cu umplere discretă și contur.
    drawRoundRect(fill, Offset(0f, tabTop), Size(tabWidth, bodyTop - tabTop + radius.x), radius)
    drawRoundRect(line, Offset(0f, tabTop), Size(tabWidth, bodyTop - tabTop + radius.x), radius, style = Stroke(stroke))
    drawRoundRect(fill, Offset(0f, bodyTop), Size(w, bodyHeight), radius)
    drawRoundRect(line, Offset(0f, bodyTop), Size(w, bodyHeight), radius, style = Stroke(stroke))

    val thin = Stroke(stroke, cap = StrokeCap.Round)
    when (variant) {
        1 -> {
            // Creion, în colțul din dreapta jos.
            val tip = Offset(w * 0.60f, bodyBottom - h * 0.06f)
            val end = Offset(w * 0.88f, bodyTop + h * 0.22f)
            drawLine(line, tip, end, strokeWidth = w * 0.09f, cap = StrokeCap.Round)
            drawLine(line, tip, Offset(tip.x + w * 0.03f, tip.y - w * 0.02f), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        2 -> {
            // Lupă, ieșind din colțul din dreapta jos.
            val center = Offset(w * 0.66f, bodyTop + bodyHeight * 0.58f)
            val r = w * 0.13f
            drawCircle(line, r, center, style = thin)
            val k = r * 0.707f
            drawLine(line, Offset(center.x + k, center.y + k), Offset(w * 0.93f, bodyBottom + h * 0.02f), strokeWidth = stroke * 1.4f, cap = StrokeCap.Round)
        }
        3 -> {
            // Etichetă colorată pe marginea de sus a corpului.
            drawRoundRect(
                color = line,
                topLeft = Offset(w * 0.40f, bodyTop),
                size = Size(w * 0.60f, bodyHeight * 0.20f),
                cornerRadius = CornerRadius(radius.x * 0.8f),
            )
        }
        4 -> {
            // Închidere prin capsă, la mijlocul marginii de jos.
            val cx = w * 0.5f
            val r = w * 0.10f
            drawArc(
                color = line,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - r, bodyBottom - r),
                size = Size(r * 2, r * 2),
                style = thin,
            )
            drawCircle(line, stroke * 0.9f, Offset(cx, bodyBottom - r * 0.9f))
        }
        5 -> {
            // Clip de birou, peste marginea de sus, în stânga.
            val clipLeft = w * 0.12f
            val clipRight = w * 0.46f
            val clipTop = bodyTop - h * 0.12f
            val clipBottom = bodyTop + h * 0.04f
            drawRoundRect(
                color = line,
                topLeft = Offset(clipLeft, clipTop),
                size = Size(clipRight - clipLeft, clipBottom - clipTop),
                cornerRadius = CornerRadius(w * 0.03f),
                style = thin,
            )
            drawArc(
                color = line,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.18f, clipTop - h * 0.14f),
                size = Size(w * 0.22f, h * 0.20f),
                style = thin,
            )
        }
        else -> Unit
    }
}

