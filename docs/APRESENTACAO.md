# SETREM Fórum: roteiro de apresentação (5 a 7 minutos)

## 1. O problema (30 s)
Hoje as dúvidas dos alunos ficam espalhadas: grupo de WhatsApp, secretaria, colega de turma. A mesma pergunta sobre rematrícula, AVA ou estágio aparece toda semana, e a resposta não fica guardada para ninguém.

## 2. A proposta (30 s)
Montei um aplicativo Android de perguntas e respostas só para a comunidade da SETREM. O aluno pergunta, os colegas respondem, e quem perguntou marca a resposta que resolveu. A próxima pessoa com a mesma dúvida já encontra a solução pronta.

## 3. Por que se parece com o X (antigo Twitter) (40 s)
Não quis inventar uma interface que o aluno precisasse aprender. Usei os padrões que todo mundo já conhece do X: feed, botão "+" para postar, fio de respostas, curtir, perfil e notificações. Não copiei código, nome nem logo do X, só a forma de navegar. O que o X não tem e o fórum precisava eu acrescentei:
- categorias por curso e por assunto (matrícula, biblioteca, estágio...);
- o selo "Resolvido";
- a aba "Sem resposta", para quem quer ajudar.

## 4. Demonstração (2 a 3 min)
No celular:
1. Tento criar conta com um Gmail e o app recusa: **só entra e-mail @setrem.com.br**, e é preciso confirmar o e-mail.
2. Entro e mostro o feed, as abas e o filtro por categoria.
3. Publico uma pergunta. Alguns segundos depois chega uma resposta e a notificação aparece.
4. Abro o fio e marco a resposta como solução: a pergunta ganha o selo "Resolvido".
5. Mostro o perfil, a busca e o tema escuro.

> Na demonstração o app usa dados de exemplo guardados no próprio celular. Login de teste: qualquer e-mail @setrem.com.br com senha de 8 caracteres ou mais (ex.: teste@setrem.com.br / setrem2026).

## 5. Como foi feito (1 min)
- App nativo em Kotlin com Jetpack Compose; servidor no Firebase (login e banco de dados), no plano gratuito.
- Segurança: as regras do banco só deixam ler e escrever quem tem e-mail da SETREM confirmado, e cada pessoa só altera o que é dela. Escrevi 215 testes automáticos para essas regras, e todos passam.
- Testei o APK final num emulador Android 16, fluxo por fluxo, e corrigi o que apareceu antes de fechar a versão.
- Usei assistência de IA (Claude) no desenvolvimento, na revisão e nos testes.

## 6. Próximos passos e o que preciso (40 s)
- Criar o projeto Firebase institucional para o fórum funcionar online, com todos vendo os mesmos posts. O passo a passo já está pronto.
- Validar com a coordenação a **lista de cursos e categorias** e, com a TI, **quais domínios de e-mail** os alunos usam.
- Definir quem modera as denúncias.

Fecho com uma pergunta: **"Posso seguir com um piloto numa turma?"**
