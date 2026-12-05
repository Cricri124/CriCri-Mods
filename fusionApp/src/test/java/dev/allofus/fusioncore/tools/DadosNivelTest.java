package dev.allofus.fusioncore.tools;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** JVM, sem emulador, conta real ou rede. Os nomes vêm do contrato do servidor. */
@RunWith(RobolectricTestRunner.class)
@Config(manifest = Config.NONE, sdk = 35)
public class DadosNivelTest {
    @Test public void usaLimitesAbsolutosEnviadosPeloServidor() throws Exception {
        DadosNivel d = new DadosNivel("{\"nivel\":4,\"xp\":1250,\"xpDoNivel\":1000,\"xpDoProximo\":1500}");
        assertTrue(d.temProgresso());
        assertEquals(250, d.xpNesteNivel());
        assertEquals(500, d.tamanhoDoNivel());
        assertEquals(500, d.progresso());
    }
    @Test public void daSemanaEhRankingDoMesComoNoServidor() throws Exception {
        DadosNivel d = new DadosNivel("{\"ranking\":{\"deSempre\":9,\"daSemana\":3}}");
        assertEquals(Long.valueOf(9), d.rankingGeral);
        assertEquals(Long.valueOf(3), d.rankingDoMes);
    }
    @Test public void ausenciaNaoViraZeroNemNivelUm() throws Exception {
        DadosNivel d = new DadosNivel("{\"nivel\":null,\"numeros\":null,\"ranking\":{\"daSemana\":null}}");
        assertNull(d.nivel); assertNull(d.xp); assertNull(d.rankingDoMes); assertFalse(d.temProgresso());
        DadosNivel zero = new DadosNivel("{\"nivel\":1,\"xp\":0,\"xpDoNivel\":0,\"xpDoProximo\":100}");
        assertEquals(Long.valueOf(0), zero.xp); assertTrue(zero.temProgresso()); assertEquals(0, zero.progresso());
    }
    @Test public void limitesInvalidosNaoCriamBarraOuDivisaoPorZero() throws Exception {
        for (String limites : new String[]{"\"xpDoNivel\":100,\"xpDoProximo\":100", "\"xpDoNivel\":200,\"xpDoProximo\":100", "\"xpDoNivel\":200,\"xpDoProximo\":300", "\"xpDoNivel\":0"}) {
            DadosNivel d = new DadosNivel("{\"xp\":150," + limites + "}");
            assertFalse(d.temProgresso()); assertEquals(0, d.progresso());
        }
    }
    @Test public void progressoNaoPassaDaBarraNemEstouraInteiro() throws Exception {
        DadosNivel d = new DadosNivel("{\"xp\":8000000000,\"xpDoNivel\":1000000000,\"xpDoProximo\":5000000000}");
        assertEquals(1000, d.progresso());
        assertEquals(4000000000L, d.xpNesteNivel());
    }
    @Test public void numeroMalformadoNaoViraDadoValido() throws Exception {
        JSONObject j = new JSONObject("{\"texto\":\"12\",\"negativo\":-1,\"fracao\":2.5,\"zero\":0,\"grande\":1e30}");
        assertNull(DadosNivel.inteiro(j,"texto")); assertNull(DadosNivel.inteiro(j,"negativo"));
        assertNull(DadosNivel.inteiro(j,"fracao")); assertNull(DadosNivel.inteiro(j,"grande"));
        assertNull(DadosNivel.positivo(j,"zero")); assertEquals(Long.valueOf(0),DadosNivel.inteiro(j,"zero"));
    }
    @Test public void pontosDaFilaPodemSerFracionariosESemCampoSaoAusentes() throws Exception {
        JSONObject f = new JSONObject("{\"pontos\":2.5,\"chance\":0.25}");
        assertEquals(Double.valueOf(2.5),DadosNivel.numero(f,"pontos"));
        assertEquals(Double.valueOf(.25),DadosNivel.numero(f,"chance"));
        assertNull(DadosNivel.numero(new JSONObject(),"pontos"));
    }
    @Test public void textoNuloNaoViraPalavraNullEControlesNaoVaoParaTela() throws Exception {
        assertEquals("",DadosNivel.texto(new JSONObject("{\"nick\":null}"),"nick"));
        assertEquals("Cri Cri",DadosNivel.limpo("Cri\nCri"));
        assertEquals("<b>CriCri</b>",DadosNivel.texto(new JSONObject("{\"nick\":\"<b>CriCri</b>\"}"),"nick"));
    }
}
