# Configurar o Firebase

Este guia liga o SETREM Fórum a um projeto Firebase próprio. Depois de seguir os passos, o app
deixa o modo demonstração e passa a usar login real e banco de dados na nuvem.

Você vai precisar de:

- Uma conta Google (pode ser a institucional)
- O navegador (Chrome, Edge ou Firefox)
- O projeto do SETREM Fórum no seu computador (`C:\teste vsc\forum-setrem`)
- Para a publicação pela linha de comando (Etapa 6, caminho principal): Node.js instalado (versão LTS, de [nodejs.org](https://nodejs.org))

> Os nomes dos menus do console do Firebase mudam de vez em quando. Se algum botão tiver outro
> nome, procure pela palavra-chave do passo.

---

## Etapa 1: criar o projeto no Firebase

1. Acesse [console.firebase.google.com](https://console.firebase.google.com) e entre com a sua conta Google.
2. Clique em **Criar um projeto** (ou **Adicionar projeto**).
3. Dê um nome ao projeto, por exemplo `setrem-forum`. Clique em **Continuar**.
4. A tela pergunta sobre o **Google Analytics**. Ele não é necessário para o app. Você pode desativar a opção.
5. Clique em **Criar projeto** e espere terminar. Depois, clique em **Continuar**.

O projeto começa no **plano Spark**, que é gratuito. Não faça upgrade para o plano Blaze
(pago) sem necessidade. Veja os limites gratuitos na [Etapa 10](#etapa-10-limites-do-plano-gratuito).

---

## Etapa 2: registrar o app Android

1. Na tela inicial do projeto, clique no ícone **Android** (um robô verde). Se não aparecer,
   clique em **Adicionar app** e escolha Android.
2. Preencha os campos:
   - **Nome do pacote Android**: `br.com.setrem.forum` (exatamente assim, em minúsculas)
   - **Apelido do app** (opcional): `SETREM Fórum`
   - **Certificado de depuração SHA-1** (opcional): **deixe em branco**. Para login com e-mail e senha, ele não é necessário.
3. Clique em **Registrar app**.
4. Clique em **Fazer download do google-services.json**. O arquivo será baixado para a sua pasta de downloads.
5. Mova o arquivo para a pasta `app` do projeto, de forma que o caminho final fique assim:

   ```
   C:\teste vsc\forum-setrem\app\google-services.json
   ```

6. Nas etapas seguintes do console, que pedem para adicionar o SDK e editar arquivos Gradle,
   **não faça nada**. O projeto já tem essa configuração. Clique em **Próximo** até **Continuar no console**.

> **Atenção:** o arquivo `google-services.json` não deve ir para repositórios públicos
> (GitHub, por exemplo). O `.gitignore` do projeto já o exclui. Não remova essa linha.

---

## Etapa 3: ativar o login com e-mail e senha

1. No menu lateral, clique em **Build** (ou **Criação**) e depois em **Authentication** (ou **Autenticação**).
2. Clique em **Vamos começar** (ou **Get started**).
3. Na aba **Sign-in method** (ou **Método de login**), clique em **E-mail/senha** (ou **Email/Password**).
4. Ative a **primeira** opção, **E-mail/senha**. A segunda opção, **Link de e-mail**, não é usada pelo app e pode ficar desativada.
5. Clique em **Salvar**.

### Proteções recomendadas

Ainda em **Authentication**, abra a aba **Configurações** (ou **Settings**):

1. **Proteção contra enumeração de e-mail** (ou **Email enumeration protection**): ative.
   Sem essa proteção, quem tentar cadastrar um e-mail pode descobrir se ele já tem conta.
2. **Política de senha** (ou **Password policy**): defina o **mínimo de 8 caracteres**. O app já
   exige esse mínimo, mas o console reforça a regra.

---

## Etapa 4: personalizar o e-mail de verificação (recomendado)

O Firebase envia um e-mail para o aluno confirmar o endereço. O texto padrão vem em inglês, e o
app depende desse e-mail para liberar o fórum. Recomendamos traduzir e acrescentar um aviso, porque
alguém pode cadastrar o e-mail de outra pessoa por engano ou de propósito.

1. Em **Authentication**, abra a aba **Modelos** (ou **Templates**).
2. Clique em **Verificação de endereço de e-mail** (ou **Email address verification**).
3. Procure o seletor de idioma na página de modelos e escolha **Português (Brasil)**.
4. Edite o **Nome do remetente**, o **Assunto** e o texto da mensagem. Mantenha o link de ação
   (o Firebase já traz o link no modelo). Sem ele, o aluno não consegue confirmar o e-mail.
5. Inclua no corpo da mensagem esta frase, em destaque:

   > Se você NÃO criou uma conta no SETREM Fórum, não clique neste link. Ignore este e-mail.

6. Clique em **Salvar**.

---

## Etapa 5: criar o banco de dados Firestore

1. No menu lateral, clique em **Build** e depois em **Firestore Database**.
2. Clique em **Criar banco de dados**.
3. Em **Localização**, escolha **southamerica-east1 (São Paulo)**.
   **Atenção:** a localização não pode ser mudada depois de criada. Confira antes de confirmar.
4. Escolha o modo **Produção** (ou **Production mode**). Ele bloqueia leituras e gravações por padrão,
   e as regras do projeto liberam apenas o que o app precisa.
5. Clique em **Criar**.

---

## Etapa 6: publicar regras e índices

As regras ficam em `firestore.rules` e os índices em `firestore.indexes.json`, ambos na raiz do
projeto. **Use a Opção A.** Ela publica regras e índices de uma vez, sem risco de esquecer algum.

### Opção A (recomendada): pela Firebase CLI

1. Instale a ferramenta. No PowerShell:

   ```powershell
   npm install -g firebase-tools
   ```

2. Entre na sua conta Google. O comando abre o navegador para você autorizar o acesso:

   ```powershell
   firebase login
   ```

3. Entre na pasta do projeto e associe o projeto Firebase criado na Etapa 1:

   ```powershell
   cd "C:\teste vsc\forum-setrem"
   firebase use --add
   ```

   Escolha o projeto na lista (por exemplo, `setrem-forum`). Quando pedir um apelido (alias), digite `default`.

4. Publique as regras e os índices definidos em `firebase.json`:

   ```powershell
   firebase deploy --only firestore
   ```

   Ao final, a CLI mostra a mensagem de sucesso. Para atualizar no futuro, rode o mesmo comando de novo.

O comando publica:

- as regras de `firestore.rules`;
- os três índices compostos de `firestore.indexes.json` (listados abaixo);
- a exceção de índice de campo `uid` no grupo de coleções `likes`, necessária para o app saber quais
  posts você marcou como "Útil".

### Opção B: pelo console (só se a CLI não funcionar)

1. No Firestore Database, abra a aba **Regras** (ou **Rules**), apague todo o conteúdo do editor,
   cole o conteúdo de `firestore.rules` e clique em **Publicar** (ou **Publish**).
2. Crie os **três índices compostos** em **Firestore Database > Índices > Índices compostos** (ou
   **Composite**), no escopo **Coleção** (ou **Collection**):

   | Coleção | Campo 1 | Campo 2 |
   |---|---|---|
   | `posts` | `parentId` (Crescente) | `createdAt` (Decrescente) |
   | `posts` | `authorId` (Crescente) | `createdAt` (Decrescente) |
   | `posts` | `rootId` (Crescente) | `createdAt` (Crescente) |

3. Crie a **exceção de índice de campo único** para o campo `uid` da coleção `likes`. Na aba
   **Índices de campo único** (ou **Single field**), adicione uma exceção para a coleção `likes` e o
   campo `uid`, e ative o índice com escopo de **Grupo de coleções** (ou **Collection group**), crescente.

> **Sem os índices, o feed fica vazio.** As abas Recentes e Sem resposta, a busca, as respostas de um
> fio e a lista de "Útil" dependem deles. Se o app mostrar tela vazia onde deveria haver perguntas,
> confira os índices primeiro.

### Como saber se falta um índice

Se o logcat do Android Studio mostrar uma mensagem como "The query requires an index", ela traz um
link. Abra o link no navegador, com a conta do projeto, e clique em **Criar índice**. Esse link cria
apenas o índice que faltou. Prefira a Opção A para não depender disso.

Os índices podem levar alguns minutos para ficar prontos. Acompanhe o estado em
**Firestore Database > Índices**: o status deve virar **Ativado** (ou **Enabled**).

---

## Etapa 7: recompilar o APK

Depois de colocar o `google-services.json` na pasta `app`, gere o APK de novo. Pelo PowerShell,
na pasta do projeto:

```powershell
# APK de debug, para testes
.\build-apk.ps1 -Debug

# APK de release, para distribuir (exige keystore.properties, ver o README)
.\build-apk.ps1
```

O APK sai em `dist\SETREM-Forum-debug.apk` ou `dist\SETREM-Forum-release.apk`.

Para confirmar que o modo Firebase está ativo, abra o app. A faixa **"Modo demonstração"** não deve aparecer.

Para instalar, copie o APK para o celular e abra o arquivo. Consulte o
[manual do usuário](MANUAL_DO_USUARIO.md) para o passo de permitir a instalação.

### Teste rápido

1. Crie uma conta com um e-mail `@setrem.com.br`. Outros domínios são recusados.
2. Abra a caixa de entrada e a pasta de spam, e clique no link de verificação.
3. Volte ao app e toque em **Já confirmei**.
4. Faça uma pergunta e confira se ela aparece no feed.
5. Com outra conta, toque em **Útil** em uma pergunta e confira se o contador aumenta. Se o botão
   não responder ou o feed não carregar, confira os índices da Etapa 6.

---

## Etapa 8: App Check (recomendado antes de divulgar)

Sem o App Check, qualquer script pode consumir a cota diária do plano gratuito, mesmo sem usar o app.
O App Check pede ao Firebase uma prova de que a requisição vem do app verdadeiro, usando o
**Play Integrity** no Android.

> **Estado atual:** o código do app **ainda não inicializa o App Check**. Ativar esta etapa exige
> uma atualização do código antes de qualquer enforcement. Não ative o enforcement antes disso,
> ou o app para de funcionar para quem já tem a versão atual.

Quando o código estiver pronto:

1. Em **Build > App Check**, registre o app Android e escolha **Play Integrity**.
2. Em **Configurações do projeto > Seus apps > Android**, adicione a **impressão digital SHA-256** do
   certificado de release (veja o comando abaixo). Adicione também a SHA-1, se o console pedir.
3. Gere o APK de release assinado com essa chave e instale-o em um celular de teste.
4. Só depois que todos os usuários estiverem na versão nova, ative o **enforcement** para o
   Firestore, na própria tela do App Check.

### Como obter as impressões digitais da chave de release

No PowerShell, na pasta do projeto. Use a senha da chave quando o comando pedir:

```powershell
# SHA-256 (mostrado na saída)
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -list -keystore keystore\setrem-forum.jks -alias setrem-forum

# SHA-1 (exporta o certificado e calcula o hash)
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -exportcert -alias setrem-forum -keystore keystore\setrem-forum.jks -file "$env:USERPROFILE\setrem-release.der"
certutil -hashfile "$env:USERPROFILE\setrem-release.der" SHA1
Remove-Item "$env:USERPROFILE\setrem-release.der"
```

O comando `keytool -list -v` (com `-v`) falha neste JDK do Android Studio. Use o comando sem `-v`,
como acima.

---

## Etapa 9: moderação e contas

### Denúncias

As denúncias ficam na coleção `reports` do Firestore. Cada denúncia tem os campos `postId`
(o post denunciado), `reporterId` (quem denunciou), `reason` (motivo) e `createdAt` (data).

Para analisar e remover um post:

1. Em **Firestore Database**, abra a coleção **reports** e leia a denúncia. Anote o `postId`.
2. Abra a coleção **posts** e encontre o documento com esse id.
3. Clique no documento e depois em **Excluir** (ou o ícone de lixeira). Confirme.
4. Se o post for uma **pergunta**, também apague as respostas dela. Na coleção **posts**, use
   **Adicionar filtro** com o campo `rootId` igual ao id da pergunta, e apague cada resposta.
   A exclusão pelo console não remove as respostas automaticamente.
5. Depois de resolver, apague a denúncia na coleção **reports**, se não for mais necessária.

> Excluir pelo console é uma ação definitiva. Confira o conteúdo antes de apagar.

### Contas de quem saiu da instituição

Quem deixa a SETREM continua com a conta ativa, porque o Firebase não sabe que a pessoa saiu.
Para bloquear o acesso:

1. Em **Authentication**, abra a aba **Usuários** (ou **Users**).
2. Encontre o e-mail, clique no menu **⋮** da linha e escolha **Desativar usuário** (ou **Disable user**).

Uma conta desativada não entra mais no app. Para reativar, use a mesma opção.

### Perfil público

O perfil público de cada pessoa **não guarda o e-mail**. O @ é derivado do e-mail no cadastro e
não muda depois. O e-mail fica só na conta do Authentication.

---

## Etapa 10: limites do plano gratuito

O plano Spark tem cotas. Os valores abaixo estão na documentação oficial do Cloud Firestore
(verifique a página de cotas se for planejar um uso maior):

| Recurso | Limite diário ou mensal |
|---|---|
| Dados armazenados | 1 GiB |
| Leituras de documentos | 50.000 por dia |
| Gravações de documentos | 20.000 por dia |
| Exclusões de documentos | 20.000 por dia |
| Tráfego de saída (download) | 10 GiB por mês |

As cotas diárias são renovadas à meia-noite do horário do Pacífico, por volta de 4h ou 5h da
manhã no horário de Brasília. Quando uma cota acaba, o Firestore recusa operações até a renovação.
No plano gratuito, o Firebase não cobra por uso extra.

O Firestore não tem limite de taxa por usuário. Por isso, o App Check (Etapa 8) é a principal
proteção contra uso abusivo.

Para um campus com muitos alunos, acompanhe o consumo em **Uso e faturamento** (ou **Usage and billing**)
no console.

---

## Avisos de segurança

- **Não publique** `app/google-services.json`, `keystore.properties`, nem arquivos `.jks` ou `.keystore`
  em repositórios públicos. O `.gitignore` do projeto já os exclui. Não remova essas linhas.
- **Faça backup** da pasta `keystore\setrem-forum.jks` e do arquivo `keystore.properties`, fora do
  computador de trabalho. Sem eles, não é possível publicar atualizações para quem já instalou o app.
  Guarde também as senhas em um gerenciador de senhas.
- Não compartilhe as credenciais do console do Firebase. Dê acesso a outras pessoas pelo menu
  **Configurações do projeto > Usuários e permissões**.
- As regras do Firestore protegem os dados. Revise o `firestore.rules` antes de cada publicação.
