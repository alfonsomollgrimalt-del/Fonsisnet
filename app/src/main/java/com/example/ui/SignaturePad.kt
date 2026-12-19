package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.SignaturePoint

@Composable
fun SignaturePad(
    strokes: List<List<SignaturePoint>>,
    onStrokesChanged: (List<List<SignaturePoint>>) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeStroke by remember { mutableStateOf<List<SignaturePoint>>(emptyList()) }
    val latestStrokes by rememberUpdatedState(strokes)
    val latestOnChanged by rememberUpdatedState(onStrokesChanged)
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.5.dp, MaterialTheme.colorScheme.outline, shape)
            .testTag("signature_pad")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val current = mutableListOf(
                        SignaturePoint(
                            (down.position.x / w).coerceIn(0f, 1f),
                            (down.position.y / h).coerceIn(0f, 1f)
                        )
                    )
                    activeStroke = current.toList()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        current.add(
                            SignaturePoint(
                                (change.position.x / w).coerceIn(0f, 1f),
                                (change.position.y / h).coerceIn(0f, 1f)
                            )
                        )
                        activeStroke = current.toList()
                    }

                    if (current.isNotEmpty()) {
                        latestOnChanged(latestStrokes + listOf(current.toList()))
                    }
                    activeStroke = emptyList()
                }
            }
    ) {
        if (strokes.isEmpty() && activeStroke.isEmpty()) {
            Text(
                text = stringResource(R.string.signature_placeholder),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Canvas(modifier = Modifier.matchParentSize()) {
            val allStrokes = if (activeStroke.isNotEmpty()) {
                strokes + listOf(activeStroke)
            } else {
                strokes
            }
            allStrokes.forEach { stroke ->
                if (stroke.size == 1) {
                    drawCircle(
                        color = Color(0xFF0F172A),
                        radius = 3.dp.toPx(),
                        center = Offset(stroke[0].x * size.width, stroke[0].y * size.height)
                    )
                } else if (stroke.size > 1) {
                    val path = Path().apply {
                        moveTo(stroke[0].x * size.width, stroke[0].y * size.height)
                        for (i in 1 until stroke.size) {
                            lineTo(stroke[i].x * size.width, stroke[i].y * size.height)
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color(0xFF0F172A),
                        style = Stroke(
                            width = 3.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}
