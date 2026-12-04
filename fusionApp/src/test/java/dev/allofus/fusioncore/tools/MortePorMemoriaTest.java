package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.ActivityManager.RunningAppProcessInfo;
import android.app.ApplicationExitInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** (03/12, 0.3.5) The game killed for memory while preparing the mods left no report at all. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class MortePorMemoriaTest {
    private static final int TELA = RunningAppProcessInfo.IMPORTANCE_FOREGROUND, FUNDO = RunningAppProcessInfo.IMPORTANCE_CACHED;

    @Test
    public void faltaDeMemoriaComAPessoaOlhandoConta() {
        assertTrue(CrashDetector.interessa(ApplicationExitInfo.REASON_LOW_MEMORY, 0, TELA, true, false));
        assertFalse("em segundo plano e normal", CrashDetector.interessa(ApplicationExitInfo.REASON_LOW_MEMORY, 0, FUNDO, true, true));
    }

    @Test
    public void sinal9SoContaNoMeioDaAberturaEmAparelhoQueNaoDizFaltaDeMemoria() {
        assertTrue(CrashDetector.interessa(ApplicationExitInfo.REASON_SIGNALED, 9, TELA, false, true));
        assertFalse("sair do jogo tambem e sinal 9", CrashDetector.interessa(ApplicationExitInfo.REASON_SIGNALED, 9, TELA, false, false));
        assertFalse("este aparelho diria falta de memoria", CrashDetector.interessa(ApplicationExitInfo.REASON_SIGNALED, 9, TELA, true, true));
        assertFalse(CrashDetector.interessa(ApplicationExitInfo.REASON_SIGNALED, 15, TELA, false, true));
        assertFalse(CrashDetector.interessa(ApplicationExitInfo.REASON_USER_REQUESTED, 0, TELA, false, true));
    }

    @Test
    public void asQuedasDeSempreContinuam() {
        assertTrue(CrashDetector.interessa(ApplicationExitInfo.REASON_CRASH_NATIVE, 11, FUNDO, true, false));
        assertTrue(CrashDetector.interessa(ApplicationExitInfo.REASON_CRASH, 0, FUNDO, true, false));
        assertTrue(CrashDetector.interessa(ApplicationExitInfo.REASON_ANR, 0, FUNDO, true, false));
    }

    @Test
    public void aUltimaAberturaChegouAoJogo() {
        assertFalse("sem medida", Abertura.ultimaNaoChegouAoJogo((String) null));
        assertTrue(Abertura.ultimaNaoChegouAoJogo("03/12 20:00:00 de novo | app 900 ms: conferir 1\n"));
        assertFalse(Abertura.ultimaNaoChegouAoJogo("03/12 20:00:00 de novo | app 900 ms: conferir 1\n  jogo na tela: +9000 ms do JOGAR\n"));
        assertFalse("falha ja explicada na tela", Abertura.ultimaNaoChegouAoJogo("03/12 20:00:00 de novo | app 900 ms: x 1 | NAO ABRIU: rede\n"));
    }
}
