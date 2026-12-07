package br.com.setrem.forum.model

/** Limite de caracteres de uma pergunta ou resposta. */
const val MAX_POST_LENGTH = 500

data class UserProfile(
    val uid: String,
    val name: String,
    /** Identificador público sem "@", derivado do e-mail (ex.: "joao.silva"). */
    val handle: String,
    val email: String,
    val course: String,
    val bio: String = "",
    val createdAt: Long = 0L,
)

/**
 * Pergunta (parentId == null) ou resposta (parentId == id da pergunta).
 * Respostas são planas: todas apontam para a pergunta raiz (rootId).
 */
data class Post(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorHandle: String,
    val authorCourse: String,
    val text: String,
    val category: String,
    val parentId: String?,
    val rootId: String,
    val replyCount: Int = 0,
    val likeCount: Int = 0,
    /** Só em perguntas: id da resposta marcada como solução. */
    val solutionId: String? = null,
    val createdAt: Long,
) {
    val isQuestion: Boolean get() = parentId == null
    val isSolved: Boolean get() = solutionId != null
}

enum class NotificationType { REPLY, LIKE, SOLUTION }

data class AppNotification(
    val id: String,
    val type: NotificationType,
    val fromUid: String,
    val fromName: String,
    /** Post que gerou a notificação (resposta curtida, resposta nova ou solução). */
    val postId: String,
    /** Pergunta raiz, para abrir o fio. */
    val rootId: String,
    val snippet: String,
    val createdAt: Long,
    val read: Boolean = false,
)

data class Category(val id: String, val label: String)

object Categories {
    val all = listOf(
        Category("geral", "Geral"),
        Category("matricula", "Matrícula e secretaria"),
        Category("financeiro", "Financeiro e bolsas"),
        Category("ead", "EAD e AVA"),
        Category("biblioteca", "Biblioteca"),
        Category("estagio", "Estágio e TCC"),
        Category("ti", "Sistemas de Informação e TI"),
        Category("administracao", "Administração e Contábeis"),
        Category("agro", "Agronomia e Veterinária"),
        Category("saude", "Enfermagem, Nutrição e Psicologia"),
        Category("educacao", "Pedagogia e Licenciaturas"),
        Category("direito", "Direito"),
        Category("eventos", "Eventos e vida no campus"),
    )

    fun label(id: String): String = all.firstOrNull { it.id == id }?.label ?: "Geral"
}

/** Cursos oferecidos no cadastro; "Outro" cobre servidores e visitantes. */
val Courses = listOf(
    "Administração", "Agronomia", "Ciências Contábeis", "Direito", "Educação Física",
    "Enfermagem", "Medicina Veterinária", "Nutrição", "Pedagogia", "Psicologia",
    "Sistemas de Informação", "Ensino Técnico", "Pós-graduação", "Servidor / Professor", "Outro",
)

enum class FeedTab { RECENT, UNANSWERED }
