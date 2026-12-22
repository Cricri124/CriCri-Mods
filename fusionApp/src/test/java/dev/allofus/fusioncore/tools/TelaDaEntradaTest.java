package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.R;

/** A tela única de quem a fila chamou: fica do carregamento até o mod dizer que a dele já cobre, e nunca prende ninguém atrás dela. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class TelaDaEntradaTest {
    private Activity jogo;
    private View espera;

    /** O mesmo caminho do jogo: o aviso entra por cima (GameRuntime) e o BepInEx avisa que terminou (JniBridge). */
    private void abreOJogo(boolean chamada) {
        abreOJogo(chamada, true);
    }

    private void abreOJogo(boolean chamada, boolean modNovo) {
        TelaDaEntrada.comecar(chamada);
        jogo = Robolectric.buildActivity(Activity.class).setup().get();
        espera = LayoutInflater.from(new ContextThemeWrapper(jogo, androidx.appcompat.R.style.Theme_AppCompat)).inflate(R.layout.loading_view, null, false);
        jogo.setContentView(espera);
        TelaDaEntrada.vestir(espera);
        if (modNovo) TelaDaEntrada.passo("ola");   // o mod Servidor, ao carregar
        JniBridge.SetLoadingState(jogo, false);
        ShadowLooper.idleMainLooper();
    }

    private void espera(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    private String frase() {
        return ((TextView) espera.findViewById(R.id.loadingText)).getText().toString();
    }

    @Test
    public void quemNaoFoiChamado_nadaMuda() {
        abreOJogo(false);
        assertEquals(View.GONE, espera.getVisibility());
        assertEquals(View.GONE, espera.findViewById(R.id.loadingTitulo).getVisibility());
        assertEquals("o fundo de sempre", 0xE6101820, ((android.graphics.drawable.ColorDrawable) espera.getBackground()).getColor());
    }

    @Test
    public void chamado_ficaPorCimaDoMenu_eSaiQuandoOModCobre() {
        abreOJogo(true);
        assertEquals(View.VISIBLE, espera.getVisibility());
        assertEquals(View.VISIBLE, espera.findViewById(R.id.loadingTitulo).getVisibility());
        assertEquals("Abrindo o Among Us…", frase());
        assertEquals("o jogo não aparece atrás", 0xFF101820, ((android.graphics.drawable.ColorDrawable) espera.getBackground()).getColor());
        assertTrue("o toque não cai no menu de trás", espera.isClickable());
        espera(8_000);
        TelaDaEntrada.passo("conectando");
        espera(100);
        assertEquals("Procurando a sala…", frase());
        TelaDaEntrada.passo("entrando");
        espera(100);
        assertEquals("Entrando na sala…", frase());
        assertEquals(View.VISIBLE, espera.getVisibility());
        TelaDaEntrada.passo("coberto");
        espera(400);
        assertEquals(View.GONE, espera.getVisibility());
        assertFalse(espera.isClickable());
    }

    @Test
    public void modAntigo_aTelaSaiComOCarregamento() {
        abreOJogo(true, false);
        assertEquals("nada fica por cima do login ou de um aviso do jogo", View.GONE, espera.getVisibility());
        assertFalse(espera.isClickable());
        abreOJogo(true);
        abreOJogo(true, false);
        assertEquals("o ola de uma abertura não vale para a outra", View.GONE, espera.getVisibility());
    }

    @Test
    public void oJogoPrecisaDaPessoa_saiNaHora() {
        abreOJogo(true);
        espera(7_000);
        TelaDaEntrada.passo("menu");
        espera(400);
        assertEquals(View.GONE, espera.getVisibility());
    }

    @Test
    public void semRecadoDoMod_saiSozinha() {
        abreOJogo(true);
        espera(TelaDaEntrada.SEM_RECADO_MS - 200);
        assertEquals(View.VISIBLE, espera.getVisibility());
        espera(700);
        assertEquals(View.GONE, espera.getVisibility());
    }

    @Test
    public void modQueFalaSemParar_temTeto() {
        abreOJogo(true);
        for (long t = 0; t < TelaDaEntrada.TETO_MS + 1_000; t += 5_000) {
            TelaDaEntrada.passo("conectando");
            espera(5_000);
        }
        assertEquals(View.GONE, espera.getVisibility());
    }

    @Test
    public void aProximaAberturaComumNaoHerdaATela() {
        abreOJogo(true);
        TelaDaEntrada.passo("coberto");
        espera(400);
        abreOJogo(false);
        assertEquals(View.GONE, espera.getVisibility());
    }
}
