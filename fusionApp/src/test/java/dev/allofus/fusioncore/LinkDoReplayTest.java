package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import dev.allofus.fusioncore.tools.LinkDoReplay;

/**
 * (07/12, pedido do CriCri) "Ver replay" da denúncia: cricrimods://replay?t=TOKEN&s=SEGUNDO. O app só confere o formato, exige a conta
 * do CRICRI BR e entrega o pedido ao mod Replay por um arquivo privado; quem decide o acesso é o servidor.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LinkDoReplayTest {
    private static final String TOKEN = "abcDEF0123456789_-xyz";

    private Context ctx;
    private File pedido;

    @Before
    public void preparar() {
        ctx = ApplicationProvider.getApplicationContext();
        pedido = new File(ctx.getNoBackupFilesDir(), "replay-denuncia.json");
        //noinspection ResultOfMethodCallIgnored
        pedido.delete();
        dev.allofus.fusioncore.tools.ChaveBr.apagar(ctx);
    }

    @Test
    public void soLeTokenESegundoNoFormatoCerto() {
        LinkDoReplay.Pedido p = LinkDoReplay.doLink(Uri.parse("cricrimods://replay?t=" + TOKEN + "&s=754&x=ignorado"));
        assertNotNull(p);
        assertEquals(TOKEN, p.token);
        assertEquals(754, p.segundo);
        assertEquals(0, LinkDoReplay.doLink(Uri.parse("cricrimods://replay?t=" + TOKEN)).segundo);

        assertNull("token curto", LinkDoReplay.doLink(Uri.parse("cricrimods://replay?t=curto&s=1")));
        assertNull("token com caractere estranho", LinkDoReplay.doLink(Uri.parse("cricrimods://replay?t=abc%2Fdef0123456789xyz&s=1")));
        assertNull("segundo negativo", LinkDoReplay.doLink(Uri.parse("cricrimods://replay?t=" + TOKEN + "&s=-5")));
        assertNull("segundo grande demais", LinkDoReplay.doLink(Uri.parse("cricrimods://replay?t=" + TOKEN + "&s=99999")));
        assertNull("outro host", LinkDoReplay.doLink(Uri.parse("cricrimods://jogar?t=" + TOKEN)));
        assertNull("https", LinkDoReplay.doLink(Uri.parse("https://cricribr.com.br/replay?t=" + TOKEN)));
        assertNull(LinkDoReplay.doLink(null));
    }

    @Test
    public void semContaDoCricriBrNaoGuardaNadaEVaiParaAConta() {
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("cricrimods://replay?t=" + TOKEN + "&s=12"));
        LinkDoReplayActivity tela = Robolectric.buildActivity(LinkDoReplayActivity.class, link).setup().get();
        assertFalse("sem conta, nada para o mod", pedido.exists());
        Intent proxima = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertNotNull(proxima);
        assertEquals(SelectorActivity.class.getName(), proxima.getComponent().getClassName());
        assertTrue(tela.isFinishing());
    }

    @Test
    public void comContaGuardaOPedidoEAbreOJogoPeloAtalho() throws Exception {
        dev.allofus.fusioncore.tools.ChaveDeTeste.ligar();
        try {
            dev.allofus.fusioncore.tools.ChaveBr.salvar(ctx, "chave-de-teste-0123456789abcdef");
            Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("cricrimods://replay?t=" + TOKEN + "&s=12"));
            LinkDoReplayActivity tela = Robolectric.buildActivity(LinkDoReplayActivity.class, link).setup().get();
            assertTrue(pedido.isFile());
            JSONObject j = new JSONObject(new String(Files.readAllBytes(pedido.toPath()), StandardCharsets.UTF_8));
            assertEquals(1, j.getInt("v"));
            assertEquals("ver-denuncia", j.getString("acao"));
            assertEquals(TOKEN, j.getString("t"));
            assertEquals(12, j.getInt("s"));
            assertTrue(j.getLong("criadoEm") > 0);
            Intent proxima = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
            assertEquals(EntradaRapidaActivity.class.getName(), proxima.getComponent().getClassName());

            // sair da conta do CRICRI BR leva o pedido junto
            dev.allofus.fusioncore.tools.ChaveBr.apagar(ctx);
            assertFalse(pedido.exists());
        } finally {
            dev.allofus.fusioncore.tools.ChaveDeTeste.desligar();
        }
    }

    @Test
    public void noJogarOPedidoVelhoEApagado() throws Exception {
        assertTrue(LinkDoReplay.guardar(ctx, LinkDoReplay.doLink(Uri.parse("cricrimods://replay?t=" + TOKEN)), System.currentTimeMillis()));
        assertTrue(pedido.setLastModified(System.currentTimeMillis() - LinkDoReplay.VALIDADE_MS - 1000));
        LinkDoReplay.prepararJogo(ctx);
        assertFalse(pedido.exists());

        assertTrue(LinkDoReplay.guardar(ctx, LinkDoReplay.doLink(Uri.parse("cricrimods://replay?t=" + TOKEN)), System.currentTimeMillis()));
        LinkDoReplay.prepararJogo(ctx);
        assertTrue("pedido novo fica para o mod", pedido.isFile());
    }
}
