package com.cuentafacil

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
internal fun AppGlyph(name: String, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Canvas(modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 1.8.dp.toPx()
        fun line(x1: Float,y1: Float,x2: Float,y2: Float) {
            drawLine(tint,Offset(w*x1,h*y1),Offset(w*x2,h*y2),strokeWidth = stroke,cap = StrokeCap.Round)
        }
        fun path(vararg coords: Float) {
            val p = Path().apply {
                moveTo(w*coords[0],h*coords[1])
                for(i in 2 until coords.size step 2) lineTo(w*coords[i],h*coords[i+1])
            }
            drawPath(p,tint,style = Stroke(stroke,cap = StrokeCap.Round,join = StrokeJoin.Round))
        }
        when(name) {
            "calendar" -> {
                drawRoundRect(tint,topLeft = Offset(w*0.13f,h*0.22f),size = Size(w*0.74f,h*0.66f),cornerRadius = androidx.compose.ui.geometry.CornerRadius(w*0.08f),style = Stroke(stroke))
                line(0.13f,0.43f,0.87f,0.43f);line(0.33f,0.11f,0.33f,0.32f);line(0.67f,0.11f,0.67f,0.32f)
            }
            "backup" -> {
                path(0.16f,0.62f,0.16f,0.86f,0.84f,0.86f,0.84f,0.62f)
                line(0.5f,0.12f,0.5f,0.68f);path(0.29f,0.33f,0.5f,0.12f,0.71f,0.33f)
            }
            "right" -> path(0.36f,0.25f,0.64f,0.5f,0.36f,0.75f)
            "down" -> path(0.25f,0.37f,0.5f,0.63f,0.75f,0.37f)
            "up" -> path(0.25f,0.63f,0.5f,0.37f,0.75f,0.63f)
            "edit" -> {
                path(0.19f,0.81f,0.24f,0.57f,0.68f,0.13f,0.87f,0.32f,0.43f,0.76f,0.19f,0.81f)
                line(0.58f,0.23f,0.77f,0.42f)
            }
            "close" -> { line(0.27f,0.27f,0.73f,0.73f);line(0.73f,0.27f,0.27f,0.73f) }
            "mic" -> {
                drawRoundRect(tint,topLeft = Offset(w*0.35f,h*0.08f),size = Size(w*0.30f,h*0.49f),cornerRadius = androidx.compose.ui.geometry.CornerRadius(w*0.15f),style = Stroke(stroke))
                path(0.19f,0.46f,0.19f,0.57f,0.24f,0.70f,0.36f,0.77f,0.64f,0.77f,0.76f,0.70f,0.81f,0.57f,0.81f,0.46f)
                line(0.5f,0.77f,0.5f,0.92f);line(0.34f,0.92f,0.66f,0.92f)
            }
        }
    }
}
