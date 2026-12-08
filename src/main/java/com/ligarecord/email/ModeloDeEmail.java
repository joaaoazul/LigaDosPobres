package com.ligarecord.email;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Os textos e o desenho das mensagens que a aplicação envia.
 *
 * <p>Cada mensagem leva sempre as duas versões, a de texto e a de HTML. Não é
 * só boa educação: quem recebe em texto simples, ou num cliente que recusa
 * HTML, tem de continuar a conseguir recuperar a password, e um email só com
 * HTML costuma ser tratado com mais desconfiança pelos filtros de spam.
 *
 * <p><b>O HTML de email não é HTML de página.</b> O que aqui está parece
 * antiquado de propósito:
 *
 * <ul>
 *   <li><b>Tabelas para a disposição</b>, porque metade dos clientes ignora
 *       flexbox e grid, e o Outlook desenha com o motor do Word.
 *   <li><b>Estilos em linha</b>, porque folhas de estilo e a etiqueta
 *       {@code <style>} são deitadas fora por vários clientes, o Gmail
 *       incluído em algumas vistas.
 *   <li><b>Sem os tipos de letra da aplicação.</b> Um {@code @font-face} não
 *       carrega em lado nenhum aqui; fica a pilha do sistema, e o ar de
 *       família vem das cores, das versaletes e do espaçamento.
 *   <li><b>Sem imagens.</b> A maioria dos clientes não as mostra sem
 *       autorização, e um email cujo cabeçalho é uma imagem bloqueada aparece
 *       vazio. O emblema é desenhado com bordas arredondadas.
 *   <li><b>O botão é uma célula de tabela com cor de fundo</b>, e não um
 *       {@code <a>} com padding, que o Outlook desenharia sem o fundo.
 * </ul>
 */
public final class ModeloDeEmail {

    /** Grafite, laranja de sinal e cinzentos: os mesmos da aplicação. */
    private static final String FUNDO = "#eceef1";
    private static final String CARTAO = "#16181c";
    private static final String SINAL = "#ff5a1f";
    private static final String TINTA = "#f0f1f3";
    private static final String TINTA_MEDIA = "#a0a7b0";
    private static final String TINTA_FRACA = "#6e757e";
    private static final String REGUA = "#2b2f35";

    private static final String LETRA =
            "-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif";
    private static final String LETRA_ESTREITA =
            "'Arial Narrow','Helvetica Neue',Helvetica,Arial,sans-serif";

    private ModeloDeEmail() {
    }

    /** O assunto, o corpo em texto e o corpo em HTML de uma mensagem. */
    public record Mensagem(String assunto, String texto, String html) {
    }

    public static Mensagem recuperacaoDePassword(String nome, String link, String validade) {
        String assunto = "Recuperar a password da Quota";

        String texto = "Olá " + nome + ",\n\n"
                + "Alguém pediu para redefinir a password da tua conta na Quota.\n"
                + "Se foste tu, abre este link:\n\n"
                + link + "\n\n"
                + "O link serve uma vez e expira " + validade + ".\n\n"
                + "Se não foste tu, não tens de fazer nada: sem este link ninguém\n"
                + "muda a password, e a que tens continua a servir.\n";

        String html = pagina(
                "Redefinir a password da tua conta na Quota.",
                bloco(
                        "<p style=\"margin:0 0 16px;font-size:15px;line-height:1.55;color:" + TINTA + ";\">"
                                + "Olá " + escapar(nome) + ","
                                + "</p>"
                                + "<p style=\"margin:0 0 24px;font-size:15px;line-height:1.55;color:" + TINTA_MEDIA + ";\">"
                                + "Alguém pediu para redefinir a password da tua conta. Se foste tu, "
                                + "carrega no botão. O link serve <strong style=\"color:" + TINTA + ";\">uma vez</strong> "
                                + "e expira " + escapar(validade) + "."
                                + "</p>"
                                + botao(link, "Escolher password nova")
                                + "<p style=\"margin:24px 0 6px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA + ";\">"
                                + "Se o botão não funcionar, copia este endereço para o browser:"
                                + "</p>"
                                + "<p style=\"margin:0;font-size:12px;line-height:1.5;word-break:break-all;\">"
                                + "<a href=\"" + escapar(link) + "\" style=\"color:" + SINAL + ";text-decoration:none;\">"
                                + escapar(link) + "</a>"
                                + "</p>"),
                "Se não foste tu que pediste isto, não tens de fazer nada. "
                        + "Sem este link ninguém muda a password, e a que tens continua a servir.");

        return new Mensagem(assunto, texto, html);
    }

    /**
     * O link para confirmar o email, logo a seguir ao registo ou a uma troca
     * de email. A última linha diz a quem não criou conta nenhuma o que fazer:
     * nada, porque sem o clique a conta nunca fica com este endereço confirmado.
     */
    public static Mensagem confirmacaoDeEmail(String nome, String link, String validade) {
        String assunto = "Confirma o teu email na Quota";

        String texto = "Olá " + nome + ",\n\n"
                + "Para confirmares que este email é teu, abre este link:\n\n"
                + link + "\n\n"
                + "O link expira " + validade + ". É para aqui que vão os avisos de dívida\n"
                + "e o link para recuperar a password, por isso vale a pena.\n\n"
                + "Se não criaste conta nenhuma na Quota, ignora este email.\n";

        String html = pagina(
                "Confirma que este email é teu.",
                bloco(paragrafo("Olá " + escapar(nome) + ",", TINTA)
                        + paragrafo("Carrega no botão para confirmares que este email é teu. "
                                + "É para aqui que vão os avisos de dívida e o link para recuperar a password. "
                                + "O link expira " + escapar(validade) + ".", TINTA_MEDIA)
                        + botao(link, "Confirmar email")
                        + "<p style=\"margin:24px 0 6px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA + ";\">"
                        + "Se o botão não funcionar, copia este endereço para o browser:"
                        + "</p>"
                        + "<p style=\"margin:0;font-size:12px;line-height:1.5;word-break:break-all;\">"
                        + "<a href=\"" + escapar(link) + "\" style=\"color:" + SINAL + ";text-decoration:none;\">"
                        + escapar(link) + "</a>"
                        + "</p>"),
                "Se não criaste conta nenhuma na Quota, ignora este email.");

        return new Mensagem(assunto, texto, html);
    }

    /**
     * Vai para o email antigo quando uma conta confirmada muda de email. Se
     * não foi a pessoa, é por aqui que fica a saber, e o que tem de fazer é
     * falar com o suporte: a conta já não está no email dela.
     */
    public static Mensagem emailAlterado(String nome, String emailNovo, String linkSuporte) {
        String assunto = "O email da tua conta na Quota mudou";
        String frase = "O email da tua conta na Quota passou a ser " + emailNovo + ".";
        String depois = "Se foste tu, não tens de fazer nada. Se não foste, escreve-nos já: " + linkSuporte;

        String texto = "Olá " + nome + ",\n\n" + frase + "\n\n" + depois + "\n";
        String html = pagina(
                frase,
                bloco(paragrafo("Olá " + escapar(nome) + ",", TINTA)
                        + paragrafo(escapar(frase), TINTA_MEDIA)
                        + paragrafo("Se foste tu, não tens de fazer nada. Se não foste, escreve-nos já.", TINTA_MEDIA)
                        + botao(linkSuporte, "Falar com o suporte")),
                "Este aviso vai para o email antigo de propósito, para quem lá estava saber da mudança.");
        return new Mensagem(assunto, texto, html);
    }

    /**
     * O convite para treinar uma equipa.
     *
     * <p>Diz sempre quem convidou e para que equipa, e a última linha diz a
     * quem não estava à espera disto o que fazer: nada. O endereço foi escrito
     * pelo gestor, e pode ter-se enganado — o email tem de fazer sentido para
     * quem o recebe por engano, não só para o destinatário certo.
     */
    public static Mensagem conviteDeTreinador(String nomeTreinador, String nomeGestor,
                                              String nomeEquipa, String nomeLiga,
                                              String link, String validade) {
        String equipaELiga = nomeLiga == null || nomeLiga.isBlank()
                ? nomeEquipa
                : nomeEquipa + ", na " + nomeLiga;

        String assunto = "Convite para treinar " + nomeEquipa + " na Quota";

        String texto = "Olá " + nomeTreinador + ",\n\n"
                + nomeGestor + " convidou-te para treinar " + equipaELiga + ".\n"
                + "A Quota é onde essa liga trata das jornadas, da classificação e das quotas.\n\n"
                + "Aceita aqui:\n\n"
                + link + "\n\n"
                + "O convite serve uma vez e expira " + validade + ".\n"
                + "Se já tiveres conta na Quota, o mesmo link junta a equipa a essa conta,\n"
                + "sem criares um segundo início de sessão.\n\n"
                + "Se isto não te diz respeito, ignora esta mensagem: sem carregares no\n"
                + "link não fica nada em teu nome.\n";

        String html = pagina(
                nomeGestor + " convidou-te para treinar " + nomeEquipa + ".",
                bloco(
                        "<p style=\"margin:0 0 16px;font-size:15px;line-height:1.55;color:" + TINTA + ";\">"
                                + "Olá " + escapar(nomeTreinador) + ","
                                + "</p>"
                                + "<p style=\"margin:0 0 24px;font-size:15px;line-height:1.55;color:" + TINTA_MEDIA + ";\">"
                                + escapar(nomeGestor) + " convidou-te para treinar "
                                + "<strong style=\"color:" + TINTA + ";\">" + escapar(equipaELiga) + "</strong>. "
                                + "O convite serve <strong style=\"color:" + TINTA + ";\">uma vez</strong> "
                                + "e expira " + escapar(validade) + "."
                                + "</p>"
                                + botao(link, "Aceitar o convite")
                                + "<p style=\"margin:24px 0 6px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA + ";\">"
                                + "Se o botão não funcionar, copia este endereço para o browser:"
                                + "</p>"
                                + "<p style=\"margin:0 0 16px;font-size:12px;line-height:1.5;word-break:break-all;\">"
                                + "<a href=\"" + escapar(link) + "\" style=\"color:" + SINAL + ";text-decoration:none;\">"
                                + escapar(link) + "</a>"
                                + "</p>"
                                + "<p style=\"margin:0;font-size:12px;line-height:1.5;color:" + TINTA_FRACA + ";\">"
                                + "Já tens conta na Quota? O mesmo link junta esta equipa a essa conta, "
                                + "sem criares um segundo início de sessão."
                                + "</p>"),
                "Se isto não te diz respeito, ignora esta mensagem. Sem carregares no link "
                        + "não fica nada em teu nome.");

        return new Mensagem(assunto, texto, html);
    }

    /**
     * O que alguém escreveu no formulário de contacto, a caminho de quem dá
     * apoio.
     *
     * <p>Ao contrário das outras, esta mensagem não é para um utilizador: é
     * para a caixa de correio do suporte. Por isso não tem botão nem link para
     * carregar — leva o que interessa a quem vai responder (quem escreveu, de
     * que endereço, e o texto tal e qual), e a resposta sai por "Responder",
     * que o {@code responderA} do envio aponta a quem escreveu.
     *
     * <p>O texto da pessoa vai dentro de um {@code <pre>} para as mudanças de
     * linha que ela escreveu continuarem lá. Passa pelo {@code escapar} como
     * tudo o resto: é texto de fora, e sem isso um {@code <script>} escrito no
     * formulário chegava inteiro a quem abrisse o email.
     */
    public static Mensagem mensagemDeSuporte(String nome, String email, String assunto, String mensagem) {
        String assuntoEmail = "[Suporte] " + assunto;

        String texto = "Mensagem do formulário de contacto da Quota.\n\n"
                + "De: " + nome + " <" + email + ">\n"
                + "Assunto: " + assunto + "\n\n"
                + mensagem + "\n\n"
                + "-- \n"
                + "Responde a esta mensagem para responder diretamente a quem escreveu.\n";

        String html = pagina(
                "Mensagem de " + nome + ": " + assunto,
                bloco(
                        "<p style=\"margin:0 0 8px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA
                                + ";text-transform:uppercase;letter-spacing:0.08em;\">"
                                + "Formulário de contacto"
                                + "</p>"
                                + "<p style=\"margin:0 0 4px;font-size:15px;line-height:1.55;color:" + TINTA + ";\">"
                                + "<strong>" + escapar(nome) + "</strong>"
                                + "</p>"
                                + "<p style=\"margin:0 0 20px;font-size:13px;line-height:1.5;\">"
                                + "<a href=\"mailto:" + escapar(email) + "\" style=\"color:" + SINAL
                                + ";text-decoration:none;\">" + escapar(email) + "</a>"
                                + "</p>"
                                + "<p style=\"margin:0 0 6px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA + ";\">"
                                + "Assunto"
                                + "</p>"
                                + "<p style=\"margin:0 0 20px;font-size:15px;line-height:1.55;color:" + TINTA + ";\">"
                                + escapar(assunto)
                                + "</p>"
                                + "<p style=\"margin:0 0 6px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA + ";\">"
                                + "Mensagem"
                                + "</p>"
                                + "<pre style=\"margin:0;font-family:" + LETRA + ";font-size:15px;"
                                + "line-height:1.55;color:" + TINTA_MEDIA + ";white-space:pre-wrap;"
                                + "word-break:break-word;\">"
                                + escapar(mensagem)
                                + "</pre>"),
                "Responde a esta mensagem para responderes diretamente a quem escreveu.");

        return new Mensagem(assuntoEmail, texto, html);
    }

    /**
     * O invólucro: fundo claro, cartão escuro com a régua de sinal no topo, a
     * marca, o conteúdo e o rodapé.
     *
     * <p>O texto de pré-visualização é o que os clientes mostram na lista, a
     * seguir ao assunto. Sem ele apanham a primeira linha do corpo, que aqui
     * seria "Olá fulano" e não diz nada a quem está a decidir se abre.
     */
    private static String pagina(String previsualizacao, String conteudo, String rodape) {
        return "<!doctype html><html lang=\"pt\"><head>"
                + "<meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<meta name=\"color-scheme\" content=\"light dark\">"
                + "<meta name=\"supported-color-schemes\" content=\"light dark\">"
                + "<title>Quota</title>"
                + "</head>"
                + "<body style=\"margin:0;padding:0;background:" + FUNDO + ";\">"

                // Fora do ecrã, mas lido pelo cliente para a pré-visualização.
                + "<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;\">"
                + escapar(previsualizacao)
                + "</div>"

                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\""
                + " style=\"background:" + FUNDO + ";\">"
                + "<tr><td align=\"center\" style=\"padding:32px 16px;\">"

                + "<table role=\"presentation\" width=\"480\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\""
                + " style=\"width:480px;max-width:100%;background:" + CARTAO + ";border-radius:6px;\">"

                // A régua de sinal, a única coisa gritada na mensagem inteira.
                + "<tr><td style=\"background:" + SINAL + ";height:3px;line-height:3px;font-size:0;"
                + "border-radius:6px 6px 0 0;\">&nbsp;</td></tr>"

                + "<tr><td style=\"padding:32px 32px 0;\" align=\"center\">" + marca() + "</td></tr>"
                + "<tr><td style=\"padding:28px 32px 0;\">" + conteudo + "</td></tr>"

                + "<tr><td style=\"padding:28px 32px 32px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">"
                + "<tr><td style=\"border-top:1px solid " + REGUA + ";padding-top:16px;"
                + "font-family:" + LETRA + ";font-size:12px;line-height:1.5;color:" + TINTA_FRACA + ";\">"
                + escapar(rodape)
                + "</td></tr></table>"
                + "</td></tr>"

                + "</table>"

                + "<p style=\"margin:16px 0 0;font-family:" + LETRA + ";font-size:11px;color:#8b939d;\">"
                + "Quota &middot; gestão de ligas amadoras"
                + "</p>"

                + "</td></tr></table>"
                + "</body></html>";
    }

    /**
     * O emblema e o nome. O anel com o arco laranja da aplicação não sobrevive
     * a um email (SVG é ignorado, PNG é bloqueado até se autorizarem imagens),
     * por isso fica um anel desenhado com bordas: um círculo com o topo em
     * laranja e o resto apagado, que é a mesma ideia.
     */
    private static String marca() {
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>"
                + "<td align=\"center\">"
                + "<div style=\"width:34px;height:34px;border-radius:50%;"
                + "border:3px solid " + REGUA + ";border-top-color:" + SINAL + ";"
                + "font-size:0;line-height:0;\">&nbsp;</div>"
                + "<div style=\"font-family:" + LETRA_ESTREITA + ";font-size:19px;font-weight:bold;"
                + "letter-spacing:1.5px;color:" + TINTA + ";padding-top:12px;\">QUOTA</div>"
                + "<div style=\"font-family:" + LETRA_ESTREITA + ";font-size:11px;letter-spacing:2.5px;"
                + "color:" + TINTA_FRACA + ";padding-top:5px;\">SISTEMA DE GEST&Atilde;O</div>"
                + "</td></tr></table>";
    }

    private static String bloco(String html) {
        return "<div style=\"font-family:" + LETRA + ";\">" + html + "</div>";
    }

    /**
     * Botão à prova de Outlook: o fundo está na célula da tabela, não no
     * {@code <a>}. O Outlook desenha com o motor do Word e ignora padding e
     * background num {@code <a>}, o que dava um link azul sublinhado onde devia
     * estar um botão laranja.
     */
    private static String botao(String link, String texto) {
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\">"
                + "<tr><td align=\"center\" bgcolor=\"" + SINAL + "\""
                + " style=\"background:" + SINAL + ";border-radius:4px;\">"
                + "<a href=\"" + escapar(link) + "\""
                + " style=\"display:block;padding:14px 24px;font-family:" + LETRA_ESTREITA + ";"
                + "font-size:16px;font-weight:bold;letter-spacing:0.3px;color:#14150f;"
                + "text-decoration:none;\">"
                + escapar(texto)
                + "</a></td></tr></table>";
    }

    /**
     * O aviso ao treinador de que saiu um bloco novo para a equipa dele.
     *
     * <p>Diz três coisas, por esta ordem: o que é o bloco, quanto é, e quanto a
     * equipa deve no total. A última é a que interessa para pagar, e é a que
     * o assunto leva. Um acerto negativo (um crédito) diz-se como tal, e não
     * como "deves -1,50 €".
     *
     * <p>{@code comoPagar} são as instruções que o gestor deixou na liga (IBAN,
     * MB Way), ou nulo; {@code linkConta} é onde se desligam estes avisos — tem
     * de estar em todos, porque é a pessoa, e não o gestor, quem decide se os
     * quer receber.
     */
    public static Mensagem avisoDeBloco(String nomeTreinador, String nomeEquipa, String nomeLiga,
                                        String nomeBloco, BigDecimal valor, BigDecimal totalPendente,
                                        String comoPagar, String linkDividas, String linkConta) {
        boolean credito = valor.signum() < 0;
        String assunto = nomeLiga + ": " + (totalPendente.signum() > 0
                ? nomeEquipa + " deve " + euros(totalPendente)
                : nomeBloco + " lançado para " + nomeEquipa);
        String frase = credito
                ? "Foi lançado um acerto a favor de " + nomeEquipa + ": " + nomeBloco + ", " + euros(valor.negate())
                        + " a descontar no que a equipa deve."
                : "Foi lançado um bloco novo para " + nomeEquipa + ": " + nomeBloco + ", " + euros(valor) + ".";

        String texto = "Olá " + nomeTreinador + ",\n\n"
                + frase + "\n"
                + linhaDoTotal(totalPendente) + "\n"
                + (comoPagar == null || comoPagar.isBlank() ? "" : "\nComo pagar:\n" + comoPagar + "\n")
                + "\nVê o detalhe em " + linkDividas + "\n\n"
                + rodapeDeAviso(nomeLiga, linkConta) + "\n";

        String html = pagina(
                frase,
                bloco(paragrafo("Olá " + escapar(nomeTreinador) + ",", TINTA)
                        + paragrafo(escapar(frase), TINTA_MEDIA)
                        + total(totalPendente)
                        + comoPagarHtml(comoPagar)
                        + botao(linkDividas, "Ver as minhas dívidas")),
                rodapeDeAviso(nomeLiga, linkConta));

        return new Mensagem(assunto, texto, html);
    }

    /**
     * O lembrete que o gestor pede com "Lembrar quem deve": só o total, que é
     * o que há a pagar. Não repete os blocos um a um: estão a um clique.
     */
    public static Mensagem lembreteDeDivida(String nomeTreinador, String nomeEquipa, String nomeLiga,
                                            String nomeGestor, BigDecimal totalPendente,
                                            String comoPagar, String linkDividas, String linkConta) {
        String assunto = nomeLiga + ": lembrete, " + nomeEquipa + " deve " + euros(totalPendente);
        String frase = nomeGestor + " pediu para te lembrar do que " + nomeEquipa + " ainda tem por pagar na "
                + nomeLiga + ".";

        String texto = "Olá " + nomeTreinador + ",\n\n"
                + frase + "\n"
                + linhaDoTotal(totalPendente) + "\n"
                + (comoPagar == null || comoPagar.isBlank() ? "" : "\nComo pagar:\n" + comoPagar + "\n")
                + "\nVê o detalhe em " + linkDividas + "\n\n"
                + rodapeDeAviso(nomeLiga, linkConta) + "\n";

        String html = pagina(
                frase,
                bloco(paragrafo("Olá " + escapar(nomeTreinador) + ",", TINTA)
                        + paragrafo(escapar(frase), TINTA_MEDIA)
                        + total(totalPendente)
                        + comoPagarHtml(comoPagar)
                        + botao(linkDividas, "Ver as minhas dívidas")),
                rodapeDeAviso(nomeLiga, linkConta));

        return new Mensagem(assunto, texto, html);
    }

    /**
     * Ao gestor: um treinador diz que pagou. É só um aviso, e o email di-lo:
     * o dinheiro não conta como recebido até o gestor confirmar na aba
     * Dívidas.
     */
    public static Mensagem pagamentoAvisado(String nomeGestor, String nomeTreinador, String nomeEquipa,
                                            String nomeLiga, BigDecimal valor, int blocos,
                                            String linkPainel, String linkConta) {
        String assunto = nomeLiga + ": " + nomeEquipa + " diz que pagou " + euros(valor);
        String frase = nomeTreinador + ", treinador de " + nomeEquipa + ", diz que pagou "
                + (blocos == 1 ? "1 bloco" : blocos + " blocos") + " na " + nomeLiga + ".";
        String depois = "Quando confirmares que o dinheiro chegou, marca-os como pagos na aba Dívidas. "
                + "Se não chegou, carrega em \"Não recebi\".";
        String rodape = "Recebes isto porque geres a " + nomeLiga + " e tens os avisos por email ligados. "
                + "Para deixares de os receber, desliga-os na liga ou na tua conta: " + linkConta;

        String texto = "Olá " + nomeGestor + ",\n\n" + frase + "\n"
                + "Valor: " + euros(valor) + ".\n\n" + depois + "\n\n" + linkPainel + "\n\n" + rodape + "\n";
        String html = pagina(
                frase,
                bloco(paragrafo("Olá " + escapar(nomeGestor) + ",", TINTA)
                        + paragrafo(escapar(frase), TINTA_MEDIA)
                        + "<p style=\"margin:8px 0 4px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA
                        + ";text-transform:uppercase;letter-spacing:0.08em;\">Diz que pagou</p>"
                        + "<p style=\"margin:0 0 24px;font-family:" + LETRA_ESTREITA + ";font-size:30px;"
                        + "font-weight:bold;line-height:1.2;color:" + TINTA + ";\">" + escapar(euros(valor)) + "</p>"
                        + paragrafo(escapar(depois), TINTA_MEDIA)
                        + botao(linkPainel, "Abrir o Quota")),
                rodape);
        return new Mensagem(assunto, texto, html);
    }

    private static String linhaDoTotal(BigDecimal totalPendente) {
        if (totalPendente.signum() < 0) {
            return "A tua equipa tem " + euros(totalPendente.negate()) + " de crédito na liga.";
        }
        return "Total por pagar: " + euros(totalPendente) + ".";
    }

    private static String rodapeDeAviso(String nomeLiga, String linkConta) {
        return "Recebes isto porque treinas uma equipa na " + nomeLiga + ". "
                + "Para deixares de receber avisos por email, desliga-os na tua conta: " + linkConta;
    }

    private static String paragrafo(String htmlJaEscapado, String cor) {
        return "<p style=\"margin:0 0 16px;font-size:15px;line-height:1.55;color:" + cor + ";\">"
                + htmlJaEscapado + "</p>";
    }

    /** O número grande: é a única coisa que a pessoa precisa de ver de relance. */
    private static String total(BigDecimal totalPendente) {
        boolean credito = totalPendente.signum() < 0;
        return "<p style=\"margin:8px 0 4px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA
                + ";text-transform:uppercase;letter-spacing:0.08em;\">"
                + (credito ? "Crédito da equipa" : "Total por pagar")
                + "</p>"
                + "<p style=\"margin:0 0 24px;font-family:" + LETRA_ESTREITA + ";font-size:30px;font-weight:bold;"
                + "line-height:1.2;color:" + TINTA + ";\">"
                + escapar(euros(credito ? totalPendente.negate() : totalPendente))
                + "</p>";
    }

    private static String comoPagarHtml(String comoPagar) {
        if (comoPagar == null || comoPagar.isBlank()) {
            return "";
        }
        return "<p style=\"margin:0 0 6px;font-size:12px;line-height:1.5;color:" + TINTA_FRACA
                + ";text-transform:uppercase;letter-spacing:0.08em;\">Como pagar</p>"
                + "<pre style=\"margin:0 0 24px;font-family:" + LETRA + ";font-size:14px;line-height:1.55;"
                + "color:" + TINTA_MEDIA + ";white-space:pre-wrap;word-break:break-word;\">"
                + escapar(comoPagar)
                + "</pre>";
    }

    /** "4,50 €", como se escreve em Portugal. */
    public static String euros(BigDecimal valor) {
        return String.format(Locale.forLanguageTag("pt-PT"), "%.2f €", valor);
    }

    /**
     * O nome vem do que a pessoa escreveu no registo, e vai para dentro de
     * HTML. Sem escapar, um nome com {@code <} ou {@code "} desfazia a
     * mensagem, e é o género de coisa que só se descobre no dia em que alguém
     * se chama qualquer coisa com um sinal desses.
     */
    static String escapar(String valor) {
        if (valor == null) {
            return "";
        }
        return valor.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
