package com.gr8meow.meowcast

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Ic { Play, Pause, Stop, Next, Prev, Cast, List, Tv, Tune, Refresh, Plus, Trash, Volume, Video, Music, Photo }

fun kindIcon(k: Kind): Ic = when (k) {
    Kind.VIDEO -> Ic.Video
    Kind.AUDIO -> Ic.Music
    Kind.IMAGE -> Ic.Photo
}

/** Hand-drawn 24x24 icons, so the app needs no icon library. */
@Composable
fun MIcon(ic: Ic, tint: Color, dp: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(dp)) {
        val s = size.minDimension / 24f
        val sw = 2f * s
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun sz(w: Float, h: Float) = Size(w * s, h * s)
        fun poly(vararg pts: Pair<Float, Float>, closed: Boolean = true): Path {
            val path = Path()
            path.moveTo(pts[0].first * s, pts[0].second * s)
            for (i in 1 until pts.size) path.lineTo(pts[i].first * s, pts[i].second * s)
            if (closed) path.close()
            return path
        }

        when (ic) {
            Ic.Play -> drawPath(poly(8f to 5f, 19f to 12f, 8f to 19f), tint)
            Ic.Pause -> {
                drawRoundRect(tint, p(6f, 5f), sz(4f, 14f), CornerRadius(1f * s))
                drawRoundRect(tint, p(14f, 5f), sz(4f, 14f), CornerRadius(1f * s))
            }
            Ic.Stop -> drawRoundRect(tint, p(6f, 6f), sz(12f, 12f), CornerRadius(2f * s))
            Ic.Next -> {
                drawPath(poly(6f to 6f, 15f to 12f, 6f to 18f), tint)
                drawRoundRect(tint, p(16.5f, 6f), sz(2.5f, 12f), CornerRadius(1f * s))
            }
            Ic.Prev -> {
                drawPath(poly(18f to 6f, 9f to 12f, 18f to 18f), tint)
                drawRoundRect(tint, p(5f, 6f), sz(2.5f, 12f), CornerRadius(1f * s))
            }
            Ic.Cast -> {
                drawPath(
                    poly(3f to 9f, 3f to 5f, 21f to 5f, 21f to 19f, 13f to 19f, closed = false),
                    tint, style = stroke
                )
                for (r in listOf(4f, 8f)) {
                    drawArc(
                        color = tint, startAngle = -90f, sweepAngle = 90f, useCenter = false,
                        topLeft = Offset((3f - r) * s, (19f - r) * s), size = Size(2f * r * s, 2f * r * s),
                        style = stroke
                    )
                }
                drawCircle(tint, 1.3f * s, p(3.5f, 19f))
            }
            Ic.List -> {
                for (y in listOf(6f, 12f, 18f)) {
                    drawRoundRect(tint, p(9f, y - 1f), sz(11f, 2f), CornerRadius(1f * s))
                    drawCircle(tint, 1.5f * s, p(5f, y))
                }
            }
            Ic.Tv -> {
                drawRoundRect(tint, p(3f, 5f), sz(18f, 12f), CornerRadius(2.5f * s), style = stroke)
                drawLine(tint, p(8f, 20f), p(16f, 20f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            Ic.Tune -> {
                for ((y, x) in listOf(6f to 9f, 12f to 15f, 18f to 8f)) {
                    drawLine(tint, p(4f, y), p(20f, y), strokeWidth = sw, cap = StrokeCap.Round)
                    drawCircle(tint, 2.5f * s, p(x, y))
                }
            }
            Ic.Refresh -> {
                drawArc(
                    color = tint, startAngle = -40f, sweepAngle = 290f, useCenter = false,
                    topLeft = p(5f, 5f), size = sz(14f, 14f), style = stroke
                )
                drawPath(poly(12.9f to 4.2f, 10.6f to 8.2f, 8.6f to 2.6f), tint)
            }
            Ic.Plus -> {
                drawLine(tint, p(12f, 5f), p(12f, 19f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, p(5f, 12f), p(19f, 12f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            Ic.Trash -> {
                drawLine(tint, p(4.5f, 6.5f), p(19.5f, 6.5f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, p(9.5f, 4f), p(14.5f, 4f), strokeWidth = sw, cap = StrokeCap.Round)
                drawPath(
                    poly(6.5f to 6.5f, 7.5f to 19f, 16.5f to 19f, 17.5f to 6.5f, closed = false),
                    tint, style = stroke
                )
            }
            Ic.Volume -> {
                drawPath(poly(4f to 9f, 8f to 9f, 13f to 5f, 13f to 19f, 8f to 15f, 4f to 15f), tint)
                for (r in listOf(4f, 7f)) {
                    drawArc(
                        color = tint, startAngle = -45f, sweepAngle = 90f, useCenter = false,
                        topLeft = Offset((13f - r) * s, (12f - r) * s), size = Size(2f * r * s, 2f * r * s),
                        style = stroke
                    )
                }
            }
            Ic.Video -> {
                drawRoundRect(tint, p(3f, 6f), sz(18f, 12f), CornerRadius(2.5f * s), style = stroke)
                drawPath(poly(10f to 9.5f, 15f to 12f, 10f to 14.5f), tint)
            }
            Ic.Music -> {
                drawCircle(tint, 3f * s, p(8f, 17f))
                drawLine(tint, p(11f, 17f), p(11f, 5f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, p(11f, 5f), p(18f, 7f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            Ic.Photo -> {
                drawRoundRect(tint, p(3f, 5f), sz(18f, 14f), CornerRadius(2.5f * s), style = stroke)
                drawCircle(tint, 1.8f * s, p(9f, 10f))
                drawPath(
                    poly(4.5f to 17.5f, 10f to 13f, 14f to 16.5f, 17f to 14f, 19.5f to 16.5f, closed = false),
                    tint, style = stroke
                )
            }
        }
    }
}
