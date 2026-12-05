package dev.allofus.fusioncore.tools;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static dev.allofus.fusioncore.tools.ContaNivelRepositorio.Estado.*;

@RunWith(RobolectricTestRunner.class)
@Config(manifest = Config.NONE, sdk = 35)
public class ContaNivelRepositorioTest {
    @Test public void respostasNaoSePassamPorContaOuFilaVazia() {
        assertEquals(RECUSADO,ContaNivelRepositorio.estadoHttp(401));
        assertEquals(RECUSADO,ContaNivelRepositorio.estadoHttp(403));
        assertEquals(INDISPONIVEL,ContaNivelRepositorio.estadoHttp(404));
        assertEquals(AGUARDE,ContaNivelRepositorio.estadoHttp(429));
        assertEquals(ERRO,ContaNivelRepositorio.estadoHttp(500));
        assertEquals(ERRO,ContaNivelRepositorio.estadoHttp(304)); // sem cache não é sucesso
    }
    @Test public void retryAfterTemLimitesEValorPadrao() {
        assertEquals(45000,ContaNivelRepositorio.espera("45"));
        assertEquals(1000,ContaNivelRepositorio.espera("-1"));
        assertEquals(3600000,ContaNivelRepositorio.espera("99999999"));
        assertEquals(30000,ContaNivelRepositorio.espera(null));
    }
    @Test(expected = IOException.class) public void respostaGrandeNaoEhJsonTruncado() throws Exception {
        ContaNivelRepositorio.ler(new ByteArrayInputStream(new byte[65537]));
    }
    @Test public void utf8EhPreservado() throws Exception {
        String json="{\"nick\":\"João\"}";
        assertEquals(json,ContaNivelRepositorio.ler(new ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }
    @Test public void filaVaziaPrecisaSerConfirmadaPeloServidor() throws Exception {
        assertTrue(ContaNivelRepositorio.respostaValida(ContaNivelRepositorio.Rota.FILA, new org.json.JSONObject("{\"fila\":null}")));
        assertFalse(ContaNivelRepositorio.respostaValida(ContaNivelRepositorio.Rota.FILA, new org.json.JSONObject("{}")));
        assertFalse(ContaNivelRepositorio.respostaValida(ContaNivelRepositorio.Rota.FILA, new org.json.JSONObject("{\"fila\":false}")));
        assertFalse(ContaNivelRepositorio.respostaValida(ContaNivelRepositorio.Rota.CONTA, new org.json.JSONObject("{}")));
    }
}
