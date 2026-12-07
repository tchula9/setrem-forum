package br.com.setrem.forum.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.setrem.forum.ui.theme.AvatarPalette
import kotlin.math.abs

/** Cor estável derivada do uid: o mesmo usuário tem sempre a mesma cor. */
fun avatarColor(uid: String): Color {
    var h = 7
    uid.forEach { h = h * 31 + it.code }
    return AvatarPalette[abs(h % AvatarPalette.size)]
}

fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts.first().take(1) + parts.last().take(1)).uppercase()
    }
}

@Composable
fun Avatar(
    uid: String,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    borderColor: Color? = null,
    borderWidth: Dp = 0.dp,
    /** null = decorativo (o nome já aparece ao lado). */
    description: String? = null,
) {
    val fontSize = (size.value * 0.4f).sp
    Box(
        modifier = modifier
            .size(size)
            .then(if (borderColor != null) Modifier.border(borderWidth, borderColor, CircleShape) else Modifier)
            .padding(borderWidth)
            .clip(CircleShape)
            .background(avatarColor(uid))
            .clearAndSetSemantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialsOf(name),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            maxLines = 1,
        )
    }
}
