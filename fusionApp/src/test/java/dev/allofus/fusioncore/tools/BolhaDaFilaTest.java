package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowNotificationManager;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.util.ReflectionHelpers;

import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.EntradaRapidaActivity;

/** A janelinha da fila: volta sozinha se o Android fechar o jogo, abre o jogo na vez e nunca deixa um aviso velho chamando. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BolhaDaFilaTest {
    private final Application app = RuntimeEnvironment.getApplication();
    private BolhaDaFila bolha;

    @Before
    public void liga() {
        app.getSharedPreferences("fila_da_live", Context.MODE_PRIVATE).edit().clear().commit();
        ShadowSettings.setCanDrawOverlays(true);
        ReflectionHelpers.setStaticField(BolhaDaFila.class, "ouvindoTelas", true);
        ReflectionHelpers.setStaticField(BolhaDaFila.class, "telasDoAppNaFrente", 0);   // a pessoa está em outro app
        nasce();
    }

    private void nasce() {
        bolha = Robolectric.buildService(BolhaDaFila.class).create().get();
    }

    private void estado(String qual) throws Exception {
        bolha.mostrar(new JSONObject().put("estado", qual).put("nick", "Teste").put("posicao", 1).put("total", 3));
    }

    private Notification avisoDaVez() {
        return ((ShadowNotificationManager) Shadow.extract(app.getSystemService(Context.NOTIFICATION_SERVICE))).getNotification(7102);
    }

    private Intent aberto() {
        Intent i = ((ShadowApplication) Shadow.extract(app)).getNextStartedActivity();
        if (i != null) assertEquals(EntradaRapidaActivity.class.getName(), i.getComponent().getClassName());
        return i;
    }

    @Test
    public void oAndroidFechouOJogo_oServicoVolta() {
        assertEquals(Service.START_STICKY, bolha.onStartCommand(null, 0, 1));
    }

    @Test
    public void viraAProxima_avisaEAbreOJogo_eOAvisoSaiQuandoAVezPassa() throws Exception {
        estado("esperando");
        assertNull(avisoDaVez());
        assertNull(aberto());
        estado("embarque");
        assertEquals("Abra o jogo agora!", String.valueOf(avisoDaVez().extras.getCharSequence(Notification.EXTRA_TITLE)));
        assertNotNull(aberto());
        estado("chamado");
        assertEquals("É a sua vez!", String.valueOf(avisoDaVez().extras.getCharSequence(Notification.EXTRA_TITLE)));
        estado("esperando");
        assertNull("o aviso velho não fica chamando", avisoDaVez());
    }

    @Test
    public void semPermissaoDeSobrepor_soOAviso() throws Exception {
        ShadowSettings.setCanDrawOverlays(false);
        estado("chamado");
        assertNotNull(avisoDaVez());
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);
        assertNull("o Android não deixa abrir sozinho", aberto());
    }

    @Test
    public void jogoQueCaiAoAbrir_naoFicaReabrindo() throws Exception {
        estado("chamado");
        assertNotNull(aberto());
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);
        while (aberto() != null) { }
        nasce();   // caiu, e o Android ligou o serviço de novo
        estado("chamado");
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);
        assertNull("não insiste", aberto());
        assertTrue("mas a pessoa pode tocar no aviso", avisoDaVez() != null);
    }
}
