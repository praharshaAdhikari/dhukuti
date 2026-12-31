@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import np.dhukuti.DRAWN

private val made = mutableMapOf<Int, ImageVector>()

/** Android's icons, from the same files. */
@Composable fun painterResource(id: Int): Painter = rememberVectorPainter(made.getOrPut(id) {
    val d = DRAWN[id]; val mid = d.size / 2
    ImageVector.Builder("$id", 24.dp, 24.dp, d.size, d.size).apply {
        group(pivotX = mid, pivotY = mid, scaleX = d.scale, scaleY = d.scale) { addPath(addPathNodes(d.path), if (d.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero, fill = SolidColor(Color.White)) }
    }.build()
})
