package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.util.ReflectionHelpers;

import dev.allofus.fusioncore.hooks.GameRuntime;

/** Na vez da fila, com o jogo aberto, quem volta é o jogo, e não a tela inicial do app por cima dele (visto no Redmi em 22/12). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class VoltarAoJogoTest {
    @Before
    public void jogoAberto() {
        ReflectionHelpers.setStaticField(GameRuntime.class, "jogoAtividades", 1);
    }

    @After
    public void fecha() {
        ReflectionHelpers.setStaticField(GameRuntime.class, "jogoAtividades", 0);
        GameRuntime.inicioPorCima = false;
    }

    private Intent abre() {
        EntradaRapidaActivity tela = Robolectric.buildActivity(EntradaRapidaActivity.class).create().get();
        assertTrue(tela.isFinishing());
        return ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
    }

    @Test
    public void jogoAtras_soSaiDaFrente() {
        assertNull(abre());
    }

    @Test
    public void telaInicialPorCimaDoJogo_chamaOJogo() {
        GameRuntime.inicioPorCima = true;
        assertEquals(StubActivity.class.getName(), abre().getComponent().getClassName());
    }
}
