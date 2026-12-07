package br.com.setrem.forum.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

private val MONTHS = listOf(
    "jan.", "fev.", "mar.", "abr.", "mai.", "jun.",
    "jul.", "ago.", "set.", "out.", "nov.", "dez.",
)

private fun Long.toLocal(): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(this), ZoneId.systemDefault())

/** Tempo relativo curto, no estilo de feed: "agora", "5 min", "3 h", "2 d", "14 de out.". */
fun relativeTime(createdAt: Long, now: Long = System.currentTimeMillis()): String {
    val diff = (now - createdAt).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> "agora"
        minutes < 60 -> "$minutes min"
        hours < 24 -> "$hours h"
        days < 7 -> "$days d"
        else -> {
            val date = createdAt.toLocal()
            val today = now.toLocal()
            val base = "${date.dayOfMonth} de ${MONTHS[date.monthValue - 1]}"
            if (date.year == today.year) base else "$base de ${date.year}"
        }
    }
}

/** Versão por extenso para leitores de tela. */
fun relativeTimeSpoken(createdAt: Long, now: Long = System.currentTimeMillis()): String {
    val diff = (now - createdAt).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> "agora"
        minutes < 60 -> "há $minutes ${if (minutes == 1L) "minuto" else "minutos"}"
        hours < 24 -> "há $hours ${if (hours == 1L) "hora" else "horas"}"
        days < 7 -> "há $days ${if (days == 1L) "dia" else "dias"}"
        else -> "em ${relativeTime(createdAt, now)}"
    }
}

/** "14 de out. de 2026 · 15:30" */
fun fullDateTime(createdAt: Long): String {
    val d = createdAt.toLocal()
    val hh = d.hour.toString().padStart(2, '0')
    val mm = d.minute.toString().padStart(2, '0')
    return "${d.dayOfMonth} de ${MONTHS[d.monthValue - 1]} de ${d.year} · $hh:$mm"
}

/** "Entrou em out. de 2026" */
fun joinedDate(createdAt: Long): String {
    if (createdAt <= 0L) return "Membro da comunidade SETREM"
    val d = createdAt.toLocal()
    return "Entrou em ${MONTHS[d.monthValue - 1]} de ${d.year}"
}

/** Relógio compartilhado que avança a cada 30 s para atualizar os tempos relativos. */
val LocalNow = compositionLocalOf { System.currentTimeMillis() }

@Composable
fun rememberTickingNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000L)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** Formata contadores como no feed: 1.234 → "1,2 mil". */
fun compactCount(n: Int): String = when {
    n <= 0 -> ""
    n < 1_000 -> n.toString()
    n < 10_000 -> {
        val v = n / 100 / 10.0
        "${v.toString().replace('.', ',').removeSuffix(",0")} mil"
    }
    n < 1_000_000 -> "${n / 1_000} mil"
    else -> "${n / 1_000_000} mi"
}

/** "1 resposta", "3 respostas", "0 respostas". */
fun plural(n: Int, singular: String, pluralForm: String): String =
    "$n ${if (n == 1) singular else pluralForm}"
