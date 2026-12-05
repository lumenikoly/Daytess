package app.openband.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale

/** A folded band of color in the margin of the daily summary. */
@Composable
internal fun DaylightRibbon(modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val light = if (dark) Color(0xFFAAA0E0) else Color(0xFFFFF1F4)
    val violet = if (dark) Color(0xFF5C4377) else Color(0xFFAC91CC)
    val blue = if (dark) Color(0xFF5B729F) else Color(0xFFACC5F0)
    val peach = if (dark) Color(0xFF855D79) else Color(0xFFF9C6B3)
    val shade = if (dark) Color(0xFF120B23) else Color(0xFF67477E)
    Canvas(modifier) {
        scale(size.width / 160f, size.height / 220f, pivot = Offset.Zero) {
            drawOval(
                Brush.radialGradient(listOf(shade.copy(alpha = .37f), Color.Transparent), Offset(85f, 182f), 68f),
                topLeft = Offset(18f, 133f), size = Size(132f, 90f)
            )

            val rear = Path().apply {
                moveTo(128f, 21f)
                cubicTo(159f, 35f, 161f, 79f, 128f, 103f)
                cubicTo(104f, 121f, 61f, 114f, 51f, 145f)
                cubicTo(45f, 163f, 60f, 180f, 89f, 182f)
                cubicTo(46f, 201f, 13f, 183f, 18f, 148f)
                cubicTo(23f, 114f, 83f, 96f, 108f, 72f)
                cubicTo(132f, 47f, 108f, 33f, 97f, 36f)
                close()
            }
            drawPath(rear, Brush.linearGradient(listOf(light, blue, violet, shade), Offset(125f, 19f), Offset(43f, 193f)))

            val face = Path().apply {
                moveTo(126f, 15f)
                cubicTo(92f, 1f, 59f, 19f, 51f, 48f)
                cubicTo(41f, 80f, 78f, 88f, 105f, 102f)
                cubicTo(131f, 115f, 124f, 138f, 107f, 150f)
                cubicTo(88f, 163f, 55f, 160f, 33f, 178f)
                cubicTo(52f, 208f, 119f, 198f, 142f, 171f)
                cubicTo(167f, 142f, 157f, 107f, 132f, 91f)
                cubicTo(111f, 77f, 80f, 70f, 84f, 50f)
                cubicTo(88f, 33f, 111f, 20f, 141f, 28f)
                close()
            }
            drawPath(face, Brush.linearGradient(
                0f to light, .24f to blue, .46f to violet, .66f to light, .83f to peach, 1f to violet,
                start = Offset(26f, 15f), end = Offset(145f, 199f)
            ))
            clipPath(face) {
                drawCircle(Brush.radialGradient(listOf(light.copy(alpha = .75f), Color.Transparent), Offset(76f, 36f), 54f), 54f, Offset(76f, 36f))
                drawCircle(Brush.radialGradient(listOf(shade.copy(alpha = .52f), Color.Transparent), Offset(115f, 100f), 42f), 42f, Offset(115f, 100f))
            }
        }
    }
}
