package es.anntoo.launcher

import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.absoluteValue

val TRANSITIONS = listOf("Fluido", "Cubo", "Profundidad", "Simple")

/** Efecto segun la distancia (en paginas) entre esta pagina y la posicion actual. */
fun Modifier.pageEffect(pager: PagerState, page: Int, type: Int): Modifier = graphicsLayer {
    val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
    val distance = offset.absoluteValue
    when (type) {
        0 -> {
            val scale = 1f - 0.08f * distance
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.35f * distance
        }
        1 -> {
            transformOrigin = TransformOrigin(if (offset > 0f) 1f else 0f, 0.5f)
            rotationY = -75f * offset
            cameraDistance = 14f * density
        }
        2 -> if (offset < 0f) {
            // La pagina entrante emerge desde el fondo.
            translationX = offset * size.width
            val scale = 1f - 0.25f * distance
            scaleX = scale
            scaleY = scale
            alpha = 1f - distance
        }
    }
}
