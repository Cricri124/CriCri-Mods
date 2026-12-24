package dev.allofus.fusioncore.inicio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import dev.allofus.fusioncore.R;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Acao;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.AvisoDaFila;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Dados;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Fila;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Grande;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Link;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Luz;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Situacao;

/** (22/12) A decisão da primeira tela, situação por situação, sem Android. */
public class EstadoDoInicioTest {
    /** Tudo certo: jogo, Google, CRICRI BR e 7 mods. */
    private static Dados pronto() {
        Dados d = new Dados();
        d.temJogo = d.loginValido = d.jaEntrou = d.contaBr = true;
        d.nome = "Teste 1";
        d.modsLigados = 7;
        d.respostaDaFila = 200;
        return d;
    }

    private static Dados primeiraVez() {
        Dados d = new Dados();
        d.temJogo = true;
        d.modsLigados = 7;
        return d;
    }

    private static void confere(Dados d, Situacao s, int titulo, Grande g, Luz jogo, Luz conta, Luz mods) {
        EstadoDoInicio e = new EstadoDoInicio(d);
        assertEquals(s, e.situacao);
        assertEquals(titulo, e.titulo);
        assertEquals(g, e.grande);
        assertEquals(jogo, e.jogo);
        assertEquals(conta, e.conta);
        assertEquals(mods, e.mods);
    }

    // ---- (24/12) SUSPENSO DO CRICRI BR no lugar de TUDO PRONTO ----

    private static EstadoDoInicio com(EstadoDoInicio.Castigo c, java.util.function.Consumer<Dados> mais) {
        Dados d = pronto();
        d.castigo = c;
        d.faltaDoCastigo = 60_000;
        mais.accept(d);
        return new EstadoDoInicio(d);
    }

    @Test public void castigo_aJanelaEOJogar() {
        EstadoDoInicio e = com(EstadoDoInicio.Castigo.SUSPENSO, d -> { });
        assertEquals(Situacao.SUSPENSO, e.situacao);
        assertEquals(Grande.JOGAR, e.grande);
        assertEquals(R.string.castigo_outros_servidores, e.legenda);
        assertTrue(e.janelaDoCastigo());
        assertEquals(60_000, e.faltaDoCastigo());
        assertEquals(Situacao.BANIDO, com(EstadoDoInicio.Castigo.BANIDO, d -> { }).situacao);
        assertEquals(Situacao.SEM_CHAT, com(EstadoDoInicio.Castigo.SEM_CHAT, d -> { }).situacao);
        assertEquals("não impede de jogar no CRICRI BR", R.string.inicio_abre_com_mods, com(EstadoDoInicio.Castigo.SEM_CHAT, d -> { }).legenda);
        assertFalse(new EstadoDoInicio(pronto()).janelaDoCastigo());
    }

    /** O que falta para jogar vem antes: sem o jogo ou sem internet, a janela é a de sempre. E o login vencido não tira o aviso. */
    @Test public void castigo_oQueVemAntes() {
        assertEquals(Situacao.SEM_JOGO, com(EstadoDoInicio.Castigo.SUSPENSO, d -> d.temJogo = false).situacao);
        assertEquals(Situacao.SEM_INTERNET, com(EstadoDoInicio.Castigo.SUSPENSO, d -> d.semInternet = true).situacao);
        assertEquals(Situacao.SUSPENSO, com(EstadoDoInicio.Castigo.SUSPENSO, d -> d.modsLigados = 0).situacao);
    }

    /** O 401 da fila só quer dizer "a conta caiu" quando o servidor já disse que ela não está suspensa. */
    @Test public void castigo_o401DaFila() {
        assertEquals(AvisoDaFila.CONTA_CAIU, com(EstadoDoInicio.Castigo.NENHUM, d -> d.respostaDaFila = 401).avisoDaFila);
        assertEquals(AvisoDaFila.CONTA_CAIU, com(EstadoDoInicio.Castigo.SEM_CHAT, d -> d.respostaDaFila = 401).avisoDaFila);
        assertEquals(AvisoDaFila.NENHUM, com(EstadoDoInicio.Castigo.SUSPENSO, d -> d.respostaDaFila = 401).avisoDaFila);
        assertEquals(AvisoDaFila.NENHUM, com(EstadoDoInicio.Castigo.BANIDO, d -> d.respostaDaFila = 401).avisoDaFila);
        assertEquals("ainda não disse", AvisoDaFila.NENHUM, com(EstadoDoInicio.Castigo.NENHUM, d -> {
            d.respostaDaFila = 401;
            d.contaSemResposta = true;
        }).avisoDaFila);
    }

    @Test public void primeiraVez_soFaltaAConta() {
        confere(primeiraVez(), Situacao.PRIMEIRA_VEZ, R.string.inicio_falta_1, Grande.ENTRAR, Luz.CERTO, Luz.FALTA, Luz.CERTO);
        assertEquals(Link.JOGAR_SEM_CONTA, new EstadoDoInicio(primeiraVez()).link);
    }

    @Test public void tudoPronto() {
        confere(pronto(), Situacao.PRONTO, R.string.inicio_pronto, Grande.JOGAR, Luz.CERTO, Luz.CERTO, Luz.CERTO);
        EstadoDoInicio e = new EstadoDoInicio(pronto());
        assertEquals(Link.NENHUM, e.link);
        assertEquals(R.string.inicio_abre_com_mods, e.legenda);
        assertFalse(e.seloDaLive || e.seloVip);
    }

    @Test public void semOJogo_doisPassos_ouUmSeAContaJaEsta() {
        Dados d = primeiraVez();
        d.temJogo = false;
        confere(d, Situacao.SEM_JOGO, R.string.inicio_falta_2, Grande.INSTALAR, Luz.FALTA, Luz.FALTA, Luz.CERTO);
        d = pronto();
        d.temJogo = false;
        d.fila = Fila.ABERTA;
        confere(d, Situacao.SEM_JOGO, R.string.inicio_falta_1, Grande.INSTALAR, Luz.FALTA, Luz.CERTO, Luz.CERTO);
        assertEquals("sem o jogo não há fila para entrar", Acao.NENHUMA, new EstadoDoInicio(d).acao);
    }

    @Test public void escolheuSemConta_naoEhCobrado() {
        Dados d = primeiraVez();
        d.escolheuSemConta = true;
        confere(d, Situacao.SEM_CONTA, R.string.inicio_pode_jogar, Grande.JOGAR, Luz.CERTO, Luz.DESLIGADO, Luz.CERTO);
        assertEquals(Link.ENTRAR, new EstadoDoInicio(d).link);
    }

    @Test public void loginVencido_oBotaoContinuaJogar() {
        Dados d = pronto();
        d.loginValido = false;
        confere(d, Situacao.LOGIN_VENCIDO, R.string.inicio_falta_1, Grande.JOGAR, Luz.CERTO, Luz.FALTA, Luz.CERTO);
        assertEquals(R.string.inicio_abre_e_entra, new EstadoDoInicio(d).legenda);
        d.escolheuSemConta = true;   // quem já entrou uma vez continua sendo avisado
        assertEquals(Situacao.LOGIN_VENCIDO, new EstadoDoInicio(d).situacao);
    }

    @Test public void loginRecusado_pedeOGoogleDeNovo() {
        Dados d = primeiraVez();
        d.loginRecusado = true;
        d.escolheuSemConta = true;
        confere(d, Situacao.LOGIN_RECUSADO, R.string.inicio_falta_1, Grande.ENTRAR, Luz.CERTO, Luz.FALTA, Luz.CERTO);
    }

    /** (22/12, 40208) Entrou com o Google e ainda não entrou numa sala do CRICRI BR: não há passo para fazer antes de jogar (a conta do
     *  CRICRI BR liga sozinha na sala), então tudo verde e PODE JOGAR!, sem o ! amarelo que assustou o CriCri. */
    @Test public void faltaAContaDoCricriBr_entrouComOGoogle_tudoVerde() {
        Dados d = pronto();
        d.contaBr = false;
        d.fila = Fila.ABERTA;   // sem a conta, a fila não vale
        confere(d, Situacao.FALTA_CONTA_BR, R.string.inicio_pode_jogar, Grande.JOGAR, Luz.CERTO, Luz.CERTO, Luz.CERTO);
        EstadoDoInicio e = new EstadoDoInicio(d);
        assertEquals("o JOGAR sozinho, sem link embaixo", Link.NENHUM, e.link);
        assertEquals(Acao.NENHUMA, e.acao);
        assertEquals(R.string.inicio_abre_com_mods, e.legenda);
        // o login venceu ou foi recusado: aí falta mesmo entrar, e o amarelo volta
        d.loginValido = false;
        confere(d, Situacao.LOGIN_VENCIDO, R.string.inicio_falta_1, Grande.JOGAR, Luz.CERTO, Luz.FALTA, Luz.CERTO);
    }

    @Test public void mods_desligadosOuNaoTestados() {
        Dados d = pronto();
        d.modsLigados = 0;
        confere(d, Situacao.SEM_MODS, R.string.inicio_pode_jogar, Grande.JOGAR, Luz.CERTO, Luz.CERTO, Luz.DESLIGADO);
        assertEquals(R.string.inicio_abre_sem_mods, new EstadoDoInicio(d).legenda);
        d.modsLigados = 7;
        d.modsTestados = false;
        confere(d, Situacao.MOD_NAO_TESTADO, R.string.inicio_pode_jogar, Grande.JOGAR, Luz.CERTO, Luz.CERTO, Luz.FALTA);
    }

    @Test public void asLuzesAmarelasSaoOsPassosDoTitulo() {
        for (int caso = 0; caso < 128; caso++) {
            Dados d = new Dados();
            d.temJogo = (caso & 1) != 0;
            d.loginValido = (caso & 2) != 0;
            d.jaEntrou = d.loginValido || (caso & 4) != 0;
            d.escolheuSemConta = (caso & 8) != 0;
            d.contaBr = (caso & 16) != 0;
            d.modsTestados = (caso & 32) != 0;
            d.modsLigados = (caso & 64) != 0 ? 7 : 0;
            EstadoDoInicio e = new EstadoDoInicio(d);
            int amarelas = (e.jogo == Luz.FALTA ? 1 : 0) + (e.conta == Luz.FALTA ? 1 : 0) + (e.mods == Luz.FALTA ? 1 : 0);
            if (e.titulo == R.string.inicio_falta_1) assertEquals("caso " + caso, 1, amarelas);
            if (e.titulo == R.string.inicio_falta_2) assertEquals("caso " + caso, 2, amarelas);
            if (e.titulo == R.string.inicio_pronto) assertEquals("caso " + caso, 0, amarelas);
            // (22/12, 40208) PODE JOGAR! nunca vem com a CONTA amarela, e com o login valendo a CONTA é verde
            if (e.titulo == R.string.inicio_pode_jogar) assertTrue("caso " + caso, e.conta != Luz.FALTA);
            if (d.loginValido) assertEquals("caso " + caso, Luz.CERTO, e.conta);
        }
    }

    @Test public void filaAberta_oVipSoParaQuemE() {
        Dados d = pronto();
        d.fila = Fila.ABERTA;
        d.aoVivo = true;
        EstadoDoInicio e = new EstadoDoInicio(d);
        assertEquals(Situacao.FILA_ABERTA, e.situacao);
        assertEquals(Acao.ENTRAR_NA_FILA, e.acao);
        assertEquals(R.string.inicio_sem_a_fila, e.legenda);
        assertTrue(e.seloDaLive);
        assertFalse("não é VIP: nada de selo", e.seloVip);
        d.vip = true;
        assertTrue(new EstadoDoInicio(d).seloVip);
        d.fila = Fila.NENHUMA;
        assertFalse("fora da live o selo não aparece", new EstadoDoInicio(d).seloVip);
    }

    @Test public void filaAberta_comLoginVencido_aindaDaParaEntrar() {
        Dados d = pronto();
        d.loginValido = false;
        d.fila = Fila.ABERTA;
        assertEquals(Situacao.FILA_ABERTA, new EstadoDoInicio(d).situacao);
    }

    @Test public void filaEmPausa_eJaNaFila() {
        Dados d = pronto();
        d.fila = Fila.PAUSADA;
        assertEquals(Situacao.FILA_PAUSADA, new EstadoDoInicio(d).situacao);
        assertEquals("ninguém entra numa fila em pausa", Acao.VER_A_FILA, new EstadoDoInicio(d).acao);
        d.naFila = true;
        EstadoDoInicio e = new EstadoDoInicio(d);
        assertEquals(Situacao.NA_FILA, e.situacao);
        assertEquals("um botão grande só: JOGAR", Acao.NENHUMA, e.acao);
        assertEquals(R.string.inicio_abre_e_espera, e.legenda);
    }

    @Test public void semInternet_oJogarContinua() {
        Dados d = pronto();
        d.semInternet = true;
        d.fila = Fila.ABERTA;
        EstadoDoInicio e = new EstadoDoInicio(d);
        assertEquals(Situacao.SEM_INTERNET, e.situacao);
        assertEquals(Acao.TENTAR_DE_NOVO, e.acao);
        assertEquals(Grande.JOGAR, e.grande);
        assertEquals("não reclama duas vezes", AvisoDaFila.NENHUM, e.avisoDaFila);
    }

    @Test public void oServidorNaoRespondeu() {
        int[][] casos = { { 200, 0 }, { 404, 0 }, { -1, 0 }, { 0, 1 }, { 500, 1 }, { 429, 2 }, { 401, 3 }, { 403, 3 } };
        for (int[] c : casos) {
            Dados d = pronto();
            d.respostaDaFila = c[0];
            assertEquals("resposta " + c[0], AvisoDaFila.values()[c[1]], new EstadoDoInicio(d).avisoDaFila);
        }
        Dados d = pronto();
        d.contaBr = false;
        d.respostaDaFila = 401;
        assertEquals(AvisoDaFila.NENHUM, new EstadoDoInicio(d).avisoDaFila);
    }

    @Test public void comigoSoQuandoAFilaEDoCriCri() {
        for (String eu : new String[] { "", "CriCri", "cricri027", " Cri Cri ", "CRICRI²" }) assertTrue(eu, EstadoDoInicio.ehOCriCri(eu));
        for (String outro : new String[] { "Fulano", "Crica", "O CriCri falso" }) assertFalse(outro, EstadoDoInicio.ehOCriCri(outro));
    }
}
