# Referência da API

Todos os caminhos são relativos à raiz da aplicação. Os corpos são JSON, em
UTF-8. Para o contexto de como as coisas funcionam, ver
[DESENVOLVIMENTO.md](DESENVOLVIMENTO.md).

---

## Autenticação

A autenticação é **por sessão**, com cookie, não por token. O fluxo de um
cliente é:

1. Fazer um `GET` a qualquer página (por exemplo `/login.html`) para receber o
   cookie `XSRF-TOKEN`.
2. `POST /api/auth/login`, que devolve o cookie de sessão `JSESSIONID`.
3. Enviar os dois cookies em todos os pedidos seguintes.

### CSRF

Todos os pedidos que **não** sejam `GET` têm de levar o valor do cookie
`XSRF-TOKEN` no cabeçalho `X-XSRF-TOKEN`. Sem ele a resposta é `403` com a
mensagem "Pedido rejeitado por falta de token de segurança".

```bash
curl -s -c cookies -o /dev/null http://localhost:8080/login.html
TOKEN=$(grep XSRF-TOKEN cookies | awk '{print $NF}')

curl -b cookies -c cookies \
     -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $TOKEN" \
     -X POST http://localhost:8080/api/auth/login \
     -d '{"email":"gestor@exemplo.pt","password":"apasswordtoda"}'
```

### Quem pode o quê

| Caminho | Requisito |
|---|---|
| `/api/auth/login`, `/registo`, `/registo-treinador`, `/estado` | público |
| `/api/auth/recuperar`, `/api/auth/recuperar/confirmar` | público |
| `/api/auth/email/confirmar` | público |
| `/actuator/health` | público |
| `/api/admin/**` | papel `ADMIN` |
| `POST /api/ligas` | permissão `PODE_CRIAR_LIGAS` |
| tudo o resto | sessão iniciada |

Além disto, quase tudo é isolado pelo dono: uma liga que não seja tua responde
`404`, não `403`, para não confirmar que existe.

---

## Erros

Todos os erros têm o mesmo formato:

```json
{ "status": 409, "mensagem": "Já existe uma equipa com este nome nesta liga." }
```

| Estado | Quando |
|---|---|
| `400` | dados inválidos, campo em falta, JSON ilegível, id mal formado |
| `401` | sem sessão, credenciais erradas, ou conta desactivada a meio da sessão |
| `403` | sem permissão, convite inválido, ou falta o token CSRF |
| `404` | não existe, ou não é teu |
| `409` | regra de negócio violada, ou duas alterações em simultâneo |
| `413` | imagem acima do limite |
| `500` | erro inesperado (a mensagem interna nunca é exposta) |

A distinção que interessa: **`400` é o pedido estar mal formado, `409` é o
pedido estar bem formado mas não poder ser feito agora** (fechar uma jornada já
fechada, inscrever uma equipa com nome repetido, desempatar uma jornada que não
está em desempate).

---

## Autenticação e conta

### `POST /api/auth/login`
Público.
```json
{ "email": "gestor@exemplo.pt", "password": "apasswordtoda" }
```
`200` devolve `GestorDto`. `401` se as credenciais não servirem ou a conta
estiver desactivada (a mensagem é a mesma nos dois casos, de propósito).

### `POST /api/auth/registo`
Público. Cria conta de gestor a partir de um convite de administrador e inicia
sessão logo a seguir.
```json
{ "codigo": "...", "nome": "João", "email": "joao@exemplo.pt", "password": "apasswordtoda" }
```
`201` devolve `GestorDto`. Password com 10 caracteres no mínimo.

### `POST /api/auth/registo-treinador`
Público. Igual ao anterior, mas a partir de um convite de treinador. A conta
criada fica com `podeCriarLigas: false`. É o que a página `convite.html` chama
quando quem abre o link ainda não tem conta nenhuma.

### `POST /api/auth/treinador/ligar`
Liga um convite de treinador à conta com sessão aberta, sem criar conta nova.
```json
{ "codigo": "..." }
```
`204`. Dá `409` se aquele lugar já tiver conta. É o que a página `convite.html`
chama quando quem abre o link já tem sessão — a mesma conta passa a ver mais uma
equipa, sem um segundo login.

### `GET /api/auth/estado`
Devolve o `GestorDto` de quem tem sessão, ou `401`. É por aqui que o frontend
decide se mostra a aplicação ou a página de entrada. O campo `emailVerificado`
diz se a conta já confirmou o email (ver a seguir).

### Confirmação do email

Depois do registo sai um email com um link para `/verificar-email.html?codigo=...`.
A conta entra e usa tudo sem confirmar; o que muda é que **os avisos de dívida
por email só saem para emails confirmados**, para uma gralha no registo não os
mandar para um desconhecido. O código vale três dias e na base de dados fica
só o SHA-256 dele, com o email para onde foi.

Já nascem confirmadas: as contas que existiam antes da V27, o administrador
criado pelo `ADMIN_EMAIL`, e o treinador que se regista com o mesmo email para
onde o gestor mandou o convite.

#### `POST /api/auth/email/confirmar`
Público: o link abre muitas vezes no telemóvel, sem sessão.
```json
{ "codigo": "o-codigo-do-link" }
```
`204`. Abrir o mesmo link outra vez também dá `204`. `400` se o código for
inventado, expirado, ou de um email que a conta já não tem.

#### `POST /api/auth/email/reenviar`
Manda outro link. Devolve `{ "resultado": "..." }`: `ENVIADO`, `FALHOU`,
`JA_CONFIRMADO` ou `LIMITE_ATINGIDO` (três links enviados por conta por hora;
os que falharam não contam).

#### `POST /api/auth/email`
Muda o email da própria conta e manda o link para o novo.
```json
{ "email": "novo@exemplo.pt", "password": "apasswordtoda" }
```
Devolve o mesmo `{ "resultado": "..." }`. `400` com a password errada, um email
mal escrito ou o mesmo que já tem; `409` se outra conta já o usar. O email novo
fica por confirmar, e se o antigo estava confirmado recebe um aviso da mudança.
O login passa a ser com o email novo.

### `GET /api/auth/avisos` e `PUT /api/auth/avisos`
```json
{ "recebeAvisos": true }
```
Se a conta recebe os avisos por email das ligas (como treinador: blocos e
lembretes; como gestor: "diz que pagou"). Vale para todas as ligas e só a
própria conta o muda. Fica em `/api/auth` para funcionar também com a licença
de gestor expirada: desligar emails não pode depender de pagar.

### `POST /api/auth/password`
```json
{ "atual": "apasswordantiga", "nova": "apasswordnova" }
```
`204`. **A sessão é invalidada a seguir**, de propósito: quem mudou volta a
entrar, e qualquer sessão aberta noutro sítio deixa de servir.

### `POST /api/auth/recuperar`
```json
{ "email": "joao@exemplo.pt" }
```
`204` **sempre**, exista a conta ou não. É deliberado: se distinguisse os dois
casos, este endereço passava a ser uma forma de descobrir quem tem conta na
aplicação, sem sequer precisar de tentar uma password. Um email mal formado
também dá `204`.

Envia uma mensagem com um link para `/nova-password.html?codigo=...`. O código
tem 24 bytes aleatórios, vale uma hora e serve uma vez. Na base de dados fica só
o SHA-256 dele.

Limite de **três pedidos por conta por hora**. Acima disso continua a responder
`204`, mas não envia nada.

### `POST /api/auth/recuperar/confirmar`
```json
{ "codigo": "o-codigo-do-link", "password": "apasswordnova" }
```
`204`. `400` se o código for inventado, já usado ou expirado (a mensagem é a
mesma nos três casos), e `400` se a password tiver menos de 10 caracteres. Uma
password recusada **não gasta o código**: o link continua a servir.

Não abre sessão: quem chega aqui não tinha nenhuma. Corta **todas as sessões
abertas** dessa conta, incluindo as de outros dispositivos.

### `POST /api/auth/logout`
`204`.

---

## Ligas

### `GET /api/ligas`
Lista as ligas de quem tem sessão, por nome. Devolve `LigaDto[]`.

### `POST /api/ligas`
Requer `PODE_CRIAR_LIGAS`.
```json
{ "nome": "Liga dos Pobres 25/26", "maxEquipas": 20 }
```
`201` devolve `LigaDto`. `maxEquipas` entre 1 e 45.

### `GET /api/ligas/{ligaId}`
O detalhe completo: liga, equipas, jornadas, classificação e pote. É o pedido
que o frontend faz sempre que a liga muda.

```json
{
  "liga": { "id": "...", "nome": "...", "estado": "ATIVA", "maxEquipas": 20,
            "totalEquipas": 8, "equipasAtivas": 7, "totalJornadas": 5,
            "temLogo": true, "zonaJantar": 3 },
  "equipas": [ { "id": "...", "nome": "...", "treinador": "...", "estado": "ATIVA",
                 "treinadorEmail": "joao@exemplo.pt",
                 "treinadorTemConta": false, "conviteEstado": "PENDENTE",
                 "conviteId": "...", "conviteExpiraEm": "2026-10-06T22:54:11Z" } ],
  "jornadas": [ { "id": "...", "numero": 1, "estado": "FECHADA", "tipo": "TREINO",
                  "treino": true,
                  "resultados": [ { "id": "...", "equipaId": "...", "equipa": "...",
                                    "pontuacao": 5, "posicao": 1 } ] } ],
  "classificacao": [ { "posicao": 1, "equipaId": "...", "equipa": "...",
                       "treinador": "...", "estado": "ATIVA", "pontos": 26,
                       "ultima": 9, "variacao": 2 } ],
  "pote": { "total": 45.00, "pago": 15.00, "porPagar": 30.00 },
  "codigoPublico": "...",
  "pagamentosAvisados": [ { "equipaId": "...", "equipa": "...", "valor": 14.00,
                            "desde": "2026-12-08T12:56:01Z" } ]
}
```

Na classificação, `ultima` são os pontos da equipa na última jornada fechada
que conta para a tabela, e `variacao` quantos lugares ganhou (positivo) ou
perdeu (negativo) com ela, comparando as classificações só de jornadas
fechadas antes e depois dessa jornada: a jornada aberta não mexe nela. Ambos a
`null` sem jornada fechada; `variacao` também a `null` na primeira jornada e
nas equipas desistentes. Vêm iguais em `/api/minhas-ligas/{ligaId}`.

`pagamentosAvisados` são as equipas que carregaram em "Já paguei" e que o
gestor ainda não confirmou nem recusou: a soma dos blocos avisados e o aviso
mais antigo, do mais antigo para o mais recente. Só para o gestor; na vista do
treinador vem `[]`.

`liga.zonaJantar` é quantas equipas ficam por baixo da barra "Estes pagam o
jantar todo" (0, 2 ou 3; 3 por omissão). Só desenho da tabela.

As jornadas vêm por ordem cronológica real: todas as de treino antes das
oficiais.

Os campos de conta em cada equipa dizem em que pé está o treinador:
`conviteEstado` é `LIGADA` (já tem conta), `PENDENTE` (convite por usar, e então
`conviteId` e `conviteExpiraEm` vêm preenchidos) ou `SEM_CONVITE`. **O código e
o link do convite nunca vêm aqui** — são credenciais, e saem só na resposta ao
pedido que os emite. Na vista do treinador (`/api/minhas-ligas/{ligaId}`) vêm
todos a `null`, o `treinadorEmail` incluído.

### `GET /api/ligas/{ligaId}/classificacao`
Só a classificação, em `ClassificacaoDto[]`. Empates de pontos são ordenados por
nome.

### `GET /api/ligas/{ligaId}/equipas/{equipaId}/epoca`
A época de uma equipa, uma entrada por jornada fechada, por ordem cronológica
(a página de estatísticas):
```json
[ { "jornadaId": "...", "numero": 3, "treino": false, "contaParaATabela": true,
    "pontos": 52, "mediaDaLiga": 56.2, "lugar": 5, "equipasNaJornada": 10,
    "geral": 8 } ]
```
`pontos` e `lugar` vêm a `null` se a equipa não jogou essa jornada. `geral` é o
lugar na classificação só de jornadas fechadas, depois desta. Os treinos entram
mesmo quando não contam para a tabela (`contaParaATabela: false`); a geral fica
como estava. `404` se a equipa não for da liga.

O mesmo em `GET /api/minhas-ligas/{ligaId}/equipas/{equipaId}/epoca`, para quem
treina na liga: de qualquer equipa dela, porque são só pontos e lugares.

### `GET /api/ligas/{ligaId}/rivalidade?a={equipaId}&b={equipaId}`
Frente a frente entre duas equipas da liga: em cada jornada fechada que conta
para a tabela e em que jogaram as duas, ganha o duelo quem fez mais pontos.
```json
{ "equipaA": "Bairro FC", "equipaB": "Real Sofá", "jornadas": 5,
  "vitoriasA": 5, "vitoriasB": 0, "empates": 0, "pontosA": 30, "pontosB": 25,
  "maiorVitoriaA": { "jornada": "T1", "diferenca": 1 }, "maiorVitoriaB": null,
  "serie": { "quem": "A", "jornadas": 5 },
  "duelos": [{ "jornada": "T1", "pontosA": 6, "pontosB": 5, "vencedor": "A" }] }
```
`vencedor` é `A`, `B` ou `E` (empate); `serie` é nula sem duelos ou se o último
foi empate. `400` com a mesma equipa dos dois lados ou sem uma delas, `404` se
uma não for da liga. Nada se guarda. O mesmo em
`GET /api/minhas-ligas/{ligaId}/rivalidade` para quem treina na liga.

### `GET /api/ligas/{ligaId}/equipas/{equipaId}/medalhas`
As nove medalhas da equipa nesta época, conquistadas ou não:
```json
[{ "codigo": "recorde", "nome": "Recorde da época",
   "descricao": "A maior pontuação numa jornada, entre todas as equipas.",
   "conquistada": true, "daVergonha": false, "detalhe": "30 pontos na T4" }]
```
Códigos: `vencedor`, `serie` (3 seguidas em 1.º), `podio` (5 seguidas no top 3),
`regular` (5 seguidas acima da média), `recorde`, `lider` (1.º na geral),
`foguete` (subir 3 lugares na geral de uma vez), `fuga` (sair da zona do
jantar), `colher` (último numa jornada, `daVergonha`). Calculadas a partir das
jornadas fechadas que contam para a tabela; nada fica guardado. Nenhuma fala de
dinheiro. `detalhe` é nulo nas por conquistar. O mesmo em
`GET /api/minhas-ligas/{ligaId}/equipas/{equipaId}/medalhas`.

### `POST /api/ligas/{ligaId}/terminar`
Fecha a liga. Sem corpo. `409` se já estivesse terminada. Não tem volta.

### `POST /api/ligas/{ligaId}/nova-epoca`
```json
{ "nome": "Liga do Café 2027", "equipas": ["<equipaId>", "..."], "cobrarInscricao": true }
```
Termina esta liga (se ainda estava ativa) e cria a época seguinte, `201` com o
`LigaDto` da nova. Tudo opcional: sem `nome` fica o mesmo, sem `equipas`
continuam todas as ativas, sem `cobrarInscricao` cobra. Copia as equipas (com
treinador, email e conta), a regra com as cobranças de época por fazer, os
dados de pagamento, as definições, o logo e o código do link público (que sai
da antiga). As dívidas ficam na antiga. Pede `PODE_CRIAR_LIGAS`, como criar
uma liga. `400` se uma equipa não for ativa desta liga; `409` se esta liga já
tiver época seguinte (dois pedidos ao mesmo tempo: um passa, o outro leva
`409`).

O `LigaDto` tem `ligaAnteriorId`, `ligaSeguinteId` (uma liga com seguinte está
arquivada), `criadaEm` e `terminadaEm` (nulos nas ligas anteriores à V29).

### `GET /api/ligas/{ligaId}/epocas`
Todas as épocas da liga, da mais recente para a primeira:
```json
[{ "ligaId": "...", "nome": "Liga do Café", "numero": 1, "estado": "DESATIVADA", "atual": false,
   "criadaEm": null, "terminadaEm": "2026-12-08T17:00:00Z", "jornadas": 12, "equipas": 8,
   "primeiro": "Bairro FC", "ultimo": "Real Sofá", "porReceber": 4.50 }]
```
`atual` é a que não tem seguinte. `primeiro` e `ultimo` são nulos sem jornadas.

### `POST /api/ligas/{ligaId}/link-publico` e `DELETE`
`POST` gera um código novo, que mata o anterior: `{ "codigo": "..." }`. O link
a partilhar é `/l/{codigo}`. `DELETE` desliga-o (`204`). O código atual vem em
`codigoPublico` no detalhe da liga, só para o gestor.

### Página pública da classificação (sem sessão)
- `GET /l/{codigo}`: a página, com título e pré-visualização para quem partilha
  o link, `X-Robots-Tag: noindex` e sem cache.
- `GET /api/publico/ligas/{codigo}`: `{ "nome", "terminada", "temLogo",
  "zonaJantar", "classificacao": [ { "posicao", "equipa", "pontos", "desistente",
  "ultima", "variacao" } ],
  "jornadas": [ { "numero", "treino", "corrigida", "resultados": [ { "posicao",
  "equipa", "pontuacao" } ] } ] }`. `zonaJantar`, `ultima` e `variacao` são os
  mesmos do gestor (a barra do jantar e a seta); aqui tudo vem só de jornadas
  fechadas.
- `GET /api/publico/ligas/{codigo}/logo`.
- `GET /api/publico/ligas/{codigo}/rivalidade?a={nome}&b={nome}`: o frente a
  frente, com as equipas pelo nome (sem distinguir maiúsculas), porque a página
  pública não mostra identificadores.

Só a classificação das jornadas fechadas e os seus resultados: nada de
treinadores, emails, dinheiro, ids ou da jornada aberta. Um código que não
existe, ou com tamanho e caracteres fora do formato, dá `404`.

### Logo

`POST /api/ligas/{ligaId}/logo` recebe `multipart/form-data` com o campo
`ficheiro`. Máximo 1 MB. O formato é decidido pelos primeiros bytes do
ficheiro, não pelo `Content-Type`: PNG, JPEG ou WEBP. `413` se for grande de
mais, `400` se não for imagem reconhecida, `409` se a liga estiver terminada.

`GET` devolve os bytes com o `Content-Type` correcto. `DELETE` remove.

---

## Equipas

### `POST /api/ligas/{ligaId}/equipas`
```json
{ "nome": "Bairro FC", "treinador": "João Azul",
  "treinadorEmail": "joao@exemplo.pt" }
```
`treinadorEmail` é opcional (`null` ou vazio para não guardar nenhum) e é
validado como qualquer email da aplicação — `400` se não for. `201` devolve
`EquipaDto`. Cria também o `Treinador` — o lugar de treinador desta equipa, sem
conta e de mais nenhuma equipa.

Se a liga tiver regra com valor de inscrição, **a inscrição é cobrada aqui**.

`409` se a liga estiver terminada, cheia, ou já tiver uma equipa com esse nome
(a comparação ignora maiúsculas).

### `POST /api/ligas/{ligaId}/equipas/{equipaId}/desistencia`
Marca a equipa como desistente. Sem corpo. Deixa de contar para jornadas
seguintes, mas **a dívida dela mantém-se**. `409` se já não estivesse activa.

### Treinador de uma equipa

`PATCH /api/ligas/{ligaId}/equipas/{equipaId}/treinador`
```json
{ "nome": "João Azul", "email": "joao@exemplo.pt" }
```
Muda o rótulo que o gestor deu ao lugar de treinador e o email para onde vai o
convite. Não mexe na conta ligada nem no nome de quem a tem — o email do lugar e
o email da conta são coisas diferentes. `email` vazio apaga o que lá estivesse.
`200` devolve `EquipaDto`.

`DELETE .../equipas/{equipaId}/treinador/conta` desliga a conta do lugar — o
treinador saiu e quem entrar a seguir não herda o acesso. A dívida não vai
atrás: é da equipa. `409` se não houver conta ligada.

### Convites de treinador

O convite é a um **lugar** — "treinas a equipa X da liga Y" — e não a uma pessoa
em abstracto. Quem o aceita pode criar conta de raiz ou ligá-lo à que já tem.

`POST /api/ligas/{ligaId}/equipas/{equipaId}/convites-treinador`
```json
{ "diasValidade": 30 }
```
`diasValidade` a `null` usa a validade por omissão (30 dias); não há forma de
pedir um convite sem prazo. **É idempotente**: se já houver um convite por usar
para aquela equipa, é esse que volta, com `200` em vez de `201`. Para invalidar
o que já foi dado, revoga-se e emite-se outro.

A resposta traz o `codigo` e o `link` — o endereço da página de aceitação, que é
o que se entrega ao treinador — ambos só preenchidos enquanto o convite estiver
por usar. `409` se aquele lugar já tiver conta ligada.

**Se o lugar tiver email, o convite é enviado para lá** e o campo `envio` diz o
que aconteceu:

| `envio` | O que quer dizer |
| --- | --- |
| `ENVIADO` | saiu; `enviadoPara` diz para onde |
| `SEM_EMAIL` | o lugar não tem email — entrega-se o link à mão |
| `LIMITE_ATINGIDO` | já foram três envios, ou o último foi há menos de 10 minutos |
| `FALHOU` | havia email e tentou-se, mas não saiu (sem `EMAIL_CHAVE`, é sempre este) |

O `link` vem em todos os casos: um envio que não saiu não pode deixar o gestor
sem maneira de convidar. Falhar a enviar nunca desfaz o convite.

`DELETE .../convites-treinador/{conviteId}` revoga um convite por usar. A
autorização é pela equipa e não por quem o emitiu: uma liga pode ter mudado de
gestor entretanto.

### `POST /api/ligas/{ligaId}/convites-treinador`
Convida de uma vez os treinadores em falta da liga: emite (ou reaproveita) o
convite de cada equipa **activa** cujo treinador ainda não tenha conta, e tenta
enviá-lo a quem tiver email. Sem corpo.

```json
{ "equipas": [ { "equipa": "Bairro FC", "treinador": "João Azul",
                 "estado": "ENVIADO", "link": "https://.../convite.html?c=..." } ],
  "convidadas": 7, "enviadas": 5 }
```

`estado` é um dos quatro fins de uma tentativa de entrega (`ENVIADO`,
`SEM_EMAIL`, `LIMITE_ATINGIDO`, `FALHOU`) ou, para as que nem chegaram a ser
convidadas, `JA_TEM_CONTA` e `DESISTENTE` — uma equipa que desistiu não é
convidada em lote, mas o convite individual continua a servir. O `link` vem
preenchido em tudo o que ficou com convite por usar, e a null nas outras.

Correr duas vezes não espalha convites novos — a emissão é idempotente —, o que
faz disto também um "lembra os que ainda não aceitaram", travado pelas mesmas
regras de envio.

### `GET /api/convites-treinador/{codigo}`
**Público.** O que a página do convite mostra a quem chega pelo link sem sessão
nenhuma: `treinadorNome`, `equipaNome`, `ligaNome`, `gestorNome` e `expiraEm`.
Não devolve o código nem contacto nenhum. `403` — a mesma resposta para um
código inventado, gasto, revogado ou expirado.

---

## Jornadas

### `GET /api/ligas/{ligaId}/jornadas`
`JornadaDto[]`, por ordem cronológica.

### `POST /api/ligas/{ligaId}/jornadas`
Abre a próxima. Sem corpo. `201` devolve `JornadaDto` com o número e o tipo
atribuídos.

`409` se já existir uma jornada por fechar (incluindo uma em desempate) ou se a
liga estiver terminada.

### `GET /api/ligas/{ligaId}/jornadas/{jornadaId}`
`JornadaDto`.

### `PUT /api/ligas/{ligaId}/jornadas/{jornadaId}/resultados`
Insere ou actualiza a pontuação de uma equipa.
```json
{ "equipaId": "...", "pontuacao": 7 }
```
`pontuacao` é obrigatória e não pode ser negativa; um decimal onde se espera um
inteiro é recusado com `400`, não truncado.

`409` se a jornada estiver fechada, em desempate, ou se a equipa for desistente.

### `POST /api/ligas/{ligaId}/jornadas/{jornadaId}/fechar`
Sem corpo. Atribui posições por pontuação decrescente.

Duas respostas possíveis, ambas `200`:

- `"estado": "FECHADA"` se não houve empates. Pode ter fechado um bloco de
  dívida.
- `"estado": "DESEMPATE"` se ficaram equipas empatadas. **Não foi cobrado
  nada.** Resolve com o endpoint seguinte.

`409` se já estiver fechada, se já estiver à espera de desempate, ou se não
houver resultados nenhuns.

### `POST /api/ligas/{ligaId}/jornadas/{jornadaId}/desempate`
```json
{ "ordem": ["equipaId-1", "equipaId-2"] }
```
A lista tem de conter **exactamente** as equipas empatadas, cada uma uma vez, da
melhor para a pior. Podem ser vários grupos de empate numa lista só: a pontuação
manda na ordenação e a ordem dada só decide entre iguais.

`200` devolve a jornada já fechada, com posições sequenciais. Só depois disto é
que o bloco de dívida é cobrado.

`400` se a lista não corresponder ao conjunto empatado. `409` se a jornada não
estiver à espera de desempate.

### `POST /api/ligas/{ligaId}/jornadas/{jornadaId}/corrigir`
Corrige as pontuações de uma jornada **já fechada**, antiga ou já cobrada.
Basta mandar as equipas cuja pontuação muda.
```json
{ "pontuacoes": [ { "equipaId": "...", "pontuacao": 42 } ],
  "ordem": ["equipaId", "equipaId"] }
```
`ordem` é a ordem das equipas que a correção deixar empatadas (vazia ou
ausente se não ficar nenhuma). Devolve:
```json
{ "jornada": { /* JornadaDto */ },
  "acertos": [ { "equipaId": "...", "equipa": "Bairro FC", "valor": -0.50 } ],
  "avisos": ["A cobrança de Inverno já foi feita e não foi recalculada."] }
```
Se a jornada já tinha sido cobrada, cada equipa cujo valor muda recebe um bloco
**Acerto da jornada N** com a diferença (positivo, deve mais; negativo, é
crédito). O histórico fica em `correcoes` no `JornadaDto` (`feitaEm`,
`descricao`; `detalheGestor` só na vista do gestor). `400` sem pontuações, se nada mudar, com uma pontuação negativa, com
uma equipa repetida, uma equipa sem resultado nesta jornada, ou uma `ordem`
que não seja exactamente as equipas empatadas. `409` se a jornada não estiver
fechada, ou se a liga estiver terminada.

---

## Dívidas

### `GET /api/ligas/{ligaId}/regra-divida`
`RegraDividaDto`, ou `404` se a liga ainda não tiver regra. **`404` aqui é
normal**, não é erro: é o estado de uma liga que cobra tudo à mão.

### `PATCH /api/ligas/{ligaId}`
```json
{ "pontosTreinoContam": false }
```
Muda o formato da liga. Campos a `null` ficam como estão. Também aceita
`"avisosEmail": true|false`, que liga os avisos por email aos treinadores
(vem desligado em todas as ligas), e `"zonaJantar": 0|2|3`, a barra do jantar
na classificação (outro valor dá `400`). `pontosTreinoContam` a
`false` faz a classificação ignorar os pontos das jornadas de treino — é do
formato da prova, não da cobrança, e por isso vive aqui e não na regra de dívida.
`200` devolve `LigaDto`.

### `PUT /api/ligas/{ligaId}/regra-divida`
Cria ou substitui. Todos os campos são obrigatórios.
```json
{ "valorInscricao": 15.00, "valorInicial": 0.00, "incremento": 0.50,
  "equipasPorEscalao": 5, "valorMaximo": 2.50, "jornadasPorBloco": 5,
  "escala": "FORMULA", "tabela": null, "cobraTreino": true }
```
`equipasPorEscalao` e `jornadasPorBloco` são inteiros com mínimo 1, os valores
não podem ser negativos e `valorMaximo` não pode ser inferior a `valorInicial`.

**`escala`** diz de onde sai o valor de cada posição:

- `"FORMULA"` (ou ausente) — `valorInicial + incremento × escalão`, travado no
  `valorMaximo`. É o que a aplicação sempre fez.
- `"TABELA"` — os valores vêm da `tabela`, uma linha por posição:

  ```
  1-0€
  2-0,10€
  3-0,30€
  ```

  Do 1º ao último **sem saltos** — uma tabela com buracos dá `400` a dizer qual
  a posição que falta. Aceita vírgula ou ponto decimal, com ou sem `€`. Quem
  ficar para lá da última linha paga o valor dela. Os campos da fórmula
  continuam a ser guardados, para quem voltar atrás não ter de os reescrever.

**`cobraTreino`** a `false` deixa as jornadas de treino de fora dos blocos.
Ausente vale `true`, que é o comportamento de sempre.

**`cobrancas`** são as cobranças de época — presas a uma jornada oficial e
cobradas pela classificação geral:

```json
"cobrancas": [ { "nome": "Inverno", "jornadaOficial": 12, "tabela": "1-0€\n2-0,50€\n…" } ]
```

A null deixa as que existem como estão; uma lista vazia apaga-as. Casam pelo
nome, para uma cobrança já feita não renascer por cobrar — e uma já feita não
pode ser removida nem mudar de jornada (`409`).

A resposta devolve a `tabela` de volta em texto, na mesma forma, para o gestor a
reler e corrigir.

Pode ser alterada a meio da época. As jornadas já cobradas não são
recalculadas.

### `GET /api/ligas/{ligaId}/cobrancas`
As cobranças de época e em que pé estão.

```json
[ { "id": "...", "nome": "Inverno", "jornadaOficial": 12, "tabela": "1-0€\n…",
    "estado": "A_ESPERA_DE_DESEMPATE", "cobradaEm": null,
    "empates": [ { "pontos": 34, "equipas": [ { "equipaId": "...", "equipa": "...", "posicao": 11 } ] } ] } ]
```

`estado` é `POR_COBRAR`, `A_ESPERA_DE_DESEMPATE` (e aí `empates` traz os grupos
a ordenar) ou `COBRADA`.

### `POST /api/ligas/{ligaId}/cobrancas/{cobrancaId}/desempate`
```json
{ "ordem": ["equipaId", "equipaId"] }
```
Desfaz o empate da classificação geral com esta ordem **e cobra a seguir**. Uma
lista só, com todas as equipas empatadas: o servidor volta a arrumá-las dentro
do seu grupo de pontos, por isso isto nunca troca equipas entre pontuações
diferentes. `400` se a lista não for exactamente as equipas empatadas, `409` se
a cobrança já tiver sido feita ou não estiver à espera de nada.

### `GET /api/ligas/{ligaId}/dividas?estado=PENDENTE`
Dívidas da liga, filtradas pelo estado da dívida (`PENDENTE` ou `RESOLVIDA`).
Omitir `estado` equivale a `PENDENTE`.

> Este filtro é sobre a dívida da equipa, não sobre cada bloco. Para somar
> dinheiro, usa o `pote` do detalhe da liga.

### `GET /api/ligas/{ligaId}/equipas/{equipaId}/divida`
```json
{
  "id": "...", "equipaId": "...", "equipaNome": "Bairro FC",
  "ligaId": "...", "ligaNome": "Liga dos Pobres",
  "estado": "PENDENTE", "totalPendente": 17.50,
  "blocos": [ { "id": "...", "numeroBloco": 1, "tipo": "INSCRICAO",
                "valor": 15.00, "estado": "RESOLVIDA",
                "criadoEm": "...", "resolvidoEm": "..." } ]
}
```
Uma equipa que ainda não tenha sido cobrada devolve `"estado": "SEM_DIVIDA"`,
`id` a `null` e a lista vazia, em vez de `404`.

### `POST /api/ligas/{ligaId}/equipas/{equipaId}/divida/blocos`
Lança um bloco à mão.
```json
{ "valor": 2.50 }
```
`201` devolve `BlocoDividaDto`. O valor não pode ser negativo. Um bloco de zero
nasce já resolvido.

### `POST .../divida/blocos/{blocoId}/pagar`
Marca um bloco como pago. Sem corpo. `409` se já estivesse pago.

### `POST .../divida/pagar`
Marca tudo o que a equipa deve. Sem corpo. `404` se a equipa não tiver dívida.

### `PUT /api/ligas/{ligaId}/pagamento`
Os dados para os treinadores pagarem. Substitui os três de uma vez: um campo
vazio, só com espaços ou `null` apaga-o.
```json
{ "iban": "PT50 0002 0123 1234 5678 9015 4", "mbway": "+351 912 345 678",
  "nota": "Põe o nome da equipa no descritivo" }
```
Devolve o `LigaDto`, com `pagamento` já no formato de mostrar
(`{"iban": "PT50 0002 …", "mbway": "912 345 678", "nota": "…"}`, ou `null` se
estiver tudo vazio). `400` com um IBAN que não passe o controlo mod 97 (um
português tem de ter 25 caracteres), um MB Way que não seja um telemóvel
português (`91`, `92`, `93` ou `96`, mais sete algarismos) ou uma nota com mais
de 500 caracteres. Um pedido recusado não altera nada. O `DividaDto` do
treinador traz o mesmo `pagamento`.

### `POST .../divida/blocos/{blocoId}/nao-recebi`
Tira a marca de "diz que pagou" a um bloco (`pagamentoAvisadoEm` volta a
`null`). Sem corpo. Devolve o `DividaDto`. O bloco continua pendente, e o
treinador pode voltar a avisar.

Cada bloco do `DividaDto` traz `pagamentoAvisadoEm`: quando o treinador disse
que o pagou, ou `null`.

### `POST /api/ligas/{ligaId}/lembrete-dividas`
"Lembrar quem deve": um email a cada treinador cuja equipa tenha alguma coisa
por pagar, com o total. Sem corpo.
```json
{ "aCaminho": 3, "semAviso": ["Real Sofá"], "semDivida": 2 }
```
`semAviso` são as equipas que devem mas cujo treinador não recebe (sem conta,
ou com os avisos desligados): essas lembram-se à mão. `429` se já houve um
lembrete nas últimas 20 horas. A reserva é atómica: com pedidos em paralelo só
um passa. Um lembrete que não chegue a ninguém não gasta a vez.

---

## Vistas do treinador

Só de leitura, tirando o "já paguei". A autorização não é por dono da liga, é
por a conta treinar alguma equipa lá dentro.

### `GET /api/minhas-ligas`
`LigaDto[]` das ligas onde a conta treina alguma equipa, sem repetições.

### `GET /api/minhas-ligas/{ligaId}`
O mesmo `LigaDetalheDto` do gestor, incluindo o pote, que é um valor agregado da
liga — mas sem o estado de conta das equipas (`treinadorEmail`,
`treinadorTemConta` e os campos de convite vêm a `null`): isso é assunto de quem gere a liga. `404` se a conta não
treinar lá nada.

`minhasEquipas` traz os ids das equipas desta liga que a conta treina (é a linha
que a página realça). Para o gestor vem sempre `[]`.

### `GET /api/minhas-dividas`
```json
{ "equipas": [ /* DividaDto por equipa, ordenadas por liga e nome */ ],
  "totalGeral": 32.50 }
```
Parte das equipas que a conta treina, não das dívidas, por isso uma equipa ainda
sem nada cobrado aparece na mesma, a dever zero.

### `POST /api/minhas-dividas/{dividaId}/ja-paguei`
O treinador avisa que pagou. Sem corpo. Marca `pagamentoAvisadoEm` nos blocos
pendentes de valor positivo que ainda não o tinham, e devolve o `DividaDto`.
Não marca nada como pago. A marcação é uma operação só na base de dados: com
pedidos ao mesmo tempo, cada bloco é marcado por um deles, e o gestor recebe um
email só (se a liga tiver os avisos ligados). `404` se a dívida não for de uma
equipa que a conta treina, `409` se não houver nada por pagar.

---

## Notificações push

Para qualquer conta com sessão. As notificações saem sozinhas nos momentos
descritos no manual (bloco novo, pagamento confirmado, jornada fechada, "já
paguei"); estes endpoints só ligam e desligam um aparelho.

### `GET /api/push/chave`
```json
{ "ligado": true, "chave": "BEl6...", "aparelhos": 1 }
```
`chave` é a chave pública VAPID (base64url) para o `pushManager.subscribe()`
do browser. Sem chaves no servidor, `ligado` é `false` e `chave` é `null`.
`aparelhos` conta os aparelhos desta conta que recebem notificações.

### `POST /api/push/subscricoes`
O corpo é o `subscription.toJSON()` do browser, tal e qual:
```json
{ "endpoint": "https://fcm.googleapis.com/fcm/send/...", "keys": { "p256dh": "...", "auth": "..." } }
```
`204`. Idempotente: o mesmo `endpoint` só atualiza as chaves, e se estava
noutra conta passa para esta. `400` se o endereço não for HTTPS de um serviço
de push conhecido (Google, Mozilla, Microsoft, Apple) ou se as chaves não forem
válidas. `409` se o push estiver desligado no servidor. Cada conta guarda no
máximo 10 aparelhos; ao passar, sai o mais antigo.

### `DELETE /api/push/subscricoes`
`{ "endpoint": "..." }`. `204`, mesmo que o aparelho não exista ou seja de
outra conta (nesse caso não é tocado).

---

## Bocas

Comentários curtos numa jornada fechada, entre o gestor da liga e os
treinadores com conta ligada a uma equipa dela. Quem não está na liga recebe
`404`, como se ela não existisse; o link público não as mostra.

### `GET /api/bocas/{ligaId}/jornadas/{jornadaId}`
```json
{ "podeEscrever": true,
  "bocas": [{ "id": "…", "autor": "Rui", "papel": "Bairro FC", "texto": "…",
              "criadaEm": "2026-12-08T20:00:00Z", "minha": false, "podeApagar": true,
              "reacoes": [{ "codigo": "riso", "total": 2, "minha": true }] }] }
```
Da mais antiga para a mais recente. `papel` é o nome das equipas que a pessoa
treina na liga, ou `Gestor`. `podeEscrever` é falso com a liga terminada (as
bocas ficam para ler). `409` se a jornada não estiver fechada.

### `POST /api/bocas/{ligaId}/jornadas/{jornadaId}`
`{ "texto": "…" }`, entre 1 e 280 caracteres (um emoji conta um), sem
caracteres de controlo. `201` com a boca. `409` com a jornada por fechar ou a
liga terminada; `429` depois de 20 bocas na última hora pela mesma conta.

### `DELETE /api/bocas/{ligaId}/bocas/{bocaId}`
Apaga a boca e as reações. Só quem a escreveu ou o gestor da liga (`400` aos
outros). `204`.

### `PUT /api/bocas/{ligaId}/bocas/{bocaId}/reacoes/{codigo}`
Liga ou desliga a reação desta conta e devolve as reações da boca como
ficaram. Códigos: `riso`, `fogo`, `palmas`, `choro`, `palhaco`, `olhos` (os
emojis são postos pelo browser). `400` com outro código, `409` com a liga
terminada.

## Administração

Tudo abaixo requer papel `ADMIN`.

### `GET /api/admin/gestores`
`GestorAdminDto[]`, por data de criação.

### `PATCH /api/admin/gestores/{gestorId}`
Envia só os campos a mudar; pelo menos um é obrigatório.
```json
{ "ativo": false, "papel": "ADMIN", "podeCriarLigas": true, "email": "novo@exemplo.pt" }
```
`409` ao tentar alterar a própria conta, ao desactivar/despromover o último
administrador activo, ou ao pôr um email que já é de outra conta.

O `email` existe para desenrascar quem se enganou a escrevê-lo no registo: sem
isto essa conta não recebe o link de recuperação e fica presa, porque só o
próprio muda o email e o próprio já não consegue entrar. Muda-lo **corta as
sessões abertas** dessa conta.

Uma alteração aqui tem efeito **no pedido seguinte** da pessoa afectada, mesmo
que ela esteja com sessão aberta.

### `GET /api/admin/convites`
`ConviteDto[]`, do mais recente para o mais antigo. O `codigo` só vem preenchido
enquanto o convite estiver por usar.

### `POST /api/admin/convites`
```json
{ "nota": "Ricardo, da Rotunda", "diasValidade": 30 }
```
Ambos opcionais (`null` para sem nota e sem prazo). `201` devolve o convite com
o código, que só aqui é visível.

### `DELETE /api/admin/convites/{conviteId}`
Revoga. `409` se já tiver sido usado ou revogado.

---

## Estados

| Enum | Valores |
|---|---|
| `EstadoLiga` | `ATIVA`, `DESATIVADA` |
| `EstadoEquipa` | `ATIVA`, `DESISTENTE` |
| `EstadoJornada` | `ABERTA`, `DESEMPATE`, `FECHADA` |
| `EstadoJornadaTreino` (campo `tipo`) | `TREINO`, `OFICIAL` |
| `EstadoDivida` | `PENDENTE`, `RESOLVIDA` (e `SEM_DIVIDA`, só na resposta) |
| `TipoBloco` | `INSCRICAO`, `PERIODO` |
| `PapelGestor` | `GESTOR`, `ADMIN` |
