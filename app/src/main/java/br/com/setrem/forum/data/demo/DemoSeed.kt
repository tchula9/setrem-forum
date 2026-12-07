package br.com.setrem.forum.data.demo

import br.com.setrem.forum.model.Post
import br.com.setrem.forum.model.UserProfile

/**
 * Dados de exemplo do modo demonstração. Pessoas fictícias e respostas genéricas:
 * nada aqui é informação oficial da instituição (datas, valores, contatos).
 */
internal object DemoSeed {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    private class R(val author: Int, val minutesAfter: Long, val text: String, val likes: Int = 0)

    private class Q(
        val author: Int,
        val category: String,
        val hoursAgo: Long,
        val text: String,
        val likes: Int = 0,
        val replies: List<R> = emptyList(),
        /** Índice da resposta marcada como solução. */
        val solution: Int? = null,
    )

    private val people = listOf(
        Triple("Ana Beatriz Moraes", "ana.moraes", "Administração"),
        Triple("Lucas Ferreira", "lucas.ferreira", "Sistemas de Informação"),
        Triple("Mariana Schneider", "mariana.schneider", "Enfermagem"),
        Triple("Gabriel Rocha", "gabriel.rocha", "Agronomia"),
        Triple("Júlia Weber", "julia.weber", "Pedagogia"),
        Triple("Rafael Kunz", "rafael.kunz", "Direito"),
        Triple("Camila Teixeira", "camila.teixeira", "Ciências Contábeis"),
        Triple("Pedro Henrique Alves", "pedro.alves", "Medicina Veterinária"),
    )

    val users: List<UserProfile> = people.mapIndexed { i, (name, handle, course) ->
        UserProfile(
            uid = "seed-${i + 1}",
            name = name,
            handle = handle,
            email = "", // como no Firestore: e-mail de terceiros não é público
            course = course,
            bio = "Estudante de $course.",
        )
    }

    /** E-mail fictício (o handle é derivado dele, como no app real). */
    fun emailOf(user: UserProfile): String = "${user.handle}@setrem.com.br"

    private val questions = listOf(
        Q(
            0, "matricula", 3,
            "Alguém sabe até quando dá para fazer a rematrícula online neste semestre? Não achei o prazo no portal.",
            likes = 5,
            replies = listOf(
                R(1, 25, "O calendário acadêmico costuma ficar no portal do aluno. Se não aparecer, a secretaria acadêmica responde rápido.", 4),
                R(6, 50, "Confere também se não tem nenhuma pendência no financeiro, às vezes isso trava a rematrícula.", 2),
            ),
            solution = 0,
        ),
        Q(
            4, "ead", 20,
            "O AVA está pedindo para eu trocar a senha toda vez que entro. É normal ou é erro no meu cadastro?",
            likes = 3,
            replies = listOf(
                R(1, 15, "Comigo acontecia quando o navegador bloqueava cookies. Testa numa aba anônima ou em outro navegador.", 3),
                R(2, 90, "Se continuar, abre um chamado com o suporte de TI. Eles conseguem resetar o acesso."),
            ),
        ),
        Q(
            7, "biblioteca", 27,
            "Como faço para renovar um livro da biblioteca sem ir até lá? Estou no estágio e não consigo passar no horário.",
            likes = 6,
            replies = listOf(
                R(4, 40, "Dá pra renovar pelo sistema da biblioteca com o mesmo login do portal. Só não renova se alguém tiver reservado o livro.", 5),
            ),
            solution = 0,
        ),
        Q(
            2, "estagio", 48,
            "Quem já entregou o termo de compromisso de estágio: precisa da assinatura do orientador antes de levar ao setor de estágios?",
            likes = 2,
            replies = listOf(
                R(0, 120, "No meu caso pediram todas as assinaturas antes (empresa, aluno e orientador), mas confirma com o setor de estágios porque pode variar por curso.", 2),
            ),
        ),
        Q(
            6, "financeiro", 53,
            "Alguém já pediu bolsa ou desconto pelos programas da instituição? Quais documentos costumam pedir?",
            likes = 8,
            replies = listOf(
                R(0, 30, "Normalmente pedem comprovantes de renda de quem mora com você e comprovante de residência. O edital traz a lista completa, vale ler com calma.", 4),
                R(5, 75, "Dica: deixa tudo digitalizado antes de abrir o prazo, costuma ser corrido.", 3),
            ),
        ),
        Q(
            1, "ti", 70,
            "Galera de SI, qual linguagem vocês recomendam estudar nas férias para chegar mais preparado em Estrutura de Dados?",
            likes = 4,
            replies = listOf(
                R(7, 20, "Comecei com Python pra treinar lógica e depois fui pra Java. O importante é praticar listas, pilhas e filas.", 3),
                R(0, 180, "Sites de desafios de programação ajudam muito a fixar."),
            ),
        ),
        Q(
            4, "eventos", 96,
            "A programação da semana acadêmica costuma ser aberta à comunidade? Queria levar meu irmão que vai prestar vestibular.",
            likes = 3,
            replies = listOf(
                R(2, 60, "Algumas palestras costumam ser abertas, mas o melhor é perguntar na secretaria ou acompanhar os canais oficiais.", 2),
            ),
            solution = 0,
        ),
        Q(
            5, "geral", 120,
            "O Wi-Fi do campus está caindo direto no bloco das salas de aula. Mais alguém com esse problema?",
            likes = 9,
            replies = listOf(
                R(3, 10, "Aqui também, principalmente no intervalo.", 1),
                R(1, 45, "Esquecer a rede e conectar de novo resolveu pra mim. Se não resolver, avisa o suporte de TI pra verificarem o ponto de acesso.", 6),
            ),
            solution = 1,
        ),
        Q(
            3, "agro", 145,
            "Alguém tem material de apoio sobre análise de solo para quem está começando? A parte de interpretar os laudos está difícil.",
            likes = 2,
        ),
        Q(
            2, "saude", 170,
            "Para as aulas práticas de Enfermagem, o jaleco precisa ter o nome bordado ou pode ser liso?",
            likes = 1,
            replies = listOf(
                R(4, 35, "Na minha turma pediram identificação com nome, mas é melhor confirmar com a coordenação do curso."),
            ),
        ),
        Q(
            5, "direito", 195,
            "Dicas para organizar o estudo de Direito Constitucional? Tem muito artigo pra revisar.",
            likes = 5,
            replies = listOf(
                R(6, 30, "Mapa mental por tema me salvou. E ler a lei seca junto com os resumos.", 2),
                R(0, 240, "Grupo de estudo também ajuda bastante. A gente se reúne na biblioteca."),
            ),
        ),
        Q(
            4, "educacao", 240,
            "As horas de atividades complementares podem ser de cursos online gratuitos? Alguém já validou assim?",
            likes = 4,
        ),
        Q(
            0, "administracao", 290,
            "Quem já fez Contabilidade Gerencial: vale a pena comprar calculadora financeira ou dá pra usar aplicativo?",
            likes = 3,
            replies = listOf(
                R(6, 55, "Depende do professor. Pergunta na primeira aula se a calculadora vai ser exigida na prova.", 3),
            ),
            solution = 0,
        ),
        Q(
            7, "geral", 315,
            "Sou novo na cidade. Onde vocês costumam almoçar perto do campus sem gastar muito?",
            likes = 2,
        ),
    )

    fun populate(db: DemoDatabase, now: Long = System.currentTimeMillis()) {
        val byId = users.associateBy { it.uid }
        val posts = LinkedHashMap<String, Post>()
        val likes = HashSet<Pair<String, String>>()

        fun likers(postId: String, count: Int, exclude: String) {
            byId.keys.filter { it != exclude }.take(count).forEach { likes += postId to it }
        }

        questions.forEachIndexed { qi, q ->
            val qid = "seed-q${qi + 1}"
            val author = users[q.author]
            val qTime = now - q.hoursAgo * HOUR
            val replyIds = q.replies.indices.map { "seed-q${qi + 1}-r${it + 1}" }
            q.replies.forEachIndexed { ri, r ->
                val ra = users[r.author]
                val rid = replyIds[ri]
                val count = r.likes.coerceAtMost(users.size - 1)
                posts[rid] = Post(
                    id = rid, authorId = ra.uid, authorName = ra.name, authorHandle = ra.handle,
                    authorCourse = ra.course, text = r.text, category = q.category,
                    parentId = qid, rootId = qid, likeCount = count,
                    createdAt = qTime + r.minutesAfter * MINUTE,
                )
                likers(rid, count, ra.uid)
            }
            val count = q.likes.coerceAtMost(users.size - 1)
            posts[qid] = Post(
                id = qid, authorId = author.uid, authorName = author.name, authorHandle = author.handle,
                authorCourse = author.course, text = q.text, category = q.category,
                parentId = null, rootId = qid, replyCount = q.replies.size, likeCount = count,
                solutionId = q.solution?.let { replyIds[it] }, createdAt = qTime,
            )
            likers(qid, count, author.uid)
        }

        db.users.value = db.users.value + byId
        db.accounts.value = db.accounts.value + users.associate { u ->
            val email = emailOf(u)
            email to DemoDatabase.Account(u.uid, email, password = "", verified = true, seed = true)
        }
        db.posts.value = db.posts.value + posts
        db.likes.value = db.likes.value + likes
    }
}
