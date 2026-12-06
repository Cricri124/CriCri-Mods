package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import java.util.List;

/** (06/12) O link da fila da live: o código que o app aceita e o passo a passo (o que falta e quando entra sozinho). */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35)
public class LinkDaFilaTest {
    private static final String CODIGO = "ab2cd3ef";

    @Test
    public void aceitaOLinkDoAppEODoSite() {
        assertEquals(CODIGO, LinkDaFila.codigoDoLink(Uri.parse("cricrimods://fila/" + CODIGO)));
        assertEquals(CODIGO, LinkDaFila.codigoDoLink(Uri.parse("cricrimods://fila/AB2CD3EF")));
        assertEquals(CODIGO, LinkDaFila.codigoDoLink(Uri.parse("https://" + LinkDaFila.hostDoSite() + "/f/" + CODIGO)));
    }

    @Test
    public void recusaLinkEstranho() {
        assertNull(LinkDaFila.codigoDoLink(null));
        assertNull(LinkDaFila.codigoDoLink(Uri.parse("cricrimods://jogar")));
        assertNull(LinkDaFila.codigoDoLink(Uri.parse("cricrimods://fila/curto")));
        assertNull(LinkDaFila.codigoDoLink(Uri.parse("cricrimods://fila/ab2cd3e0")));   // 0 não é das letras
        assertNull(LinkDaFila.codigoDoLink(Uri.parse("cricrimods://fila/" + CODIGO + "/mais")));
        assertNull(LinkDaFila.codigoDoLink(Uri.parse("https://golpe.example/f/" + CODIGO)));
        assertNull(LinkDaFila.codigoDoLink(Uri.parse("http://" + LinkDaFila.hostDoSite() + "/f/" + CODIGO)));
        assertNull(LinkDaFila.codigoDoLink(Uri.parse("https://" + LinkDaFila.hostDoSite() + "/conta/" + CODIGO)));
    }

    private static LinkDaFila.Info fila(int status, boolean comChave, String json) throws Exception {
        return new LinkDaFila.Info(status, comChave, json == null ? null : new JSONObject(json));
    }

    private static PassosDaFila.Estado tudoCerto() throws Exception {
        PassosDaFila.Estado e = new PassosDaFila.Estado();
        e.temJogo = true;
        e.temChave = true;
        e.twitchLigada = true;
        e.fila = fila(200, true, "{\"nick\":\"Cris\",\"aberta\":true,\"naFila\":3,\"id\":\"x\",\"twitchLigada\":true}");
        return e;
    }

    @Test
    public void comTudoCertoEntraSozinho() throws Exception {
        PassosDaFila.Estado e = tudoCerto();
        assertTrue(PassosDaFila.pronto(e));
        assertNull(PassosDaFila.primeiroQueFalta(PassosDaFila.calcular(e)));
    }

    @Test
    public void semAContaATwitchEsperaEOPrimeiroQueFaltaEAConta() throws Exception {
        PassosDaFila.Estado e = tudoCerto();
        e.temChave = false;
        e.twitchLigada = null;
        e.fila = fila(200, false, "{\"nick\":\"Cris\",\"aberta\":true,\"naFila\":3}");
        List<PassosDaFila.Passo> passos = PassosDaFila.calcular(e);
        assertFalse(PassosDaFila.pronto(e));
        assertEquals(PassosDaFila.Id.CONTA, PassosDaFila.primeiroQueFalta(passos).id);
        assertEquals(PassosDaFila.Situacao.DEPOIS, achar(passos, PassosDaFila.Id.TWITCH).situacao);
    }

    @Test
    public void semATwitchFaltaATwitchComBotao() throws Exception {
        PassosDaFila.Estado e = tudoCerto();
        e.twitchLigada = false;
        assertFalse(PassosDaFila.pronto(e));
        assertEquals(PassosDaFila.Id.TWITCH, PassosDaFila.primeiroQueFalta(PassosDaFila.calcular(e)).id);
    }

    @Test
    public void filaFechadaOuLinkVelhoNaoEntra() throws Exception {
        PassosDaFila.Estado e = tudoCerto();
        e.fila = fila(200, true, "{\"nick\":\"Cris\",\"aberta\":false,\"twitchLigada\":true}");
        assertFalse(PassosDaFila.pronto(e));
        assertEquals(PassosDaFila.Situacao.ESPERA, achar(PassosDaFila.calcular(e), PassosDaFila.Id.FILA).situacao);

        e.fila = fila(404, true, null);
        assertTrue(e.fila.naoVale());
        assertFalse(PassosDaFila.pronto(e));
    }

    @Test
    public void oDonoNaoEntraNaPropriaFila() throws Exception {
        PassosDaFila.Estado e = tudoCerto();
        e.fila = fila(200, true, "{\"nick\":\"Cris\",\"aberta\":true,\"euDono\":true,\"twitchLigada\":true}");
        assertFalse(PassosDaFila.pronto(e));
    }

    @Test
    public void avisosNaoSeguramAEntrada() throws Exception {
        PassosDaFila.Estado e = tudoCerto();
        e.appComVersaoNova = true;
        e.modsConferidos = false;
        e.janelinhaPermitida = false;
        List<PassosDaFila.Passo> passos = PassosDaFila.calcular(e);
        assertEquals(PassosDaFila.Situacao.AVISO, achar(passos, PassosDaFila.Id.APP).situacao);
        assertEquals(PassosDaFila.Situacao.AVISO, achar(passos, PassosDaFila.Id.JANELINHA).situacao);
        assertTrue(PassosDaFila.pronto(e));
    }

    @Test
    public void semJogoOuModDesligadoOuLoginVencidoFalta() throws Exception {
        PassosDaFila.Estado e = tudoCerto();
        e.temJogo = false;
        assertEquals(PassosDaFila.Id.JOGO, PassosDaFila.primeiroQueFalta(PassosDaFila.calcular(e)).id);
        e = tudoCerto();
        e.modServidorLigado = false;
        assertEquals(PassosDaFila.Id.MOD, PassosDaFila.primeiroQueFalta(PassosDaFila.calcular(e)).id);
        e = tudoCerto();
        e.loginVencido = true;
        assertEquals(PassosDaFila.Id.LOGIN, PassosDaFila.primeiroQueFalta(PassosDaFila.calcular(e)).id);
    }

    @Test
    public void semRespostaDoServidorPedeParaTentarDeNovo() throws Exception {
        PassosDaFila.Estado e = tudoCerto();
        e.twitchLigada = null;
        e.fila = fila(0, true, null);
        List<PassosDaFila.Passo> passos = PassosDaFila.calcular(e);
        assertEquals(PassosDaFila.Situacao.FALTA, achar(passos, PassosDaFila.Id.FILA).situacao);
        assertEquals(PassosDaFila.Situacao.CONFERINDO, achar(passos, PassosDaFila.Id.TWITCH).situacao);
        assertFalse(PassosDaFila.pronto(e));
    }

    // ---- (06/12, achado da segurança) só o App Link verificado ou um toque na folha entra sozinho ----

    @Test
    public void oEsquemaProprioEOLinkSemVerificarNuncaSaoConfiaveis() {
        Context c = ApplicationProvider.getApplicationContext();
        assertFalse(LinkDaFila.linkVerificado(c, Uri.parse("cricrimods://fila/" + CODIGO)));
        assertFalse(LinkDaFila.linkVerificado(c, Uri.parse("https://" + LinkDaFila.hostDoSite() + ":22034/f/" + CODIGO)));
        assertFalse(LinkDaFila.linkVerificado(c, Uri.parse("https://outro.site/f/" + CODIGO)));
        assertFalse(LinkDaFila.linkVerificado(c, Uri.parse("http://" + LinkDaFila.hostDoSite() + "/f/" + CODIGO)));
        assertFalse(LinkDaFila.linkVerificado(c, null));
        // o https certo, mas o Android não verificou o site para este app (aqui, no teste): também pede o toque
        assertFalse(LinkDaFila.linkVerificado(c, Uri.parse("https://" + LinkDaFila.hostDoSite() + "/f/" + CODIGO)));
    }

    @Test
    public void aPermissaoDeEntrarSozinhoEDoLinkGuardadoESoDele() {
        Context c = ApplicationProvider.getApplicationContext();
        LinkDaFila.esquecer(c);
        LinkDaFila.guardar(c, CODIGO);
        assertFalse(LinkDaFila.automaticoPermitido(c, CODIGO));
        LinkDaFila.permitirAutomatico(c, CODIGO);
        assertTrue(LinkDaFila.automaticoPermitido(c, CODIGO));
        LinkDaFila.guardar(c, CODIGO);   // voltar do navegador com o mesmo link mantém
        assertTrue(LinkDaFila.automaticoPermitido(c, CODIGO));
        assertFalse(LinkDaFila.automaticoPermitido(c, "zz9yy8xx"));
        LinkDaFila.guardar(c, "zz9yy8xx");   // outro link não herda
        assertFalse(LinkDaFila.automaticoPermitido(c, "zz9yy8xx"));
        LinkDaFila.guardar(c, CODIGO);
        assertFalse(LinkDaFila.automaticoPermitido(c, CODIGO));
        LinkDaFila.permitirAutomatico(c, CODIGO);
        LinkDaFila.esquecer(c);              // "Agora não"
        assertFalse(LinkDaFila.automaticoPermitido(c, CODIGO));
        LinkDaFila.permitirAutomatico(c, "não é código");
        assertFalse(LinkDaFila.automaticoPermitido(c, "não é código"));
    }

    @Test
    public void oLinkDoEsquemaProprioAbreAFolhaSemPermitirEntrarSozinho() {
        Context c = ApplicationProvider.getApplicationContext();
        LinkDaFila.esquecer(c);
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("cricrimods://fila/" + CODIGO));
        dev.allofus.fusioncore.LinkDaFilaActivity a =
                Robolectric.buildActivity(dev.allofus.fusioncore.LinkDaFilaActivity.class, link).create().get();
        Intent proxima = ((org.robolectric.shadows.ShadowActivity) org.robolectric.shadow.api.Shadow.extract(a)).getNextStartedActivity();
        assertEquals(dev.allofus.fusioncore.SelectorActivity.class.getName(), proxima.getComponent().getClassName());
        assertEquals(CODIGO, proxima.getStringExtra(dev.allofus.fusioncore.SelectorActivity.EXTRA_LINK_DA_FILA));
        assertEquals(CODIGO, LinkDaFila.guardado(c));
        assertFalse(LinkDaFila.automaticoPermitido(c, CODIGO));
    }

    private static PassosDaFila.Passo achar(List<PassosDaFila.Passo> passos, PassosDaFila.Id id) {
        for (PassosDaFila.Passo p : passos) if (p.id == id) return p;
        throw new AssertionError("sem o passo " + id);
    }
}
