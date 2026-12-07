# SETREM Fórum

Aplicativo Android de perguntas e respostas para estudantes, professores e servidores da
SETREM (Três de Maio/RS). Cada pessoa pode fazer uma pergunta sobre a vida acadêmica, o campus
ou um curso, e receber respostas da comunidade. Quem fez a pergunta pode marcar uma resposta
como solução.

- **Plataforma:** Android 8.0 (API 26) ou superior
- **Linguagem:** Kotlin, com Jetpack Compose e Material 3
- **Backend:** Firebase Authentication (e-mail e senha) e Cloud Firestore
- **Pacote:** `br.com.setrem.forum`

> A interface se inspira em padrões públicos de experiência de uso do X (feed, fios de resposta,
> curtir, perfil, busca, notificações). O projeto não usa código, marca, logotipo ou arte do X.
> A identidade visual é própria do SETREM Fórum.

## Como testar (professor)

1. Baixe o APK [`dist/SETREM-Forum-1.0.0.apk`](dist/SETREM-Forum-1.0.0.apk) (botão "Download raw file") e instale no Android. Permita "instalar apps desconhecidos" quando o celular pedir.
2. O APK está em **modo demonstração**: os dados ficam no próprio celular, sem servidor.
3. Entre com qualquer e-mail `@setrem.com.br` e senha de 8 caracteres ou mais (ex.: `teste@setrem.com.br` / `setrem2026`). Um e-mail de outro domínio, como Gmail, é recusado de propósito.
4. Roteiro sugerido: publicar uma pergunta, esperar a resposta automática (~5 s) e a notificação, marcar a resposta como solução, abrir perfil, busca e tema escuro.

Para compilar: Android Studio (JDK 17+), `./gradlew assembleDebug`. Testes: `./gradlew testDebugUnitTest` e, para as 215 regras do Firestore, `tests/firestore-rules/run-tests.sh` (precisa do Firebase CLI).

Para usar o app como estudante, veja o [manual do usuário](docs/MANUAL_DO_USUARIO.md).
Para colocar o app no ar com o Firebase, veja [configurar o Firebase](docs/CONFIGURAR_FIREBASE.md).
A especificação completa está em [docs/DESIGN.md](docs/DESIGN.md).

---

## Funcionalidades

- Cadastro restrito a e-mails institucionais (`setrem.com.br` e subdomínios) com verificação de e-mail obrigatória
- Login, recuperação de senha e saída da conta
- Feed em tempo real com abas **Recentes** e **Sem resposta**, e filtro por categoria
- Perguntas e respostas de até 500 caracteres; a pergunta exige categoria
- Respostas em fio, com barra "Postar sua resposta" fixa no rodapé
- Marcar como **útil** (com contador), **salvar** no aparelho e **compartilhar** (envia o texto, sem link)
- Autor da pergunta marca ou desmarca uma **solução**, que fica fixada no topo e ganha o selo "Resolvido"
- Notificações de respostas, úteis e soluções
- Perfil próprio e de outros usuários, com edição de nome, curso e bio
- Busca por texto nas perguntas recentes e navegação por categoria
- Denunciar qualquer post; o autor pode excluir o próprio post
- Tema claro ou escuro, seguindo a configuração do sistema
- Textos em português do Brasil

---

## Estrutura do projeto

```
forum-setrem/
├── app/
│   ├── build.gradle.kts          # versão, domínio de e-mail permitido, assinatura
│   ├── google-services.json      # (você adiciona) configuração do Firebase
│   └── src/main/java/br/com/setrem/forum/
│       ├── model/                # modelos imutáveis: Post, UserProfile, AppNotification, Category
│       ├── data/                 # contratos AuthRepository e ForumRepository, ServiceLocator e EmailPolicy
│       │   ├── firebase/         # implementação com Firebase Auth e Cloud Firestore
│       │   └── demo/             # implementação em memória, com dados de exemplo
│       ├── ui/                   # tema, componentes, telas e ViewModels
│       ├── ForumApp.kt           # Application: inicializa o ServiceLocator
│       └── MainActivity.kt       # ponto de entrada da interface
├── docs/
│   ├── DESIGN.md                 # especificação e padrões de interface
│   ├── CONFIGURAR_FIREBASE.md    # passo a passo do Firebase
│   └── MANUAL_DO_USUARIO.md      # guia para estudantes
├── keystore/
│   └── setrem-forum.jks          # (você gera) chave de assinatura de release; não versionar
├── firestore.rules               # regras de segurança do Firestore
├── firestore.indexes.json        # índices compostos e exceções de campo do Firestore
├── firebase.json                 # aponta para as regras e os índices (Firebase CLI)
├── build-apk.ps1                 # gera o APK no Windows
├── keystore.properties           # (para release) dados da chave de assinatura; não versionar
└── dist/                         # APKs gerados pelo build-apk.ps1
```

As telas e os ViewModels conversam com os dados somente pelos contratos de `data/`. Nenhuma tela
usa o SDK do Firebase diretamente. Por isso, trocar a implementação não exige mudar a interface.

---

## Como compilar

### Pré-requisitos

- Windows com o **Android Studio** instalado em `C:\Program Files\Android\Android Studio`.
  O build usa o JDK embutido (`jbr`) do Android Studio.
- Android SDK instalado pelo Android Studio. O arquivo `local.properties` na raiz aponta o SDK
  (`sdk.dir=...`). O Android Studio cria esse arquivo sozinho ao abrir o projeto.
- Conexão com a internet na primeira compilação, para o Gradle baixar as dependências.

O projeto usa o Gradle Wrapper (`gradlew.bat`), então não é preciso instalar o Gradle.

### Gerar o APK

No PowerShell, na pasta do projeto:

```powershell
# APK de debug: não precisa de assinatura própria
.\build-apk.ps1 -Debug

# APK de release: exige keystore.properties (ver "Assinar o APK de release")
.\build-apk.ps1
```

O APK sai em:

- `dist\SETREM-Forum-debug.apk`
- `dist\SETREM-Forum-release.apk`

O script define uma pasta temporária sem acentos (`C:\gtmp`). Isso evita a falha
"Unable to establish loopback connection" do Java quando o caminho do usuário tem acento.

Para compilar pelo Android Studio, abra a pasta do projeto e use **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
Pelo Android Studio, o APK fica em `app\build\outputs\apk\`.

---

## Modo demonstração e modo Firebase

O modo é definido na compilação, pela presença do arquivo `app/google-services.json`.

| Situação | Modo | Como se comporta |
|---|---|---|
| Sem `app/google-services.json` | **Demonstração** | Dados de exemplo mantidos só na memória. Ao fechar o app, as alterações se perdem. Uma faixa "Modo demonstração" fica visível. |
| Com `app/google-services.json` | **Firebase** | Login real, perguntas e respostas no Cloud Firestore, verificação de e-mail obrigatória. |

No modo demonstração, o código de interface é o mesmo do modo Firebase. Use o modo
demonstração para testar a interface sem configurar nada.

Para ativar o modo Firebase, siga [docs/CONFIGURAR_FIREBASE.md](docs/CONFIGURAR_FIREBASE.md).
Depois, gere o APK de novo. O plugin `com.google.gms.google-services` é aplicado sozinho quando o
arquivo existe.

---

## Domínio de e-mail permitido

O cadastro aceita somente e-mails do domínio `setrem.com.br` ou de qualquer subdomínio dele
(por exemplo, `aluno.setrem.com.br`). Outros endereços recebem uma mensagem de erro no cadastro.

A regra do app está em `app/build.gradle.kts`, na constante `ALLOWED_EMAIL_DOMAIN`:

```kotlin
buildConfigField("String", "ALLOWED_EMAIL_DOMAIN", "\"setrem.com.br\"")
```

A regra também existe no servidor, em `firestore.rules`, escrita diretamente no domínio
(`setrem[.]com[.]br`). Por isso, trocar o domínio exige duas alterações:

1. Mude o valor de `ALLOWED_EMAIL_DOMAIN` e gere o APK de novo.
2. Atualize a expressão que valida o e-mail em `firestore.rules` e publique as regras de novo.

**Subdomínios:** hoje qualquer subdomínio de `setrem.com.br` é aceito. Para aceitar só alguns
(por exemplo, `alunos.setrem.com.br`), é preciso alterar a validação em `EmailPolicy` e em
`firestore.rules`. Antes de fazer isso, confirme com a TI quais domínios existem de fato.

---

## Assinar o APK de release

O APK de release **exige** o arquivo `keystore.properties` na raiz. Sem ele, o build de release
falha. O build de debug não precisa de nada disso.

### Gerar a chave (se ainda não existir)

Se o arquivo `keystore\setrem-forum.jks` já existir, pule para "Configurar o keystore.properties".

1. Crie a pasta e gere a chave com o `keytool` do JDK do Android Studio:

   ```powershell
   New-Item -ItemType Directory -Force keystore
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore keystore\setrem-forum.jks -keyalg RSA -keysize 2048 -validity 10000 -alias setrem-forum
   ```

   O comando pede uma senha para o arquivo e uma senha para a chave. Anote as duas.

### Configurar o keystore.properties

2. Crie o arquivo `keystore.properties` na raiz do projeto, com este formato:

   ```properties
   storeFile=keystore/setrem-forum.jks
   storePassword=SENHA_DO_ARQUIVO
   keyAlias=setrem-forum
   keyPassword=SENHA_DA_CHAVE
   ```

   O caminho de `storeFile` é relativo à raiz do projeto.

3. Rode `.\build-apk.ps1`. O APK sai assinado com a sua chave.

### Backup obrigatório

**Faça backup destes dois arquivos e guarde-os em lugar seguro, fora do computador de trabalho
(por exemplo, um gerenciador de senhas ou um pendrive guardado):**

- `keystore\setrem-forum.jks`
- `keystore.properties`

Sem esses arquivos, não é possível publicar atualizações para quem já instalou o app: o Android
recusa uma atualização assinada com outra chave. As senhas também são necessárias.

Nunca compartilhe esses arquivos por e-mail, mensagem ou repositório. Os dois já estão no
`.gitignore` (`keystore.properties`, `*.jks`, `*.keystore`). Não remova essas linhas.

---

## Limitações conhecidas

Estas são decisões de arquitetura ou limites atuais do app. Elas não são bugs de uso.

- **Dados do autor copiados nos posts.** Nome, @ e curso de quem publicou ficam gravados em cada
  pergunta e resposta. Quando alguém edita o perfil, os posts antigos continuam com os dados antigos.
- **Feed, busca e categorias usam as 200 perguntas mais recentes.** Perguntas mais antigas não aparecem
  nessas telas.
- **Curtidas órfãs.** Ao excluir uma pergunta, as respostas e o fio saem, mas a subcoleção de curtidas
  (`likes`) de cada post pode ficar com registros órfãos. Não afeta a tela, mas ocupa espaço no banco.
- **Sem limite de taxa no servidor.** Um script ou um usuário mal-intencionado pode gastar a cota diária
  do plano gratuito do Firebase. A mitigação recomendada é o App Check com Play Integrity, descrito no
  guia de configuração. **Ele ainda não está ativado no código do app.**
- **Cache local do Firestore.** O Firestore guarda uma cópia dos dados lidos no aparelho, para uso
  offline. Em aparelho compartilhado, saia da conta ao terminar.
- **Modo demonstração não persiste dados.** Tudo o que for criado nesse modo se perde ao fechar o app.

---

## Versões

| Item | Valor |
|---|---|
| `applicationId` | `br.com.setrem.forum` |
| `minSdk` / `targetSdk` / `compileSdk` | 26 / 37 / 37 |
| Versão do app | 1.0.0 (`versionCode` 1) |
| Gradle | 9.8.1 (pelo wrapper) |
| Android Gradle Plugin | 9.4.1 |
| Kotlin / plugin do Compose | 2.4.21 |
| Compose BOM | 2026.09.00 |
| Firebase BOM | 35.0.1 |

As versões ficam em `build.gradle.kts` (raiz e `app/`) e em `gradle/wrapper/gradle-wrapper.properties`.
