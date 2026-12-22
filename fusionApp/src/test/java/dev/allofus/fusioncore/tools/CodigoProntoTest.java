package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivityManager;
import org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder;

import java.util.concurrent.TimeUnit;

/** A volta automática do código pronto: quando uma abertura não termina, a próxima sabe o porquê e só volta ao jeito antigo se for queda. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CodigoProntoTest {
    private static final String JOGO = "com.innersloth.spacemafia";
    private Context ctx;

    @Before
    public void antes() {
        ctx = ApplicationProvider.getApplicationContext();
        ctx.getSharedPreferences("cricri_codigo_pronto", Context.MODE_PRIVATE).edit().clear().commit();
    }

    private boolean abre() {
        boolean liga = CodigoPronto.preparar(ctx, JOGO);
        return liga;
    }

    private void saiu(int motivo, long depoisMs) {
        ShadowActivityManager am = Shadow.extract(ctx.getSystemService(ActivityManager.class));
        am.addApplicationExitInfo(ApplicationExitInfoBuilder.newBuilder().setProcessName(ctx.getPackageName()).setPid(1).setReason(motivo)
                .setTimestamp(System.currentTimeMillis() + depoisMs).build());
    }

    @Test
    public void abreBemSempre_ficaLigado() {
        for (int i = 0; i < 5; i++) {
            assertTrue(abre());
            CodigoPronto.jogoNaTela();
            org.robolectric.shadows.ShadowLooper.idleMainLooper(CodigoPronto.VIVO_MS + 1, TimeUnit.MILLISECONDS);
        }
    }

    @Test
    public void caiuAntesDoMenu_aSeguinteAbreDoJeitoAntigo_eFicaAssim() {
        assertTrue(abre());
        saiu(ApplicationExitInfo.REASON_CRASH_NATIVE, 5_000);
        assertFalse(abre());
        assertFalse(abre());
    }

    @Test
    public void caiuLogoDepoisDeAparecer_tambemVolta() {
        assertTrue(abre());
        CodigoPronto.jogoNaTela();
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3_000, TimeUnit.MILLISECONDS);   // apareceu e caiu 3 s depois
        saiu(ApplicationExitInfo.REASON_CRASH_NATIVE, 14_000);
        assertFalse(abre());
    }

    @Test
    public void fecharNoMeioDePropositoNaoConta() {
        for (int i = 0; i < 4; i++) {
            assertTrue("vez " + i, abre());
            saiu(ApplicationExitInfo.REASON_USER_REQUESTED, 6_000);
        }
        assertTrue(abre());
    }

    @Test
    public void paradoNaTelaPorMuitoTempo_duasVezesVolta() {
        assertTrue(abre());
        saiu(ApplicationExitInfo.REASON_USER_REQUESTED, 90_000);
        assertTrue(abre());
        saiu(ApplicationExitInfo.REASON_USER_REQUESTED, 90_000);
        assertFalse(abre());
    }

    @Test
    public void semExplicacao_soComDuasSeguidas_eUmaBoaNoMeioZera() {
        assertTrue(abre());
        assertTrue("a 1ª sem explicação ainda não desliga", abre());
        CodigoPronto.abriuBem(ctx);
        assertTrue(abre());
        assertTrue("zerou: conta de novo do começo", abre());
        assertFalse(abre());
    }

    @Test @Config(sdk = 29)
    public void android10_semOMotivo_duasSeguidasVolta() {
        assertTrue(abre());
        assertTrue(abre());
        assertFalse(abre());
    }

    @Test
    public void reabrirSozinhoNaoConta() {
        for (int i = 0; i < 3; i++) {
            assertTrue(abre());
            saiu(ApplicationExitInfo.REASON_EXIT_SELF, 60_000);
        }
        assertTrue(abre());
    }

    @Test
    public void versaoNova_tentaDeNovo() {
        assertTrue(abre());
        saiu(ApplicationExitInfo.REASON_CRASH_NATIVE, 5_000);
        assertFalse(abre());
        ctx.getSharedPreferences("cricri_codigo_pronto", Context.MODE_PRIVATE).edit().putString("versao", "outra").commit();
        assertTrue(abre());
    }
}
