package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import dev.allofus.fusioncore.tools.PedidoDeAvaliacao;

/** (06/12) When the app asks for a rating: only after good moments, never after an error, at most once every 30 days. */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35)
public class PedidoDeAvaliacaoTest {
    private static final long MIN = 60 * 1000L, DIA = 24 * 60 * MIN;
    private Context ctx;
    private SharedPreferences p;

    @Before
    public void preparar() {
        ctx = ApplicationProvider.getApplicationContext();
        p = ctx.getSharedPreferences("cricri_avaliacao", Context.MODE_PRIVATE);
        p.edit().clear().commit();
    }

    /** One game session that lasted `minutos`, ended now. */
    private void sessao(int minutos, boolean teveErro) {
        long agora = System.currentTimeMillis();
        p.edit().putLong("sessao_inicio", agora - minutos * MIN).putLong("sessao_sinal", agora).commit();
        PedidoDeAvaliacao.fecharSessao(ctx, teveErro);
    }

    @Test
    public void primeiraAbertura_naoPede() {
        assumeTrue(PedidoDeAvaliacao.daPlay());
        assertFalse(PedidoDeAvaliacao.horaDePedir(ctx, false));
    }

    @Test
    public void tresSessoesLongas_pede_masSessaoCurtaNaoConta() {
        assumeTrue(PedidoDeAvaliacao.daPlay());
        sessao(15, false);
        sessao(3, false);    // too short
        sessao(12, false);
        assertFalse("só 2 sessões boas", PedidoDeAvaliacao.horaDePedir(ctx, false));
        sessao(40, false);
        assertTrue(PedidoDeAvaliacao.horaDePedir(ctx, false));
    }

    @Test
    public void sessaoQueTerminouEmErro_naoConta_eComErroNuncaPede() {
        assumeTrue(PedidoDeAvaliacao.daPlay());
        sessao(30, false);
        sessao(30, false);
        sessao(30, true);    // the game closed by itself
        assertFalse(PedidoDeAvaliacao.horaDePedir(ctx, false));
        sessao(30, false);
        assertTrue(PedidoDeAvaliacao.horaDePedir(ctx, false));
        assertFalse("logo depois de um erro, nunca", PedidoDeAvaliacao.horaDePedir(ctx, true));
    }

    @Test
    public void replayExportado_pede() {
        assumeTrue(PedidoDeAvaliacao.daPlay());
        PedidoDeAvaliacao.videoExportado(ctx);
        assertTrue(PedidoDeAvaliacao.horaDePedir(ctx, false));
    }

    @Test
    public void depoisDePedir_esperaTrintaDias_eContaDeNovo() {
        assumeTrue(PedidoDeAvaliacao.daPlay());
        PedidoDeAvaliacao.videoExportado(ctx);
        PedidoDeAvaliacao.marcarPedido(ctx);
        PedidoDeAvaliacao.videoExportado(ctx);
        sessao(30, false); sessao(30, false); sessao(30, false);
        assertFalse("menos de 30 dias", PedidoDeAvaliacao.horaDePedir(ctx, false));

        p.edit().putLong("pediu_em", System.currentTimeMillis() - 31 * DIA).commit();
        assertTrue("30 dias depois, com momentos bons de novo", PedidoDeAvaliacao.horaDePedir(ctx, false));

        PedidoDeAvaliacao.marcarPedido(ctx);
        p.edit().putLong("pediu_em", System.currentTimeMillis() - 31 * DIA).commit();
        assertFalse("30 dias depois, mas sem momento bom novo", PedidoDeAvaliacao.horaDePedir(ctx, false));
    }

    @Test
    public void jogoAbriuEPausou_marcaASessao() {
        PedidoDeAvaliacao.jogoAbriu(ctx);
        long inicio = p.getLong("sessao_inicio", 0);
        assertTrue(inicio > 0);
        PedidoDeAvaliacao.jogoAbriu(ctx);   // a 2nd game screen does not restart the session
        assertEquals(inicio, p.getLong("sessao_inicio", 0));
        PedidoDeAvaliacao.jogoPausou();
        assertTrue(p.getLong("sessao_sinal", 0) >= inicio);
    }

    @Test
    public void paginaDaLoja_eDoProprioApp() {
        Intent loja = PedidoDeAvaliacao.paginaNaLoja(ctx);
        assertEquals(Intent.ACTION_VIEW, loja.getAction());
        assertEquals("market://details?id=" + ctx.getPackageName(), loja.getDataString());
        assertEquals("https://play.google.com/store/apps/details?id=" + ctx.getPackageName(),
                PedidoDeAvaliacao.paginaNaWeb(ctx).getDataString());
    }
}
