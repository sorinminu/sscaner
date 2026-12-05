package ro.sorin.sscaner

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Pictograme desenate în aplicație, ca să nu adăugăm tot pachetul de iconițe. Se colorează prin tint. */
internal val CameraIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SscanerCamera",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M9,3 L7.2,5 L4,5 C2.9,5 2,5.9 2,7 L2,18 C2,19.1 2.9,20 4,20 " +
                "L20,20 C21.1,20 22,19.1 22,18 L22,7 C22,5.9 21.1,5 20,5 L16.8,5 L15,3 Z " +
                "M12,9 A4,4 0 1,0 12,17 A4,4 0 1,0 12,9 Z",
        ),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    ).build()
}

internal val EyeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SscanerEye",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M12,5 C7,5 2.7,8.1 1,12 C2.7,15.9 7,19 12,19 C17,19 21.3,15.9 23,12 " +
                "C21.3,8.1 17,5 12,5 Z M12,9 A3,3 0 1,0 12,15 A3,3 0 1,0 12,9 Z",
        ),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    ).build()
}

/** Pagină cu contur, pentru extragerea unei singure pagini. */
internal val ExtractIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SscanerExtract",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M5,2 L14,2 L19,7 L19,22 L5,22 Z M7,4.5 L7,19.5 L17,19.5 L17,8.5 L12.5,4.5 Z",
        ),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    ).build()
}

/** Stea contur, pentru „salvează ca folder inteligent”. Fill cu EvenOdd: stea plină cu interiorul decupat. */
internal val StarOutlineIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SscanerStarOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M12,2 L15.09,8.26 L22,9.27 L17,14.14 L18.18,21.02 L12,17.77 L5.82,21.02 L7,14.14 L2,9.27 L8.91,8.26 Z " +
                "M12.0,5.4 L14.04,9.53 L18.6,10.2 L15.3,13.41 L16.08,17.95 L12.0,15.81 L7.92,17.95 L8.7,13.41 L5.4,10.2 L9.96,9.53 Z",
        ),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    ).build()
}
