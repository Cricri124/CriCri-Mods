package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivityManager;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowPowerManager;
import org.robolectric.util.ReflectionHelpers;

import dev.allofus.fusioncore.R;

/** O pedido de tirar a restrição de bateria: só para quem esperou na fila, uma vez, e de novo só se o sistema fechou o jogo na espera. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BateriaDaFilaTest {
    private final Application app = RuntimeEnvironment.getApplication();

    @Before
    public void limpa() {
        app.getSharedPreferences("bateria_da_fila", Context.MODE_PRIVATE).edit().clear().commit();
        semRestricao(false);
    }

    private void semRestricao(boolean sem) {
        ((ShadowPowerManager) Shadow.extract(app.getSystemService(Context.POWER_SERVICE))).setIgnoringBatteryOptimizations(app.getPackageName(), sem);
    }

    /** O processo morreu com a pessoa esperando: o serviço nasce de novo sem ter passado pelo fim. */
    private void morreu(int motivo) {
        ((ShadowActivityManager) Shadow.extract(app.getSystemService(Context.ACTIVITY_SERVICE))).addApplicationExitInfo(
                ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setProcessName(app.getPackageName())
                        .setReason(motivo).setTimestamp(System.currentTimeMillis() + 1000).build());
    }

    @Test
    public void quemNuncaFicouNaFila_naoVe() {
        assertFalse(BateriaDaFila.devePedir(app));
    }

    @Test
    public void quemJaEstaSemRestricao_naoVe() {
        BateriaDaFila.comecouAEsperar(app);
        BateriaDaFila.parouDeEsperar(app);
        assertTrue(BateriaDaFila.devePedir(app));
        semRestricao(true);
        assertFalse(BateriaDaFila.devePedir(app));
    }

    @Test
    public void pedeUmaVez_eDeNovoSoSeOSistemaFechouOJogo() {
        BateriaDaFila.comecouAEsperar(app);
        BateriaDaFila.parouDeEsperar(app);
        assertTrue(BateriaDaFila.devePedir(app));
        BateriaDaFila.marcarPedido(app);
        assertFalse("AGORA NÃO vale", BateriaDaFila.devePedir(app));

        BateriaDaFila.comecouAEsperar(app);
        morreu(ApplicationExitInfo.REASON_LOW_MEMORY);
        assertTrue("o sistema fechou na espera", BateriaDaFila.devePedir(app));
        BateriaDaFila.marcarPedido(app);

        BateriaDaFila.comecouAEsperar(app);
        morreu(ApplicationExitInfo.REASON_LOW_MEMORY);
        assertFalse("nunca uma terceira vez", BateriaDaFila.devePedir(app));
    }

    @Test
    public void quedaDoProprioJogo_naoPedeDeNovo() {
        BateriaDaFila.comecouAEsperar(app);
        BateriaDaFila.marcarPedido(app);
        morreu(ApplicationExitInfo.REASON_CRASH_NATIVE);
        assertFalse(BateriaDaFila.devePedir(app));
    }

    @Test
    public void abreATelaDoApp_eOTextoEhODaMarca() {
        assertTrue(BateriaDaFila.abrir(Robolectric.buildActivity(Activity.class).get()));
        Intent i = ((ShadowApplication) Shadow.extract(app)).getNextStartedActivity();
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, i.getAction());
        assertEquals("package:" + app.getPackageName(), i.getDataString());
        assertEquals(R.string.bateria_texto, BateriaDaFila.texto());
        ReflectionHelpers.setStaticField(android.os.Build.class, "MANUFACTURER", "Xiaomi");
        assertEquals(R.string.bateria_texto_xiaomi, BateriaDaFila.texto());
    }
}
