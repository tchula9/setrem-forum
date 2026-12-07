package br.com.setrem.forum.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.setrem.forum.model.MAX_POST_LENGTH
import br.com.setrem.forum.ui.theme.ForumTheme

/**
 * Anel de progresso dos caracteres: preenche conforme o texto cresce, fica âmbar perto do
 * limite (mostra o restante quando faltam ≤ 20) e vermelho quando passa do limite.
 */
@Composable
fun CharCounterRing(
    length: Int,
    modifier: Modifier = Modifier,
    max: Int = MAX_POST_LENGTH,
) {
    val remaining = max - length
    val near = remaining <= 20
    val over = remaining < 0
    val targetColor = when {
        over -> MaterialTheme.colorScheme.error
        near -> ForumTheme.colors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val color by animateColorAsState(targetColor, label = "ringColor")
    val progress by animateFloatAsState((length.toFloat() / max).coerceIn(0f, 1f), label = "ringProgress")
    val ringSize by animateDpAsState(if (near) 30.dp else 22.dp, label = "ringSize")
    val track = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .size(30.dp)
            .semantics {
                contentDescription = if (over) {
                    "${-remaining} caracteres acima do limite"
                } else {
                    "$remaining caracteres restantes"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!over || remaining > -100) {
            Canvas(Modifier.size(ringSize)) {
                val stroke = 2.5.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = track,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke),
                )
                if (progress > 0f) {
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        if (near) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = remaining.toString(),
                    color = color,
                    fontSize = if (remaining <= -10) 9.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
