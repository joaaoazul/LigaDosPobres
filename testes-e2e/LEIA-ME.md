# Guiões de fluxo, ponta a ponta

Testes que falam com a aplicação a correr, por HTTP, como um browser fala. O
`mvn test` cobre os serviços; isto cobre o que só aparece com a aplicação de pé:
sessões, autorização entre contas, concorrência e o que sobrevive a um reinício.

Foi assim que apareceram os dois problemas que a V14 e o `styles.css` corrigem.

## Como correr

Com uma base descartável e a aplicação de pé:

```bash
DB_URL=jdbc:postgresql://localhost:5432/qa DB_USER=qa DB_PASSWORD=qa \
  ADMIN_EMAIL=admin@teste.pt ADMIN_PASSWORD=passwordsegura1 mvn spring-boot:run

python3 testes-e2e/e2e.py 5           # o fluxo todo, cinco vezes
python3 testes-e2e/arestas.py 3       # limites, erros e autorização
python3 testes-e2e/dinheiro.py 3      # concorrência sobre dinheiro
python3 testes-e2e/corrida.py 8080 10 # fecho simultâneo da mesma jornada
python3 testes-e2e/varrimento.py 3    # segurança, validação, upload e administração
python3 testes-e2e/classificacao.py 3 # seta, última, zona do jantar, avisos de pagamento
python3 testes-e2e/recuperar.py       # recuperação de password
python3 testes-e2e/correcao.py 3      # correção de jornadas fechadas
QUOTA_LOG=/caminho/app.log python3 testes-e2e/avisos.py 3   # avisos por email
QUOTA_LOG=/caminho/app.log python3 testes-e2e/pagamentos.py 3   # IBAN, MB Way e "já paguei"
python3 testes-e2e/publico.py 3       # link público da classificação
QUOTA_LOG=/caminho/app.log python3 testes-e2e/verificar_email.py 3   # confirmar e mudar o email
node testes-e2e/exportar-png.test.mjs # exportar a classificação em PNG (sem aplicação)
python3 testes-e2e/epocas.py 3   # nova época, histórico, dívida antiga, link público, corrida
python3 testes-e2e/push.py 3   # endpoints das notificações push (precisa de VAPID_* no arranque)
node testes-e2e/abertura.mjs pasta   # abertura e esqueletos, num browser (Edge)
QUOTA_PARAR="..." QUOTA_ARRANCAR="..." node testes-e2e/pwa.mjs email@da.conta pasta   # PWA sem rede (Edge)
```

O `avisos.py` e o `pagamentos.py` precisam de saber onde está o log da aplicação (`QUOTA_LOG`): sem
chave do Resend os emails são escritos lá, e é por aí que o script sabe o que
saiu. Arranca a aplicação com a saída redirigida para um ficheiro.

Todos assumem a aplicação em `localhost:8081` (o `corrida.py` recebe a porta) e
um administrador `admin@teste.pt` / `passwordsegura1`, que é o que o
`ADMIN_EMAIL`/`ADMIN_PASSWORD` cria no primeiro arranque.

**Correm contra uma base descartável, nunca contra produção.** Criam contas,
ligas e dívidas, e não limpam nada — é de propósito: cada corrida usa um sufixo
aleatório e repetir contra a mesma base é precisamente o que apanha os erros de
"segunda vez".

O `recuperar.py` lê o link do log da aplicação (`/tmp/app.log`), que é onde o
`EnviadorParaLog` o escreve quando não há chave de email configurada.

## O que cada um cobre

| Guião | O que exercita |
| --- | --- |
| `e2e.py` | convite de gestor, registo, liga, equipas, convites de treinador (individual, em massa, ligar a conta existente), regra por tabela, jornadas de treino e oficiais, desempate, cobrança de época, pagamentos, desistência, vistas do treinador, autorização entre contas, mudança de password, terminar liga |
| `arestas.py` | liga cheia, pontuações inválidas, convites revogados e expirados, emitir em paralelo, registos recusados, empate na cobrança de época, posição para lá do fim da tabela, administração, recuperação |
| `dinheiro.py` | fechar a mesma jornada em paralelo, pagar o mesmo bloco em paralelo, lançar blocos em paralelo, blocos de várias jornadas |
| `corrida.py` | só a corrida do fecho, muitas vezes, a contar quantas cobranças saíram a dobrar |
| `varrimento.py` | CSRF, JSON mal formado, tipos trocados, limites de texto, unicode e HTML nos nomes, upload de logo (PNG, SVG, ficheiro grande), regra alterada a meio da época, precisão dos cêntimos, administração |
| `recuperar.py` | pedido, link, redefinição, corte das sessões abertas, código de uso único |
| `classificacao.py` | a seta e a coluna "Última" (só jornadas fechadas), a zona do jantar (0, 2 ou 3, recusa o resto, só o gestor), quem disse que pagou (só o gestor vê, sai ao pagar) |
| `publico.py` | o que a página pública NÃO mostra (treinadores, emails, dinheiro, jornada aberta, ids), nome com HTML escapado no título e na pré-visualização, `noindex`, autorização (treinador, outro gestor, sem CSRF), gerar novo mata o antigo na página e na API, códigos inventados, liga terminada, desligar |
| `avisos.py` | avisos desligados por omissão, ligar na liga, o treinador a desligar na conta, autorização (outro gestor, treinador, sem sessão, sem CSRF), lembrete e o travão de um por dia, seis lembretes em paralelo (um só passa, um email só), lembrete sem ninguém a receber não gasta o travão, liga terminada |
| `verificar_email.py` | o link no registo, confirmar sem sessão (código inventado, sem CSRF, duas vezes), reenviar, mudar o email (password errada, email de outra conta, mal escrito), o link antigo deixa de servir, o aviso ao email antigo, o login segue o email novo |
| `epocas.py` | autorização (outro gestor, conta só de treinador, desistente), dois pedidos ao mesmo tempo (um `201`, um `409`), a antiga terminada e ligada à nova, equipas ativas, regra e cobranças copiadas, inscrição não cobrada a pedido, histórico visto das duas, o treinador vê as duas épocas e a dívida antiga, que se paga na época terminada, o link público passa para a nova |
| `push.py` | chave VAPID servida, sessão e CSRF, endereços recusados (http, localhost, IP de metadados, domínio parecido), chave estragada, a mesma subscrição duas vezes, outra conta não desliga o aparelho, o aparelho muda de conta. Precisa da aplicação com `VAPID_PUBLIC`/`VAPID_PRIVATE` |
| `pwa.mjs` | service worker a controlar as páginas, manifest sem erros e app instalável, servidor em baixo: início e dívidas abrem da cópia com a faixa "Sem rede", página nunca vista mostra o `offline.html`, sair apaga os dados guardados. Precisa do Edge e de uma conta com a "Liga do Café" e a equipa "Real Sofá" |
| `pagamentos.py` | IBAN e MB Way normalizados, IBAN com um algarismo trocado, MB Way fixo e nota grande recusados sem apagar nada, autorização (outro gestor, treinador, treinador de outra equipa, dívida inventada, sem CSRF), o aviso de bloco com o IBAN, seis "já paguei" em paralelo (um email só ao gestor), "não recebi" e avisar outra vez, apagar os dados |
| `correcao.py` | corrigir uma jornada antiga e uma já cobrada, acertos na dívida e no pote, empates novos, pedidos mal formados, autorização (outro gestor, treinador, sem sessão, sem CSRF), o treinador a ver o histórico, seis correções em paralelo (só uma passa), liga terminada |
