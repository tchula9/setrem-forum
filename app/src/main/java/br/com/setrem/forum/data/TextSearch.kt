package br.com.setrem.forum.data

import br.com.setrem.forum.model.Categories
import br.com.setrem.forum.model.Post
import java.text.Normalizer
import java.util.Locale

/** Busca no aparelho, sem diferenciar maiúsculas e acentos. */
object TextSearch {
    private val MARKS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)

    /** Todas as palavras de [query] precisam aparecer no texto, autor ou categoria. Busca vazia → lista vazia. */
    fun filter(posts: List<Post>, query: String): List<Post> {
        val terms = normalize(query).trim().split(SPACES).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        return posts.filter { p ->
            val haystack = normalize(
                "${p.text} ${p.authorName} ${p.authorHandle} ${Categories.label(p.category)}"
            )
            terms.all { it in haystack }
        }
    }
}
