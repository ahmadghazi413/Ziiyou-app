package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.model.AnnotationStroke
import com.example.model.AnnotationTool
import com.example.model.NormalizedPoint
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun AnnotationCanvasOverlay(
    strokes: List<AnnotationStroke>,
    drawingEnabled: Boolean,
    tool: AnnotationTool,
    colorHex: Long,
    localPeerId: String,
    localName: String,
    onAddStroke: (AnnotationStroke) -> Unit,
    onEraseNear: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activePoints by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    val currentStrokes by rememberUpdatedState(strokes)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (drawingEnabled) {
                    Modifier.pointerInput(tool, colorHex) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val pt = NormalizedPoint(
                                    x = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                    y = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
                                )
                                if (tool == AnnotationTool.ERASER) {
                                    findNearestStrokeId(currentStrokes, pt)?.let(onEraseNear)
                                } else {
                                    activePoints = listOf(pt)
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val pt = NormalizedPoint(
                                    x = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                    y = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
                                )
                                if (tool == AnnotationTool.ERASER) {
                                    findNearestStrokeId(currentStrokes, pt)?.let(onEraseNear)
                                } else {
                                    activePoints = if (tool == AnnotationTool.ARROW || tool == AnnotationTool.RECT) {
                                        listOf(activePoints.firstOrNull() ?: pt, pt)
                                    } else {
                                        activePoints + pt
                                    }
                                }
                            },
                            onDragEnd = {
                                if (tool != AnnotationTool.ERASER && activePoints.size >= 2) {
                                    onAddStroke(
                                        AnnotationStroke(
                                            senderId = localPeerId,
                                            senderName = localName,
                                            tool = tool,
                                            colorHex = colorHex,
                                            widthDp = if (tool == AnnotationTool.HIGHLIGHTER) 12f else 3.5f,
                                            points = activePoints,
                                        ),
                                    )
                                }
                                activePoints = emptyList()
                            },
                            onDragCancel = {
                                activePoints = emptyList()
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        strokes.forEach { stroke ->
            drawAnnotationStroke(stroke)
        }
        if (tool != AnnotationTool.ERASER && activePoints.size >= 2) {
            drawAnnotationStroke(
                AnnotationStroke(
                    senderId = localPeerId,
                    senderName = localName,
                    tool = tool,
                    colorHex = colorHex,
                    widthDp = if (tool == AnnotationTool.HIGHLIGHTER) 12f else 3.5f,
                    points = activePoints,
                ),
            )
        }
    }
}

private fun DrawScope.drawAnnotationStroke(stroke: AnnotationStroke) {
    val pts = stroke.points
    if (pts.size < 2) return
    val baseColor = Color(stroke.colorHex)
    val color = if (stroke.tool == AnnotationTool.HIGHLIGHTER) baseColor.copy(alpha = 0.36f) else baseColor
    val strokePx = stroke.widthDp * density

    when (stroke.tool) {
        AnnotationTool.PEN, AnnotationTool.HIGHLIGHTER -> {
            val path = Path().apply {
                moveTo(pts.first().x * size.width, pts.first().y * size.height)
                for (i in 1 until pts.size) {
                    lineTo(pts[i].x * size.width, pts[i].y * size.height)
                }
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        AnnotationTool.ARROW -> {
            val start = Offset(pts.first().x * size.width, pts.first().y * size.height)
            val end = Offset(pts.last().x * size.width, pts.last().y * size.height)
            drawLine(color = color, start = start, end = end, strokeWidth = strokePx, cap = StrokeCap.Round)
            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val headLen = 14f * density
            val p1 = Offset(
                end.x - headLen * cos(angle - PI / 6).toFloat(),
                end.y - headLen * sin(angle - PI / 6).toFloat(),
            )
            val p2 = Offset(
                end.x - headLen * cos(angle + PI / 6).toFloat(),
                end.y - headLen * sin(angle + PI / 6).toFloat(),
            )
            drawLine(color = color, start = end, end = p1, strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(color = color, start = end, end = p2, strokeWidth = strokePx, cap = StrokeCap.Round)
        }
        AnnotationTool.RECT -> {
            val x1 = pts.first().x * size.width
            val y1 = pts.first().y * size.height
            val x2 = pts.last().x * size.width
            val y2 = pts.last().y * size.height
            drawRect(
                color = color,
                topLeft = Offset(minOf(x1, x2), minOf(y1, y2)),
                size = Size(kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1)),
                style = Stroke(width = strokePx, join = StrokeJoin.Round),
            )
        }
        AnnotationTool.ERASER -> Unit
    }
}

private fun findNearestStrokeId(strokes: List<AnnotationStroke>, target: NormalizedPoint): String? {
    val threshold = 0.055f
    return strokes.lastOrNull { stroke ->
        stroke.points.any { pt ->
            hypot(pt.x - target.x, pt.y - target.y) <= threshold
        }
    }?.id
}
