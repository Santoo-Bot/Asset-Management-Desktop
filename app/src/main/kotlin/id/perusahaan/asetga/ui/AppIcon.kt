package id.perusahaan.asetga.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser

/** Ikon aplikasi (sama dengan ikon Android): kotak aset putih dengan centang di atas biru BCA. */
object AppIcon {
    private const val BOX =
        "M54,30L76,41L76,67L54,78L32,67L32,41Z M54,35.5L37.5,43.7L54,52L70.5,43.7Z M36,47L36,64.5L52,72.5L52,55Z M72,47L56,55L56,72.5L72,64.5Z"
    private const val CHECK = "M58.5,62.5l3,3l6.5,-6.5l-1.8,-1.8l-4.7,4.7l-1.2,-1.2z"
    val Blue = Color(0xFF0060AF)

    fun painter(): Painter = object : Painter() {
        override val intrinsicSize: Size = Size(108f, 108f)
        override fun DrawScope.onDraw() = drawIcon(this)
    }

    fun drawIcon(scope: DrawScope) = with(scope) {
        val s = size.minDimension / 108f
        drawRoundRect(Blue, cornerRadius = CornerRadius(22f * s, 22f * s), size = Size(108f * s, 108f * s))
        scale(s * 1.25f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            translate(-10.8f, -10.8f) {
                val box = PathParser().parsePathString(BOX).toPath().apply { fillType = PathFillType.EvenOdd }
                drawPath(box, Color.White)
                drawPath(PathParser().parsePathString(CHECK).toPath(), Blue)
            }
        }
    }

    private inline fun DrawScope.translate(x: Float, y: Float, block: DrawScope.() -> Unit) =
        drawContext.transform.let { t ->
            t.translate(x, y)
            block()
            t.translate(-x, -y)
        }
}
