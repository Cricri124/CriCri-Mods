package dev.allofus.fusioncore.inicio;

import java.util.Locale;

import dev.allofus.fusioncore.R;

/**
 * O que a primeira tela diz agora (22/12, folha 1 aprovada pelo CriCri): o título e o texto da janela, as três luzes, o botão grande, a
 * linha embaixo dele e o que está escrito em MODS e CONTA. Só a decisão, sem Android: entra o que o app sabe ({@link Dados}), sai o que
 * mostrar. Quem pinta é {@link TelaInicial}; quem faz é o SelectorActivity, com as mesmas funções de antes.
 *
 * A ordem de quem manda na janela: sem o jogo, sem internet, a fila da live, a conta, os mods, tudo pronto.
 */
public final class EstadoDoInicio {
    public enum Situacao {
        SEM_JOGO, SEM_INTERNET, FILA_ABERTA, FILA_PAUSADA, NA_FILA, PRIMEIRA_VEZ, LOGIN_RECUSADO, LOGIN_VENCIDO, SEM_CONTA, FALTA_CONTA_BR,
        MOD_NAO_TESTADO, SEM_MODS, PRONTO
    }

    public enum Fila { NENHUMA, ABERTA, PAUSADA }

    public enum Luz { CERTO, FALTA, DESLIGADO }

    /** O botão grande. */
    public enum Grande { JOGAR, ENTRAR, INSTALAR }

    /** O botão dentro da janela. */
    public enum Acao { NENHUMA, ENTRAR_NA_FILA, VER_A_FILA, TENTAR_DE_NOVO }

    /** O link embaixo do botão grande. */
    public enum Link { NENHUM, JOGAR_SEM_CONTA, ENTRAR }

    /** A linha pequena quando o servidor não respondeu sobre a fila. */
    public enum AvisoDaFila { NENHUM, SEM_RESPOSTA, ESPERE, CONTA_CAIU }

    /** O que o app sabe. Os campos da fila só valem com a conta do CRICRI BR ligada. */
    public static final class Dados {
        public boolean temJogo, semInternet;
        public boolean loginValido, jaEntrou, loginRecusado, escolheuSemConta, contaBr;
        public String nome = "";
        /** Minutos até o login vencer; menos que {@link #AVISAR_MINUTOS} aparece no texto. */
        public long minutosDoLogin = Long.MAX_VALUE;
        public int modsLigados;
        public boolean modsTestados = true;
        public Fila fila = Fila.NENHUMA;
        public boolean aoVivo, naFila, vip, entrando;
        public int pessoasNaFila, meuLugar;
        public String dono = "";
        /** A resposta do servidor sobre a fila: 200, 401, 429... 0 = não respondeu; -1 = ainda não perguntou. */
        public int respostaDaFila = -1;
    }

    public static final int AVISAR_MINUTOS = 10;

    public final Situacao situacao;
    public final Luz jogo, conta, mods;
    public final Grande grande;
    public final Acao acao;
    public final Link link;
    public final AvisoDaFila avisoDaFila;
    /** O texto embaixo do botão grande quando não é link. */
    public final int legenda;
    public final int titulo;
    public final boolean seloDaLive, seloVip;
    private final Dados d;

    public EstadoDoInicio(Dados d) {
        this.d = d;
        situacao = situacao(d);
        jogo = d.temJogo ? Luz.CERTO : Luz.FALTA;
        // (22/12, 40208) entrou com o Google = CONTA verde, mesmo sem a conta do CRICRI BR ligada: ela liga sozinha na primeira sala do
        // CRICRI BR, e não há passo nenhum para a pessoa fazer antes de jogar (o amarelo assustava o CriCri à toa). O amarelo é só para
        // quando falta mesmo entrar: primeira vez, login vencido ou recusado.
        conta = d.loginValido ? Luz.CERTO
                : !d.loginValido && !d.jaEntrou && !d.loginRecusado && d.escolheuSemConta ? Luz.DESLIGADO : Luz.FALTA;
        // o título conta os passos ("FALTA 1 PASSO") e as luzes amarelas têm de bater com ele: mod não testado não é passo, então a luz
        // dele só fica amarela quando não falta mais nada. Sem a conta do CRICRI BR o texto da janela fala da sala do CRICRI BR, e a luz
        // do mod não disputa com ele (como antes).
        boolean faltaPasso = situacao == Situacao.SEM_JOGO || situacao == Situacao.PRIMEIRA_VEZ || situacao == Situacao.LOGIN_RECUSADO
                || situacao == Situacao.LOGIN_VENCIDO || situacao == Situacao.FALTA_CONTA_BR;
        mods = d.modsLigados == 0 ? Luz.DESLIGADO : d.modsTestados || faltaPasso ? Luz.CERTO : Luz.FALTA;
        grande = !d.temJogo ? Grande.INSTALAR
                : d.loginValido || d.jaEntrou || (d.escolheuSemConta && !d.loginRecusado) ? Grande.JOGAR : Grande.ENTRAR;
        acao = situacao == Situacao.FILA_ABERTA ? Acao.ENTRAR_NA_FILA
                : situacao == Situacao.FILA_PAUSADA ? Acao.VER_A_FILA
                : situacao == Situacao.SEM_INTERNET ? Acao.TENTAR_DE_NOVO : Acao.NENHUMA;
        link = grande == Grande.ENTRAR ? Link.JOGAR_SEM_CONTA : situacao == Situacao.SEM_CONTA ? Link.ENTRAR : Link.NENHUM;
        boolean live = situacao == Situacao.FILA_ABERTA || situacao == Situacao.FILA_PAUSADA || situacao == Situacao.NA_FILA;
        seloDaLive = live;
        seloVip = live && d.vip;
        avisoDaFila = avisoDaFila(d);
        titulo = titulo();
        legenda = legenda();
    }

    private static Situacao situacao(Dados d) {
        if (!d.temJogo) return Situacao.SEM_JOGO;
        if (d.semInternet) return Situacao.SEM_INTERNET;
        if (d.contaBr) {
            if (d.fila != Fila.NENHUMA && d.naFila) return Situacao.NA_FILA;
            if (d.fila == Fila.ABERTA) return Situacao.FILA_ABERTA;
            if (d.fila == Fila.PAUSADA) return Situacao.FILA_PAUSADA;
        }
        if (!d.loginValido) {
            if (d.loginRecusado) return Situacao.LOGIN_RECUSADO;
            if (d.jaEntrou) return Situacao.LOGIN_VENCIDO;
            return d.escolheuSemConta ? Situacao.SEM_CONTA : Situacao.PRIMEIRA_VEZ;
        }
        if (!d.contaBr) return Situacao.FALTA_CONTA_BR;
        if (d.modsLigados == 0) return Situacao.SEM_MODS;
        return d.modsTestados ? Situacao.PRONTO : Situacao.MOD_NAO_TESTADO;
    }

    private static AvisoDaFila avisoDaFila(Dados d) {
        if (!d.temJogo || d.semInternet || !d.contaBr) return AvisoDaFila.NENHUM;
        switch (d.respostaDaFila) {
            case -1:
            case 200:
            case 404:   // um servidor sem a fila da live: não há o que a pessoa fazer
                return AvisoDaFila.NENHUM;
            case 401:
            case 403:
                return AvisoDaFila.CONTA_CAIU;
            case 429:
                return AvisoDaFila.ESPERE;
            default:
                return AvisoDaFila.SEM_RESPOSTA;
        }
    }

    private int titulo() {
        switch (situacao) {
            case SEM_JOGO:
                return conta == Luz.FALTA ? R.string.inicio_falta_2 : R.string.inicio_falta_1;
            case SEM_INTERNET:
                return R.string.inicio_sem_internet;
            case FILA_ABERTA:
                return R.string.inicio_fila_abriu;
            case FILA_PAUSADA:
                return R.string.inicio_fila_pausa;
            case NA_FILA:
                return R.string.inicio_na_fila;
            case PRONTO:
                return R.string.inicio_pronto;
            case SEM_CONTA:
            case FALTA_CONTA_BR:
            case MOD_NAO_TESTADO:
            case SEM_MODS:
                return R.string.inicio_pode_jogar;
            default:
                return R.string.inicio_falta_1;
        }
    }

    private int legenda() {
        if (grande == Grande.INSTALAR) return R.string.inicio_abre_a_loja;
        switch (situacao) {
            case FILA_ABERTA:
                return R.string.inicio_sem_a_fila;
            case NA_FILA:
                return R.string.inicio_abre_e_espera;
            case LOGIN_VENCIDO:
            case LOGIN_RECUSADO:
                return R.string.inicio_abre_e_entra;
            default:
                return d.modsLigados == 0 ? R.string.inicio_abre_sem_mods : R.string.inicio_abre_com_mods;
        }
    }

    /** O texto da janela. */
    public String texto(android.content.res.Resources r) {
        switch (situacao) {
            case SEM_JOGO:
                return r.getString(R.string.inicio_texto_sem_jogo);
            case SEM_INTERNET:
                return r.getString(R.string.inicio_texto_sem_internet);
            case FILA_ABERTA: {
                String convite = ehOCriCri(d.dono) ? r.getString(R.string.inicio_comigo) : r.getString(R.string.inicio_com_criador, d.dono);
                return d.pessoasNaFila == 0 ? convite
                        : r.getQuantityString(R.plurals.inicio_esperando, d.pessoasNaFila, d.pessoasNaFila, convite);
            }
            case FILA_PAUSADA:
                return r.getString(R.string.inicio_texto_pausa);
            case NA_FILA:
                return d.fila == Fila.PAUSADA ? r.getString(R.string.inicio_texto_na_fila_pausa)
                        : d.meuLugar > 0 ? r.getString(R.string.inicio_texto_na_fila_lugar, d.meuLugar)
                        : r.getString(R.string.inicio_texto_na_fila);
            case PRIMEIRA_VEZ:
                return r.getString(R.string.inicio_texto_primeira_vez);
            case LOGIN_RECUSADO:
                return r.getString(R.string.inicio_texto_recusado);
            case LOGIN_VENCIDO:
                return r.getString(R.string.inicio_texto_vencido);
            case SEM_CONTA:
                return r.getString(R.string.inicio_texto_sem_conta);
            case FALTA_CONTA_BR:
                return r.getString(R.string.inicio_texto_falta_br);
            case MOD_NAO_TESTADO:
                return r.getString(R.string.inicio_texto_mod_nao_testado);
            case SEM_MODS:
                return r.getString(R.string.inicio_texto_sem_mods);
            default:
                if (d.nome.isEmpty()) return r.getString(R.string.inicio_texto_pronto_sem_nome);
                if (d.minutosDoLogin < AVISAR_MINUTOS) {
                    int m = (int) Math.max(1, d.minutosDoLogin);
                    return r.getQuantityString(R.plurals.inicio_texto_vence, m, d.nome, m);
                }
                return r.getString(R.string.inicio_texto_pronto, d.nome);
        }
    }

    /** Embaixo de MODS. */
    public String subMods(android.content.res.Resources r) {
        return d.modsLigados == 0 ? r.getString(R.string.inicio_nenhum_ligado)
                : d.modsLigados == 1 ? r.getString(R.string.inicio_um_ligado) : r.getString(R.string.inicio_ligados, d.modsLigados);
    }

    /** Embaixo de CONTA. */
    public String subConta(android.content.res.Resources r) {
        if (!d.loginValido) {
            return r.getString(d.loginRecusado ? R.string.inicio_conta_falta : d.jaEntrou ? R.string.inicio_conta_de_novo
                    : d.escolheuSemConta ? R.string.inicio_conta_sem : R.string.inicio_conta_falta);
        }
        // (22/12, 40208) entrou com o Google: o nome, como com tudo pronto (a conta do CRICRI BR liga sozinha na primeira sala)
        if (!d.contaBr) return d.nome.isEmpty() ? r.getString(R.string.inicio_conta_conectada) : d.nome;
        return d.nome.isEmpty() ? r.getString(R.string.inicio_conta_ok) : d.nome;
    }

    public boolean aoVivo() { return d.aoVivo; }

    public boolean entrando() { return d.entrando; }

    /** O dono da fila é o próprio CriCri ("jogar comigo") ou outro criador (o nome dele). */
    static boolean ehOCriCri(String dono) {
        return dono.trim().isEmpty() || dono.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "").startsWith("cricri");
    }
}
