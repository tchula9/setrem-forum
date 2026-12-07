# SETREM Fórum — Especificação (team-plan / team-prd)

App Android nativo de perguntas e respostas para usuários e estudantes da SETREM.
A interface segue os **padrões públicos de UX do X** (antigo Twitter), observados no uso normal do
app. Não há código, nome, logotipo, ícone nem arte do X no projeto: a identidade é própria.

## 1. Engenharia reversa da UX do X → adaptação para fórum

| Padrão observado no X | Para que serve lá | Como fica no SETREM Fórum |
|---|---|---|
| Barra inferior com 4–5 destinos (Início, Explorar, Notificações, Perfil) | Navegação de um toque, sempre visível | Mesma barra: **Início · Explorar · Notificações · Perfil** |
| Barra superior com avatar à esquerda e marca centralizada | Identidade + acesso à conta | Avatar (abre o perfil) + marca "SETREM Fórum" |
| Abas no topo do feed ("Para você" / "Seguindo") | Dois recortes do mesmo feed | **Recentes** / **Sem resposta** (perguntas com 0 respostas) |
| Botão flutuante "+" para postar | Criação sempre a um toque | Igual: abre "Nova pergunta" |
| Tela de composição em tela cheia, com contador circular de caracteres | Escrita focada, limite visível | Igual, limite de **500** caracteres + seletor de **categoria** |
| Card de post: avatar, nome, @usuário · tempo relativo, texto, fileira de ações com contadores | Leitura rápida em lista | Igual + **chip de categoria** e selo **Resolvido** |
| Ações: responder, repostar, curtir, compartilhar | Engajamento | **Responder · Útil (curtir) · Salvar · Compartilhar** (o repost não faz sentido em fórum) |
| Fio (thread): post em destaque e respostas abaixo, barra "Postar sua resposta" fixa no rodapé | Conversa | Igual + autor da pergunta pode marcar uma resposta como **Solução** (fica fixada no topo) |
| Perfil: faixa colorida, avatar sobreposto, nome, @, bio, data de entrada, abas Posts/Respostas | Identidade | Igual + **curso** do estudante |
| Explorar: campo de busca + tendências | Descoberta | Busca por texto + **categorias** (cursos e assuntos) |
| Notificações: lista de interações | Retorno | Respostas às suas perguntas, "útil" recebidos e solução marcada |
| Menu "⋯" no post (denunciar, excluir) | Moderação | **Denunciar** (qualquer um) e **Excluir** (autor) |
| Puxar para atualizar, tempo relativo ("5 min") | Atualidade | Igual (Firestore já atualiza em tempo real) |

## 2. Requisitos e critérios de aceite

1. **Cadastro só com e-mail da SETREM**: domínio `setrem.com.br` ou subdomínio (`*.setrem.com.br`).
   Configurável em `app/build.gradle.kts` (`ALLOWED_EMAIL_DOMAIN`). Recusa qualquer outro com mensagem clara.
2. **Verificação de e-mail obrigatória** (modo Firebase): sem verificar, o usuário fica na tela
   "Verifique seu e-mail" (reenviar / já verifiquei / sair). As regras do Firestore também exigem `email_verified`.
3. Login, cadastro (nome, e-mail, senha ≥ 8, curso), recuperação de senha e sair.
4. Feed em tempo real com abas Recentes/Sem resposta e filtro por categoria.
5. Postar pergunta (≤ 500 caracteres, categoria obrigatória); responder no fio.
6. Curtir/"útil" com contador; salvar (local); compartilhar via Android Share.
7. Autor marca/desmarca a solução; a pergunta ganha o selo "Resolvido".
8. Notificações de resposta, útil e solução.
9. Perfil próprio e de outros usuários, edição de nome, curso e bio.
10. Busca por texto nas perguntas recentes + navegação por categoria.
11. Denunciar post; autor exclui o próprio post.
12. **Modo demonstração**: se o app for compilado sem `app/google-services.json`, roda com dados
    locais de exemplo (em memória), com faixa "Modo demonstração" visível. Nenhum código de UI muda.
13. Tema claro/escuro seguindo o sistema; textos em português do Brasil; acessível (contentDescription, alvos ≥ 48 dp).

## 3. Arquitetura

- Kotlin + Jetpack Compose (Material 3), arquitetura em camadas: `ui` → `data` (interfaces) → implementações.
- `model/` — modelos imutáveis (`Post`, `UserProfile`, `AppNotification`, `Category`).
- `data/AuthRepository`, `data/ForumRepository` — **contratos**. Implementações:
  - `data/firebase/*` — Firebase Auth + Firestore.
  - `data/demo/*` — em memória, com dados de exemplo.
- `data/ServiceLocator` escolhe a implementação no `Application.onCreate`:
  Firebase se `FirebaseApp.initializeApp(context) != null`, senão demo.
- `ui/` — tema, componentes, telas e ViewModels (somente via contratos, nunca SDK do Firebase direto).

### Firestore

```
users/{uid}            name, handle, course, bio, createdAt
                       (sem e-mail: o do próprio usuário vem do Firebase Auth; handle = parte local
                        do e-mail sem caracteres fora de [a-z0-9._], conferido pelas regras)
posts/{postId}         authorId, authorName, authorHandle, authorCourse, text, category,
                       parentId (null = pergunta), rootId, replyCount, replyOp (null), likeCount,
                       solutionId (null), createdAt
posts/{postId}/likes/{uid}             uid, createdAt   (uid permite a consulta collection group "meus úteis")
users/{uid}/notifications/{id}         type, fromUid, fromName, postId, rootId, snippet, createdAt, read
                                       (snippet = texto completo do post; a UI trunca)
                                       id = REPLY_<resposta> | LIKE_<post>_<remetente> | SOLUTION_<resposta>
                                       (um por evento; ao descurtir ou desmarcar/trocar a solução,
                                        o remetente apaga a sua no mesmo lote)
reports/{id}           postId, reporterId, reason, createdAt
```

Contadores (`replyCount`, `likeCount`) usam `FieldValue.increment` em lote atômico junto com a escrita
que os justifica; as regras só permitem alterar o contador em ±1 junto com o documento correspondente:
`likeCount` com o like do próprio usuário; `replyCount` com `replyOp` = id da resposta criada (+1) ou
excluída (−1) no mesmo lote. Notificações também só nascem no mesmo lote/transação do evento
(resposta criada, like criado, solução marcada). Categorias de perguntas vêm da lista fechada de
`Categories.all`; respostas herdam a categoria da pergunta.

## 4. Divisão da equipe (team-exec)

| Worker | Tipo | Escopo de arquivos (exclusivo) |
|---|---|---|
| worker-1 | executor | `app/src/main/java/br/com/setrem/forum/data/**`, `firestore.rules`, `firestore.indexes.json`, `firebase.json` |
| worker-2 | designer | `app/src/main/java/br/com/setrem/forum/ui/**`, `MainActivity.kt`, `res/**` |
| worker-3 | writer | `README.md`, `docs/CONFIGURAR_FIREBASE.md`, `docs/MANUAL_DO_USUARIO.md` |

Contratos compartilhados (`model/**`, `data/AuthRepository.kt`, `data/ForumRepository.kt`) pertencem ao lead.
