# Manual do Quota

Guia de utilização da aplicação para quem gere ligas. Não é preciso saber nada
de informática para seguir este manual.

Se só treinas uma equipa e queres ver a tua liga e as tuas dívidas, sem te
perderes nas partes de gestão, o guia mais direto é o
[MANUAL_TREINADOR.md](MANUAL_TREINADOR.md).

Para documentação técnica, ver [DESENVOLVIMENTO.md](DESENVOLVIMENTO.md) e
[API.md](API.md).

---

## 1. O que é o Quota

O Quota gere ligas amadoras: as equipas, as jornadas, a classificação e o
dinheiro que cada equipa deve à liga.

A ideia central é simples. Cada jornada dá uma classificação, e quem fica pior
classificado paga mais. A aplicação faz essas contas sozinha e mostra-te, a
qualquer momento, quanto já entrou no pote e quanto ainda falta receber.

### Os dois tipos de conta

**Gestor.** Cria a liga, inscreve as equipas, abre e fecha jornadas, define
quanto se paga e marca os pagamentos que recebeu. Vê apenas as suas próprias
ligas.

**Treinador.** Vê as ligas onde treina alguma equipa e o que a sua equipa deve.
Não altera nada. Um treinador só precisa de conta se quiser ver isto sozinho.
Se não tiver email, ou simplesmente não quiser conta, continua tudo a funcionar
com o gestor a tratar dele.

**A mesma pessoa pode ser as duas coisas com um só login.** Se geres uma liga e
ao mesmo tempo treinas uma equipa (na tua liga ou na de outra pessoa), não
precisas de duas contas. Ver a secção 2.3.

---

## 2. Entrar na aplicação

Não há registo aberto. Toda a gente entra por convite. Isto é de propósito:
evita que apareçam contas que ninguém sabe de onde vieram.

![Ecrã de entrada, com email, password e os links de recuperar password e criar conta](screenshots/login.jpg)

### 2.1 Criar conta de gestor

Precisas de um código de convite dado por um administrador.

1. Abre a aplicação e carrega em **Criar conta**.
2. Preenche o código do convite, o nome, o email e uma password com pelo menos
   10 caracteres.
3. Carrega em **Criar conta**. Ficas logo com sessão aberta.
4. Abre o email que te mandámos e carrega em **Confirmar email**. Até lá vês um
   aviso no topo, e não recebes avisos de dívida por email. Se o email não
   chegar, o aviso tem um botão para o mandar outra vez; se te enganaste a
   escrevê-lo, corrige-o em **A tua conta** (carrega no teu nome, em cima).

Cada código serve uma vez só. Se te enganares a escrever, pede outro.

### 2.2 Criar conta de treinador

O convite de treinador é dado pelo gestor da liga onde treinas, não por um
administrador, e é sempre para uma equipa em concreto: "treinas o Bairro FC, na
Liga do Café".

1. **Abre o link** que o gestor te enviou. A página diz-te quem te convidou e
   para que equipa.
2. Preenche o nome, o email e a password.

Não tens de escrever código nenhum: ele vai dentro do link. Se o link já não
funcionar, o convite expirou ou foi revogado — pede outro ao gestor.

Uma conta criada assim **não pode criar ligas próprias**. Se precisares disso,
um administrador tem de te dar essa permissão.

### 2.3 Já tens conta e recebeste um convite de treinador

Não crias uma segunda conta. Abre o link do convite já com sessão iniciada: a
página oferece **Aceitar com a minha conta** e a equipa passa a aparecer na que
já tens. Se ainda não tinhas sessão, entra primeiro e volta a abrir o link.

![Página do convite com sessão já iniciada, a mostrar o botão Aceitar com a minha conta](screenshots/aceitar-com-conta.jpg)

A partir daí, a mesma conta gere as tuas ligas e mostra as equipas que treinas.

(O caminho antigo continua a existir: na página da tua conta, que abres ao
carregar no teu nome no canto do topo, na secção **Ligar convite de
treinador**, colando o código à mão.)

![Página da conta com os campos de mudar password e, abaixo, ligar convite de treinador](screenshots/ligar-convite.jpg)

### 2.4 Mudar a password

Na página da tua conta: carrega no teu nome, no canto do topo. Tens de saber
a password actual. Depois de mudares, a sessão
termina e voltas a entrar com a nova, em todos os sítios onde estavas.

### 2.5 Se te esqueceste da password

Na página de entrada, carrega em **Recupera-a aqui**. Escreves o email da conta
e recebes uma mensagem com um link.

![Página Recuperar password, só com o campo de email e o botão Enviar o link](screenshots/recuperar-password.jpg)

O link serve **uma vez** e **expira ao fim de uma hora**. Se demorares, ou se o
usares e precisares de outro, é só pedir de novo.

Alguns pormenores que valem a pena saber:

- A página diz sempre a mesma coisa, quer o email tenha conta quer não. É de
  propósito: assim ninguém pode usar este ecrã para descobrir quem está
  registado na aplicação.
- Se não receber nada, confirma a pasta de spam e confirma que escreveste o
  email com que te registaste, e não outro qualquer.
- Ao redefinires a password, **todas as sessões dessa conta são terminadas**,
  incluindo as de outros telemóveis ou computadores. Se estás a recuperar
  precisamente porque desconfias que alguém entrou na tua conta, é isto que
  põe essa pessoa fora.

> **Se o email da tua conta estiver mal escrito**, a mensagem nunca chega.
> Com sessão aberta corriges tu em **A tua conta**; sem sessão, só um
> administrador o pode corrigir (secção 9.2).

### 2.6 Instalar no telemóvel

O Quota instala-se como uma aplicação: fica com um ícone no ecrã principal e
abre em ecrã inteiro, sem a barra do browser.

- **Android (Chrome):** em **A tua conta** carrega em **Instalar o Quota**. Se o
  botão não aparecer, usa o menu do Chrome (os três pontos) e **Instalar
  aplicação**.
- **iPhone (Safari):** carrega em **Partilhar** e depois em **Adicionar ao ecrã
  principal**.

Sem rede, o Quota mostra o que já tinhas aberto nesse telemóvel (a
classificação, as dívidas) com uma faixa em cima a dizer **Sem rede**. Para
alterar alguma coisa é preciso rede. Quando sais da conta, o que estava
guardado no telemóvel é apagado.

### 2.7 Notificações no telemóvel

Em **A tua conta**, na secção **Notificações neste aparelho**, carrega em
**Ligar notificações** e autoriza quando o browser perguntar. A partir daí
aparece um aviso no ecrã:

- quando sai um bloco para a tua equipa (com o valor e quanto deves no total);
- quando o gestor confirma um pagamento teu;
- quando fecha uma jornada, com a posição da tua equipa;
- se geres uma liga, quando um treinador carrega em **Já paguei**.

Tocar no aviso abre a página certa do Quota. Liga-se por aparelho: no
telemóvel e no computador são duas vezes. Para parar, **Desligar neste
aparelho** no mesmo sítio. Quando sais da conta, esse aparelho deixa de receber
avisos.

As notificações não dependem dos avisos por email (7.5): o gestor não precisa
de os ligar, e o email não tem de estar confirmado. Foste tu que as pediste
naquele aparelho.

No **iPhone** só funcionam com o Quota instalado no ecrã principal (2.6) e
liga-se a partir da app instalada, não do Safari.

---

## 3. Criar e gerir uma liga

### 3.1 Criar

Na coluna da esquerda, escreve o nome e o número máximo de equipas (entre 1 e
45) e carrega em **Criar liga**.

![Formulário Nova liga preenchido, com o nome e o máximo de equipas](screenshots/criar-liga.jpg)

### 3.2 O cabeçalho da liga

Depois de escolheres uma liga, o cabeçalho mostra o nome, o logo e um conjunto
de etiquetas: se está activa, quantas equipas tem, quantas estão activas e
quantas jornadas já existem.

Podes pôr o **logo** da liga carregando no quadrado à esquerda do nome. Aceita
PNG, JPEG e WEBP até 1 MB. Para o tirar, usa o × que aparece no canto.

![Cabeçalho de uma liga acabada de criar, com as etiquetas e os separadores Classificação/Equipas/Jornadas/Dívidas](screenshots/liga-criada.jpg)

### 3.3 Terminar uma liga

O botão **Terminar liga** fecha-a definitivamente. Depois disso não se
acrescentam equipas nem se abrem jornadas, e o logo também deixa de poder ser
alterado. A liga continua visível, com tudo o que lá está.

Não há forma de voltar atrás.

### 3.4 Começar uma época nova

No fim da época, em vez de criares uma liga do zero, carrega em **Nova época**
(ao lado de **Terminar liga**). Escolhes:

- o **nome** da época nova (vem preenchido com o da atual);
- as **equipas que continuam** (vêm todas as ativas marcadas; as desistentes
  não continuam);
- se a **inscrição** é cobrada outra vez a cada equipa, quando a regra tem
  inscrição.

Ao confirmares, a liga atual termina e fica guardada tal como está:
classificação, jornadas e dívidas por receber. A época nova começa sem
jornadas, com as mesmas equipas e os mesmos treinadores (quem tinha conta
continua a ver a equipa sem novo convite), a regra de dívida e as cobranças de
época (por fazer outra vez), os dados de pagamento, o logo e o **link
público**: quem o tem passa a ver a época nova.

As épocas antigas ficam na lista da esquerda, recolhidas em **Épocas
anteriores**. As dívidas ficam na época em que nasceram: para marcar um
pagamento antigo, abre essa época e marca-o lá, como sempre. No separador
**Classificação** de qualquer época aparece a caixa **Épocas**, com todas elas,
quem ganhou, quem ficou em último e o que ainda falta receber.

Os treinadores também veem as épocas antigas, recolhidas, na lista das ligas
deles.

---

## 4. Equipas

No separador **Equipas**.

### 4.1 Inscrever

Escreve o nome da equipa, o nome do treinador e — se souberes — o **email do
treinador**, e carrega em **Adicionar equipa**. O email é opcional e serve para
uma coisa só: o convite ir sozinho para lá em vez de teres de o entregar à mão.
Podes acrescentá-lo ou corrigi-lo depois, em **Editar**.

![Formulário de inscrever equipa, com o nome da equipa, o treinador e o email](screenshots/inscrever-equipa.jpg)

Duas coisas acontecem ao mesmo tempo:

- Se a liga tiver uma regra de dívida com valor de inscrição, esse valor é
  cobrado à equipa nesse momento.
- Não podes ter duas equipas com o mesmo nome na mesma liga. Se tentares, a
  aplicação recusa. Nomes repetidos tornavam a classificação impossível de ler.

### 4.2 Convidar o treinador

A coluna **Conta** diz-te em que pé está cada equipa:

| O que lá está | O que quer dizer |
| --- | --- |
| Sem convite | ninguém foi convidado ainda |
| Convite pendente | há um convite por usar (passa o rato por cima para veres até quando) |
| Ligada | o treinador já tem conta e vê a equipa |

![Tabela de equipas com uma equipa acabada de inscrever, ainda "Sem convite"](screenshots/equipa-sem-convite.jpg)

O botão **Convidar treinador** cria o convite e:

- **se o treinador tiver email**, envia-lho — a mensagem diz quem o convidou e
  para que equipa, e leva o link;
- **copia o link** para a área de transferência, sempre, tenha o email saído ou
  não. É a rede de segurança: podes envia-lo por WhatsApp ou como quiseres.

A mensagem que aparece em cima diz-te exactamente o que aconteceu — enviado,
sem email, ou não foi possível enviar. O treinador abre o link e cria conta
(secção 2.2) ou liga-o à que já tem (secção 2.3).

![Confirmação "Convite enviado" e a equipa já com o estado Convite pendente](screenshots/convite-pendente.jpg)

O email que o treinador recebe é direto: quem convidou, para que equipa e liga, e um botão para aceitar.

![Email de convite de treinador recebido, com o botão Aceitar o convite](screenshots/email-convite-treinador.png)

Com email, o botão passa a **Reenviar convite**: dá o mesmo convite outra vez.
Cada convite é enviado no máximo **três vezes**, e não duas seguidas — é para
ninguém encher a caixa de correio de outra pessoa. Chegado o limite, o link
continua a ser copiado e entregas-lo tu.

Carregar outra vez no mesmo botão — agora **Copiar link** — dá-te o mesmo link,
não um segundo convite. Isso é de propósito: dois convites válidos para a mesma
equipa eram duas chaves da mesma porta, e a primeira ficava por aí sem ninguém
saber onde.

**Os convites duram 30 dias.** Passado esse prazo o link deixa de funcionar e
basta convidar outra vez.

**Revogar** invalida o link que já deste — usa-o se o mandaste para o sítio
errado. A seguir podes emitir um novo.

**Editar**, ao lado do nome do treinador, corrige o nome que escreveste ao
inscrever a equipa. É o nome que a liga mostra, mesmo depois de o treinador ter
conta: o nome da conta é dele, este é o teu rótulo.

**Desligar conta** corta o acesso de quem lá estava — para quando um treinador
sai da equipa. A dívida da equipa não vai atrás: é da equipa, não de quem a
treina. Depois disso podes convidar o treinador novo.

### 4.3 Convidar os que faltam, de uma vez

O botão **Convidar treinadores em falta**, por cima da tabela, trata da liga
toda: emite o convite de cada equipa activa cujo treinador ainda não tenha
conta, envia-o a quem tiver email, e mostra-te o resultado equipa a equipa.

**Copiar os links** dá-te uma linha por equipa, pronta a colar no grupo:

```
Bairro FC (João Azul): https://.../convite.html?c=...
```

Só aparecem as equipas que ficaram com convite — quem já tem conta não leva link
nenhum. Podes carregar outra vez daqui a uns dias: quem ainda não aceitou
mantém o mesmo link, e serve de lembrete. Equipas que desistiram ficam de fora;
se precisares mesmo, convida-as uma a uma pela linha delas.

### 4.4 Desistência

O botão **Desistência** marca a equipa como desistente. Ela deixa de contar
para as jornadas seguintes e aparece riscada na classificação.

**O que ela já devia continua a dever.** A dívida de uma equipa desistente
continua a contar no pote da liga. Isso é de propósito: o dinheiro continua a
fazer falta.

---

## 5. Jornadas

No separador **Jornadas**.

### 5.1 Treino e oficial

As primeiras cinco jornadas são de **treino**, e as seguintes são **oficiais**.
Cada tipo tem a sua própria numeração, por isso vais ver uma "Jornada 1" de
treino e, mais tarde, uma "Jornada 1" oficial. É normal.

Por omissão, para efeitos de dinheiro e de classificação, as duas contam igual.
Há ligas em que não: em **Dívidas** podes desligar as duas coisas — que as
jornadas de treino sejam cobradas, e que os pontos delas contem para a
classificação. Nessas ligas o treino é um aquecimento e a tabela só começa a
contar quando as oficiais arrancam.

### 5.2 O ciclo de uma jornada

**Só pode haver uma jornada por fechar de cada vez.** Enquanto não fechares a
que está aberta, não abres a seguinte.

1. **Abrir jornada.**
2. **Inserir as pontuações** de cada equipa ativa. Cada pontuação grava-se
   sozinha pouco depois de parares de escrever, e a marca ao lado passa a
   **Guardado**. O Enter grava logo e salta para a equipa seguinte.
3. **Fechar jornada.** As posições são atribuídas por ordem decrescente de
   pontuação.

Enquanto a jornada está aberta, a tabela mostra-te uma previsão: como ficaria a
classificação e quanto pagaria cada equipa se fechasses agora.

### 5.3 Empates

Se, ao fechar, ficarem equipas com a mesma pontuação, **a jornada não fecha**.
Fica em estado *Desempate*, a amarelo, e aparece um painel por baixo da tabela.

Nesse painel, as equipas empatadas aparecem agrupadas por pontuação. Usa as
setas ↑ e ↓ para as ordenares, da melhor para a pior, e carrega em **Confirmar
desempate**. Só então a jornada fecha.

Isto não é uma chatice desnecessária: a posição decide quanto cada equipa paga.
Se duas equipas ficassem empatadas em quinto, ambas pagariam o valor do quinto
lugar e a liga perdia a diferença para o sexto.

Enquanto o empate não estiver resolvido:

- as pontuações ficam trancadas,
- não se abre a jornada seguinte,
- **não é cobrado nada**.

> **Enganaste-te numa pontuação depois de fechar?** Usa **Corrigir pontuações**
> (secção 5.6). Funciona em qualquer jornada fechada, mesmo antiga ou já cobrada.

### 5.4 A coluna "Valor"

Mostra quanto aquela jornada em concreto pesa para cada equipa, segundo a regra
da liga. Não é o total da equipa: quando o bloco fechar, este valor soma-se ao
das outras jornadas do mesmo bloco.

### 5.5 Reabrir uma jornada

O botão **Reabrir jornada** aparece só na última jornada fechada da liga, e só
enquanto o dinheiro dela ainda não tiver saído (nenhum bloco de dívida nem
cobrança de época já fechado por causa dela). É para corrigir um engano logo a
seguir a fechar — não uma forma geral de voltar atrás.

Ao reabrir, a jornada volta a aceitar pontuações, e as posições são
recalculadas quando voltares a fechá-la.

Se a jornada não for a última, o botão nem aparece. Se já tiver dinheiro
associado, a aplicação recusa. Em ambos os casos, usa a correção (5.6).

### 5.6 Corrigir uma jornada fechada

Para uma pontuação errada numa jornada já fechada, seja qual for, e mesmo que
já tenha sido cobrada:

1. Abre a jornada e carrega em **Corrigir pontuações**.
2. Muda as pontuações erradas. Ao passar para o campo seguinte (ou com Enter),
   a tabela mostra as posições novas e, por baixo de cada pontuação mudada, o
   valor que lá estava ("era 33").
3. Se as pontuações novas deixarem equipas empatadas, aparece o painel de
   desempate: ordena-as como na secção 5.3.
4. Carrega em **Guardar correção** e confirma.

O que acontece ao dinheiro:

- **Se a jornada já entrou num bloco cobrado**, os blocos antigos ficam como
  estão (até podem já estar pagos). A diferença entre o que cada equipa pagou
  por essa jornada e o que devia ter pago entra na dívida dela como um bloco
  de **acerto**: positivo se passa a pagar mais, negativo se passa a pagar
  menos. Um acerto negativo é um crédito da equipa e abate ao resto da dívida
  (ver 7.2).
- **Se a jornada está fechada mas o bloco dela ainda não fechou**, não há
  acerto nenhum: quando o bloco fechar, já usa as posições corrigidas.
- Equipas desistentes não levam acertos, tal como não são cobradas.
- **As cobranças de época (Inverno, Verão) já feitas não são recalculadas.**
  Saem da classificação geral, que a correção pode ter mudado. Se for o caso,
  a aplicação avisa, e o acerto dessas faz-se à mão na aba Dívidas.

Cada correção fica registada por baixo da jornada, em **Correções**: que
pontuações mudaram e os acertos lançados. Os treinadores veem este registo
também, por isso fica claro porque é que uma posição ou um valor mudaram.

### 5.7 Bocas

Por baixo de cada jornada fechada há a conversa da jornada: as **bocas**. Tu e
os treinadores com conta ligada escrevem comentários curtos (até 280
caracteres) e reagem aos dos outros com um de seis emojis. Ninguém de fora da
liga as vê, nem quem abre o link público.

Cada um apaga as suas; tu, como gestor, podes apagar qualquer uma, se a coisa
passar das marcas. Quando a liga termina, as bocas ficam para ler, mas já não
se escreve nem se reage.

---

## 6. Classificação

No separador **Classificação**. Soma os pontos de todas as jornadas e ordena as
equipas. Os três primeiros levam ouro, prata e bronze no número da posição, e
o primeiro aparece maior, com os pontos a dourado. As equipas desistentes
ficam no fim, riscadas, com a etiqueta **Desistente**.

Em cada linha:

- **A seta** ao lado da posição: quantos lugares a equipa subiu (▲, a verde)
  ou desceu (▼, a vermelho) com a última jornada fechada. Uma jornada ainda
  aberta não mexe na seta. Sem seta, ficou no mesmo lugar.
- **Última:** os pontos que fez na última jornada fechada.
- **Para o 1.º:** quantos pontos lhe faltam para o primeiro.
- **Pontos:** o total da época.

No telemóvel a coluna **Última** sai, para os pontos caberem.

**A zona do jantar.** Por cima das últimas equipas aparece uma linha vermelha
com **Estes pagam o jantar todo**, como a linha de despromoção nas tabelas de
futebol. Por baixo da tabela escolhes quantas: **Os 3 últimos** (é assim em
todas as ligas, à partida), **Os 2 últimos** ou **Desligada**. Grava logo, e
não mexe em dinheiro nenhum: é só a tabela. A linha só aparece quando há
equipas que cheguem para o pódio e para ela sem se tocarem (6 equipas ativas
para a zona de 3, 5 para a de 2).

**Quem paga o jantar?** Por baixo da zona escreves quantas **jornadas oficiais
tem a época** (os 5 treinos não entram nesta conta). A partir daí aparece,
por baixo da tabela, o cartão **Quem paga o jantar?**: as hipóteses de cada
equipa acabar na zona, calculadas simulando milhares de vezes as jornadas que
faltam a partir dos pontos de cada equipa. Só contam jornadas fechadas, por
isso o número só muda quando fechas uma jornada. Os treinadores e o link
público veem o mesmo cartão. Na página de cada equipa aparecem as **contas da
salvação**: quanto falta recuperar para sair da zona, ou a folga que tem.

O botão **Convite do jantar** cria uma imagem para o grupo da liga: "Este
jantar é oferecido por" e as equipas da zona, com o pódio a agradecer. Antes
do fim da época diz "Se a época acabasse hoje".

Quando uma equipa entra ou sai da zona ao fechar uma jornada, o treinador
recebe isso na notificação da jornada (se as tiver ligadas).

**Para tratar.** Por cima da classificação, quando há alguma coisa à tua
espera, aparece uma lista curta, cada linha com o botão que te leva lá:
resultados que faltam numa jornada aberta, uma jornada com tudo pronta a
fechar, desempates por decidir, treinadores que disseram que pagaram, e
equipas sem treinador ligado. Sem nada por tratar, a caixa não aparece.

Se duas equipas tiverem os mesmos pontos no total da época, a tabela ordena-as
por nome — até decidires um critério diferente.

O nome de cada equipa abre as estatísticas dela: oito números da época e dois
gráficos jornada a jornada (posição na geral e pontos contra a média da liga),
que se percorrem a arrastar o dedo ou a tocar numa jornada. Os treinadores da
liga veem a mesma página.

Na mesma página estão as **medalhas** da equipa nesta época. Ganham-se
sozinhas, com as jornadas fechadas:

| Medalha | Como se ganha |
| --- | --- |
| Vencedor de jornada | Ganhar uma jornada |
| Em série | Ganhar 3 jornadas seguidas |
| Sempre no pódio | 5 jornadas seguidas nos três primeiros |
| Acima da média | 5 jornadas seguidas acima da média da liga |
| Recorde da época | A maior pontuação numa jornada, entre todas as equipas |
| Na frente | Estar em 1.º na geral depois de uma jornada |
| Foguete | Subir 3 ou mais lugares na geral de uma só vez |
| Fuga ao jantar | Estar na zona do jantar e sair dela |
| Colher de pau | Ficar em último numa jornada (a da vergonha) |

As conquistadas aparecem acesas, com a jornada em que se ganharam; as outras
ficam apagadas, a dizer o que falta. Só contam as jornadas que contam para a
tabela, e corrigir uma jornada pode dar ou tirar uma medalha.

No telemóvel, a navegação fica numa barra em baixo: **Gerir**, **Equipa** e
**Dívidas**.

### 6.1 Desempate

Quando há equipas empatadas, aparece um painel **Desempate** por baixo da
tabela, com as equipas empatadas agrupadas por pontuação. Usa as setas ↑ e ↓
para as ordenares e carrega em **Confirmar desempate**.

Ao contrário do desempate de uma jornada (secção 5.3), este não bloqueia nada:
a classificação geral não decide dinheiro, só decide a ordem que se vê. Por
isso não precisas de resolver o empate para continuar a usar a liga.

**O critério fica a valer sempre que aquelas equipas voltarem a empatar nos
mesmos pontos** — não é só para agora. Se depois uma delas ganhar ou perder
pontos e vier a empatar de novo, mas com outra equipa ou noutro total, tens de
ordenar outra vez: o critério antigo só se aplica ao empate exacto para que foi
definido.

### 6.2 Partilhar a classificação

Na aba **Classificação**, a caixa **Partilhar a classificação** cria um link
para pôr no grupo da liga. Quem o abre vê, sem conta:

- a classificação geral;
- os resultados de cada jornada fechada, à escolha numa lista.

Não mostra dinheiro (nem o pote), nem nomes ou emails de treinadores, nem as
jornadas ainda abertas: os pontos de uma jornada aberta só entram na
classificação do link quando a fechas. Na pré-visualização do WhatsApp aparece
o nome da liga.

- **Copiar** põe o link na área de transferência.
- **Gerar novo** cria outro link e mata o anterior no mesmo instante. Usa-o se
  o link for parar onde não devia.
- **Desligar** mata o link sem criar outro.

O link continua a funcionar depois de terminares a liga, com a classificação
final. Os motores de busca não o indexam.

### Frente a frente

Por baixo da classificação (na tua página, na dos treinadores e no link
público) escolhes duas equipas e vês o confronto direto: em cada jornada em
que jogaram as duas, ganha quem fez mais pontos. Aparece o resultado
(vitórias de cada uma e empates), um bloco por jornada da cor de quem a
ganhou, os pontos somados, a maior vitória de cada lado e quem ganhou os
últimos duelos seguidos. Na página dos treinadores começa na tua equipa contra
a que está logo acima. Só contam as jornadas fechadas que contam para a
tabela, e nada disto mexe na classificação nem no dinheiro.

### 6.3 Exportar a classificação como imagem

**Exportar imagem**, por cima da classificação, descarrega um PNG da
classificação geral, pronto a mandar para o grupo. Na aba **Jornadas**, o mesmo
botão ao lado do título exporta os resultados da jornada que tens aberta.

A imagem leva o logo da liga (se tiver), o título, a data de hoje, e só
posições, equipas e pontos: nada de dinheiro nem nomes de treinadores. Tem o
pódio a ouro, prata e bronze, as setas de quem subiu ou desceu e, se a zona do
jantar estiver ligada, a barra "Estes pagam o jantar todo". Se
houver uma jornada ainda aberta, os pontos dela já estão na tua classificação,
e a imagem diz isso por baixo do título ("Inclui a jornada 7, ainda aberta").

O mesmo botão existe na página do link público (6.2) e na dos treinadores. As
três páginas mostram a mesma tabela, com a zona do jantar incluída; a pública
sem os nomes dos treinadores.

---

## 7. O dinheiro

No separador **Dívidas**.

### 7.1 A regra da liga

É aqui que dizes como a tua liga cobra. Enquanto não definires uma regra, a
aplicação não cobra nada sozinha e tu lanças tudo à mão.

A primeira escolha é **de onde sai o valor de cada posição**: por fórmula ou por
tabela.

| Campo | O que significa |
|---|---|
| **Inscrição** | Valor cobrado uma vez, quando a equipa entra na liga. |
| **Valor inicial** | O que paga quem fica no melhor escalão. |
| **Incremento** | Quanto sobe de escalão para escalão. |
| **Equipas por escalão** | Quantas posições cabem em cada escalão. |
| **Valor máximo** | Tecto: nenhuma equipa paga mais do que isto por jornada. |
| **Jornadas por bloco** | De quantas em quantas jornadas se fecha uma conta. |

**Exemplo.** Valor inicial 0,00, incremento 0,50 e 5 equipas por escalão:

- 1º ao 5º lugar: 0,00 €
- 6º ao 10º: 0,50 €
- 11º ao 15º: 1,00 €

e assim por diante, até ao valor máximo.

> Se puseres 5 equipas por escalão, as cinco primeiras pagam todas o mesmo. Não
> é um erro. Se quiseres que cada posição pague um valor diferente, põe 1 equipa
> por escalão.

#### Por tabela, quando a fórmula não chega

Nem todas as ligas sobem sempre o mesmo de posição para posição. Se a tua sobe
0,20€ por lugar até ao 7º e 0,10€ daí em diante, não há fórmula que diga aquilo
— escolhe **Por tabela** e escreve os valores:

```
1-0€
2-0,10€
3-0,30€
...
21-2,50€
```

Uma linha por posição, do 1º ao último, **sem saltos**. Podes colar a lista tal
como a tens escrita: vírgula ou ponto, com ou sem €, tanto faz. Se faltar uma
posição a aplicação diz-te qual, em vez de adivinhar.

Se entrar uma equipa a mais do que as linhas que escreveste, quem ficar para lá
do fim paga o valor da última linha.

#### As jornadas de treino

Duas opções, no fundo do mesmo formulário:

- **Cobrar também as jornadas de treino.** Ligado, é o que a aplicação sempre
  fez. Desligado, as cinco primeiras jornadas não geram dívida nenhuma.
- **Os pontos das jornadas de treino contam para a classificação.** Desligado, a
  tabela recomeça do zero quando as oficiais arrancam.

São independentes, e valem só para esta liga.

#### Cobranças de época (Inverno, Verão)

Algumas ligas têm, por cima do que se paga em cada jornada, uma cobrança a meio
da época e outra no fim: cada equipa paga conforme o **lugar em que está na
classificação geral** naquele momento.

Em **Cobranças de época** dás-lhe um nome, a **jornada oficial** em que cai e a
sua própria tabela — que não é a das jornadas: pode ir de 0€ a 10€ enquanto a
semanal vai de 0€ a 2,50€.

> A jornada é a **oficial**, não a contagem desde o início. Se a tua prova tem
> 34 jornadas e as cinco primeiras são de treino, o meio da época (a 17ª) é a
> **12ª oficial**, e o fim (a 34ª) é a **29ª oficial**.

Quando essa jornada fecha, cada equipa leva um bloco com o nome à frente — na
lista de dívidas lês "Inverno", não "Bloco 12".

**Se houver empate**, a cobrança fica à espera. Duas equipas com os mesmos
pontos ficariam em lugares diferentes por ordem alfabética, e isso aqui é
dinheiro: a app mostra-te as equipas empatadas e ordena-las tu, como já fazes
nas jornadas. Só depois é que cobra. Se as posições empatadas pagarem o mesmo,
não te pergunta nada.

Uma cobrança **já feita** não se apaga nem muda de jornada: o dinheiro está
lançado.

Podes alterar a regra a meio da época. As jornadas já cobradas não são
recalculadas: a alteração vale daí para a frente. Isso inclui as opções do
treino: se ligares a cobrança do treino a meio, as jornadas de treino que ainda
não tinham sido cobradas entram no bloco seguinte.

### 7.2 Blocos

Um **bloco** é uma conta fechada. Há estes tipos:

- **Inscrição:** a entrada na liga, cobrada uma vez.
- **Período:** o conjunto de jornadas definido em "jornadas por bloco".
- **Cobrança de época:** o Inverno e o Verão, se a liga os tiver (ver acima).
- **Acerto:** lançado sozinho quando corriges uma jornada já cobrada (5.6).
  Leva o nome da jornada ("Acerto da jornada 5") e pode ser negativo.

Quando fecham jornadas suficientes, a aplicação fecha o bloco sozinha e cobra a
cada equipa **a soma do que ela deveu em cada uma dessas jornadas**. Uma equipa
que correu mal em duas jornadas do bloco paga as duas.

Se a liga não tiver regra definida, usa o campo **Novo bloco (valor)** para
lançares um valor à mão.

Um bloco de 0,00 € aparece já como pago. Não há nada para receber, por isso a
aplicação não te chateia com isso.

Um **acerto negativo** é dinheiro que a liga deve à equipa. Fica pendente e
desconta no total pendente dela. Se esse total ficar negativo, a equipa tem
crédito. Quando acertares contas com ela, **Marcar tudo pago** liquida os
blocos e o crédito de uma vez, e o pote fica com o valor certo.

### 7.3 Marcar pagamentos

No separador **Dívidas**, a lista de equipas vem primeiro e a regra, os dados de
pagamento e os avisos por baixo. A lista está ordenada por quem precisa de ti:
primeiro as equipas que disseram que pagaram, depois quem deve mais, e no fim
quem não deve nada.

Escolhe a equipa na lista à esquerda e depois:

- **Marcar pago** numa linha, para um bloco de cada vez.
- **Marcar tudo pago**, para liquidar tudo o que aquela equipa deve.

**Como os treinadores te pagam.** Na caixa **Como os treinadores pagam**, por
cima dos avisos, escreve o IBAN, o número de MB Way e uma nota (por exemplo,
"põe o nome da equipa no descritivo"). Tudo opcional. Aparece aos treinadores
na página **As minhas dívidas**, com um botão para copiar, e nos avisos por
email da secção 7.5. A aplicação confere o IBAN (os dois algarismos de
controlo apanham quase todos os enganos de um algarismo) e o MB Way (um
telemóvel português, com ou sem +351). Para apagar um campo, deixa-o vazio e
carrega em **Guardar**.

**"Diz que pagou".** O treinador pode carregar em **Já paguei** na página
dele. Os blocos que a equipa tem por pagar ganham a etiqueta azul **Diz que
pagou**, com o dia, e a equipa aparece assim na lista à esquerda. Se tiveres
os avisos por email ligados, recebes um email. **Nada fica pago por isso**:
continua a ser preciso tu confirmares, com **Marcar pago**, quando vires o
dinheiro. Se o dinheiro não chegou, carrega em **Não recebi**, por baixo da
etiqueta: a marca sai, o bloco continua por pagar, e o treinador pode voltar a
avisar.

> **Atenção:** "pago" quer dizer que **tu** confirmaste que recebeste. A
> aplicação não movimenta dinheiro nenhum nem se liga a bancos ou a MB Way. É um
> registo, não um sistema de pagamentos.

### 7.4 O pote da liga

No cabeçalho da liga, por baixo das etiquetas, aparece o placard:

- **Total lançado:** tudo o que já foi lançado nesta liga.
- **Pago:** o que já deste por recebido.
- **Dívidas:** o que falta receber, com **ver quem deve**, que abre o
  separador Dívidas.
- **Jornada**, na ponta direita: a mais recente, se é de treino ou oficial e
  se está aberta ou fechada.

Total é sempre igual a Pago mais Dívidas. Inclui as inscrições, os blocos de
período, e o que as equipas desistentes deixaram por pagar.

Se a liga ainda não cobrou nada, os três números de dinheiro não aparecem; o
placard fica só com a jornada, e numa liga sem jornadas some de todo.

### 7.5 Avisos por email aos treinadores

Na aba **Dívidas**, por baixo das cobranças de época, há a caixa **Avisos por
email**.

**Avisar os treinadores quando sai um bloco.** Com o visto ligado, sempre que
sai um bloco para uma equipa (o período que fecha, uma cobrança de época, um
acerto de uma correção, ou um bloco que fechas à mão), o treinador dessa equipa
recebe um email com o que é o bloco, quanto é, e quanto a equipa deve no total.
Um bloco de 0,00 € não gera email. O visto grava-se sozinho, não precisa do
**Guardar regra**.

Vem **desligado** em todas as ligas, incluindo as que já existiam: são
mensagens sobre dinheiro em teu nome, e és tu que decides começar a mandá-las.

**Lembrar quem deve.** Manda um email a cada treinador cuja equipa tenha alguma
coisa por pagar, só com o total. Funciona com o visto ligado ou desligado, e
também numa liga terminada. Pode usar-se **uma vez a cada 20 horas** por liga.
No fim, a aplicação diz quantos lembretes seguiram e que equipas devem mas
**não** receberam nada: a essas tens de lembrar à mão.

**Como pagar, no email.** Se preencheste os dados da secção 7.3, os avisos de
bloco e os lembretes levam o IBAN, o MB Way e a nota.

**Quando um treinador diz que pagou.** Com o visto ligado, recebes tu um email
quando um treinador carrega em **Já paguei**, com a equipa e o valor. Um email
por aviso: carregar várias vezes seguidas não manda mais. Desligas estes
emails com o mesmo visto da liga, ou na página da tua conta
(o teu nome, no topo).

**Quem recebe.** Só o treinador que já entrou na aplicação com o convite da
equipa, e para o email **da conta dele**, não o que escreveste no convite. Uma
equipa sem treinador ligado não recebe avisos. Cada treinador pode desligar os
avisos na página da conta dele, e tu não os consegues
voltar a ligar por ele.

> Os emails saem um a um, pouco depois de o bloco ser lançado, e não atrasam o
> fecho da jornada. Se a aplicação for reiniciada nesse intervalo, algum pode
> não sair; o **Lembrar quem deve** serve para isso.

---

## 8. Se treinas uma equipa

Duas páginas na navegação do topo, ao lado de **Ligas que giro**:

**As minhas ligas.** A classificação e as jornadas das ligas onde treinas.
Só de leitura, não alteras nada. Vês também o pote da liga, que é um valor do
conjunto e não diz quanto cada equipa deve. Por cima, o cartão **A tua equipa**
com o lugar, o que deve e o **Já paguei**, e o atalho para as estatísticas.

![Página As minhas ligas, com a classificação de uma liga onde a conta treina uma equipa](screenshots/minhas-ligas.jpg)

**As minhas dívidas.** O que cada equipa que treinas ainda deve, em todas as
ligas, com o detalhe bloco a bloco e um total geral no topo. Se o gestor
preencheu os dados de pagamento, aparece **Como pagar**, com o IBAN e o MB Way
prontos a copiar. Depois de pagares, carrega em **Já paguei** para o gestor
saber.

![Página As minhas dívidas, com o resumo e o detalhe por equipa e por bloco](screenshots/minhas-dividas.jpg)

Quem marca os pagamentos é sempre o gestor da liga. O **Já paguei** é um
aviso, não um pagamento.

---

## 9. Administração

Só para contas de administrador, no botão **Administração**.

### 9.1 Convites de gestor

Cria códigos para novas contas de gestor. Podes deixar uma nota (para te
lembrares a quem o deste) e um prazo de validade em dias. O código só é
visível enquanto não for usado: copia-o e entrega-o.

**Revogar** invalida um convite que ainda não tenha sido usado.

### 9.2 Contas

A tabela lista todas as contas. Em cada linha podes:

- **Tornar admin** ou **Despromover**.
- **Desativar** ou **Reativar**. Uma conta desactivada perde o acesso de
  imediato, mesmo que a pessoa esteja com a sessão aberta. As ligas dela não são
  apagadas.
- **Bloquear** ou **Permitir criar ligas**. Serve para contas que entraram por
  convite de treinador e que queiras promover, ou o contrário.
- **Corrigir email**. Existe para desenrascar quem escreveu o email mal no
  registo: sem isto essa conta não recebe o link de recuperação e fica presa,
  porque só o próprio muda o email e o próprio já não consegue entrar. Ao
  corrigires, as sessões dessa conta terminam.

Não podes alterar a tua própria conta. É deliberado, para ninguém se fechar
fora da aplicação por engano.

> **Nota sobre contas antigas:** contas criadas antes de a permissão "cria
> ligas" existir ficaram todas com ela ligada, incluindo contas de treinador.
> Vale a pena olhar para essa coluna uma vez e corrigir o que não fizer sentido.

---

## 10. O que a aplicação não faz

Para não haver surpresas:

- **Não movimenta dinheiro.** Marcar como pago é um registo do que recebeste.
  O IBAN e o MB Way só se mostram, e o **Já paguei** do treinador só te avisa:
  a aplicação não sabe se o dinheiro chegou.
- **Não confirma o email no registo.** O registo é por convite, e ninguém se
  regista sem um. Mas também ninguém verifica se o email que escreveste está
  certo, e só dás por isso quando precisares de recuperar a password.
- **Não reabre jornadas antigas.** Só a última, e só antes de qualquer
  dinheiro sair dela (secção 5.5). Para as outras, corrige as pontuações
  (secção 5.6).
- **Não recalcula cobranças de época já feitas** quando corriges uma jornada.
  Avisa, e o acerto faz-se à mão.
- **Não manda emails sozinha, a não ser que ligues os avisos** (secção 7.5). E
  mesmo assim, só a treinadores com conta.
- **Não desfaz uma liga terminada.**
- **Não apaga equipas.** Quem sai marca-se como desistente, e o histórico fica.

---

## 11. Problemas comuns

**"Já existe uma equipa com este nome nesta liga."**
Escolhe outro nome. Duas equipas com o mesmo nome tornavam as tabelas
impossíveis de ler.

**"Já existe uma jornada aberta nesta liga."**
Fecha a que está aberta primeiro. Se ela estiver em desempate, resolve o
empate.

**"Esta jornada está à espera de desempate."**
Vai ao separador Jornadas, escolhe essa jornada e ordena as equipas empatadas.

**"Não tens permissão para esta operação."**
A tua conta não pode criar ligas. Pede a um administrador.

**"A tua conta foi desativada."**
Fala com um administrador.

**"Demasiadas tentativas com este email. Espera uns minutos e tenta outra vez."**
Depois de 5 tentativas erradas com o mesmo email, a aplicação bloqueia esse
email durante 15 minutos — mesmo que a próxima tentativa fosse a password
certa. É uma proteção contra quem tenta adivinhar passwords, não um erro. Se
não foste tu, é sinal de que alguém tentou entrar na tua conta: espera os 15
minutos e considera mudar a password (secção 2.4).

**"A password desta conta foi alterada. Entra outra vez."**
A password foi mudada noutro sítio, ou recuperada por email, e as sessões
antigas deixaram de valer. Entra com a password nova. Se não foste tu a
mudá-la, recupera-a já (secção 2.5) e escolhe outra.

**Pedi o link de recuperação e não recebi nada.**
Confirma a pasta de spam. Confirma que escreveste o email com que te
registaste. Se pediste várias vezes seguidas, só as três primeiras de cada
hora são enviadas. Se mesmo assim nada, o email da conta pode estar mal
escrito, e aí só um administrador o corrige.

**"O link de recuperação não é válido ou já expirou."**
Os links servem uma vez e duram uma hora. Pede outro.

**"Isto foi alterado por outro pedido ao mesmo tempo. Tenta outra vez."**
Duas alterações à mesma coisa ao mesmo tempo, provavelmente em dois
separadores. Repete a operação.

**Fui abaixo a meio e perdi a sessão.**
As sessões não sobrevivem a uma actualização da aplicação. Volta a entrar, não
se perdeu nada do que já tinhas gravado.
