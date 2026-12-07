# Testes das regras do Firestore (SETREM Fórum)

Testam `../../firestore.rules` no emulador do Firebase, gravando como o app grava
(lotes e transações do SDK web modular, `serverTimestamp()`, `increment()`).
Cobre: domínio/verificação, `users`, `posts`, respostas, likes, solução, notificações,
exclusão, `reports` e a consulta collection group `likes`.

## Rodar (um comando)

```bash
bash tests/firestore-rules/run-tests.sh
```

O script ajusta o ambiente do Windows (JAVA_HOME do Android Studio, pasta temporária
`C:\gtmp` sem acento) e roda `npm test`, que é:

```bash
firebase emulators:exec --only firestore --project demo-setrem "vitest run"
```

Em outro ambiente (Linux/macOS, ou Windows sem acento no usuário) basta ter JDK 11+ no PATH,
`npm install` e `npm test` nesta pasta. Projeto `demo-*`: não precisa de login no Firebase.
O aviso "Did not find a Cloud Firestore rules file" do emulador é esperado: o teste carrega
`firestore.rules` por conta própria.

## Notas

- `RULES_FILE=<caminho> npm test` testa uma cópia alterada das regras (teste de mutação).
- Testes `it.fails` documentam defeitos conhecidos das regras (ver comentários `DEFEITO CONHECIDO`
  no arquivo de teste). Quando a regra for corrigida eles passam a falhar: troque `it.fails` por `it`.
- Se o emulador reclamar do cache em `~/.cache/firebase`, defina `XDG_CACHE_HOME` para uma pasta sem acento.
