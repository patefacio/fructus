package fructus.explorer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A trash can, drawn: the web page's font has no symbol characters such as "✕", which show as an
 * empty box. The path is Material Icons' outlined "delete" (Apache 2.0).
 */
private val Trash: ImageVector by lazy {
    ImageVector.Builder("Trash", 24.dp, 24.dp, 24f, 24f).addPath(
        PathParser().parsePathString("M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM8 9h8v10H8V9zm7.5-5l-1-1h-5l-1 1H5v2h14V4z").toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}

@Composable
fun TrashIcon(tint: Color, size: Dp = 18.dp) {
    Image(rememberVectorPainter(Trash), contentDescription = null, modifier = Modifier.size(size), colorFilter = ColorFilter.tint(tint))
}
