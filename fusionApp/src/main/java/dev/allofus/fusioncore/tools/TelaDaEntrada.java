package dev.allofus.fusioncore.tools;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.lang.ref.WeakReference;

import dev.allofus.fusioncore.R;

/**
 * CriCri Mods (21/12, ele: "entrar mais rápido sem a tela de carregamento do jogo"): quem foi CHAMADO na fila da live vê uma tela só, do toque
 * até a sala. O aviso "Carregando" (res/layout/loading_view.xml), que cobria o jogo só enquanto os mods subiam, continua por cima do logo, da
 * barra de carregamento e do menu, e sai quando o mod avisa que a tela do OVNI dele já está cobrindo, ou que o jogo precisa da pessoa.
 *
 * Nunca prende ninguém atrás dela: só fica depois do carregamento se o mod Servidor se apresentou ("ola", ao carregar). Com um mod que não
 * conhece esta tela, ela some junto com o carregamento, como sempre. Com o mod novo, um login, a idade ou um aviso do jogo a tiram na hora,
 * e sem notícia ela sai sozinha. Quem abre o jogo sem ter sido chamado não vê nada disto.
 */
public final class TelaDaEntrada {
    private static final String TAG = "TelaDaEntrada";
    /** Do jogo na tela até o menu são uns 7 s; passou disto sem o mod falar, a tela sai. Cada recado do mod conta de novo. */
    static final long SEM_RECADO_MS = 14_000;
    static final long TETO_MS = 45_000;

    private static final Handler tela = new Handler(Looper.getMainLooper());
    private static boolean chamada;
    private static volatile boolean modFala;
    private static WeakReference<View> caixa = new WeakReference<>(null);
    private static final Runnable sozinha = () -> soltar("sem recado do mod");
    private static final Runnable teto = () -> soltar("teto");

    private TelaDaEntrada() {}

    /** Antes de abrir o jogo: esta abertura é a de alguém que a fila chamou? */
    public static void comecar(boolean foiChamada) {
        chamada = foiChamada;
        modFala = false;
        caixa = new WeakReference<>(null);
        tela.removeCallbacks(sozinha);
        tela.removeCallbacks(teto);
        if (foiChamada) Log.i(TAG, "chamado na fila: uma tela só ate a sala");
    }

    /** O aviso acabou de ser posto por cima do jogo. */
    public static void vestir(View loader) {
        if (!chamada || loader == null) return;
        TextView titulo = loader.findViewById(R.id.loadingTitulo);
        titulo.setText(BolhaDaFila.tituloDaEntrada());
        titulo.setVisibility(View.VISIBLE);
        loader.setBackgroundResource(R.color.cricri_fundo);   // sem transparência: o logo e o menu do jogo apareciam fraquinhos atrás
    }

    /** O BepInEx terminou e o aviso ia sumir. true = fica, com a frase nova. */
    static boolean segura(View loader) {
        if (!chamada || loader == null) return false;
        if (!modFala) {
            chamada = false;
            Log.i(TAG, "este mod não conhece a tela única: ela sai com o carregamento");
            return false;
        }
        caixa = new WeakReference<>(loader);
        loader.setClickable(true);   // o toque não pode cair no menu que está atrás
        frase(R.string.entrada_abrindo);
        tela.postDelayed(sozinha, SEM_RECADO_MS);
        tela.postDelayed(teto, TETO_MS);
        return true;
    }

    /**
     * Chamado pelo mod Servidor (JNI, de qualquer linha): "conectando" e "entrando" trocam a frase; qualquer outro recado ("coberto" = a
     * tela do OVNI já está na frente, "menu" = o jogo precisa da pessoa) tira esta tela. "ola" chega antes de todos, com o mod carregando.
     */
    public static void passo(String qual) {
        if ("ola".equals(qual)) {
            modFala = true;
            return;
        }
        tela.post(() -> {
            if (caixa.get() == null) return;
            if ("conectando".equals(qual) || "entrando".equals(qual)) {
                frase("conectando".equals(qual) ? R.string.entrada_conectando : R.string.entrada_entrando);
                tela.removeCallbacks(sozinha);
                tela.postDelayed(sozinha, SEM_RECADO_MS);
            } else soltar("mod: " + qual);
        });
    }

    private static void frase(int texto) {
        View v = caixa.get();
        if (v != null) ((TextView) v.findViewById(R.id.loadingText)).setText(v.getContext().getString(texto));
    }

    private static void soltar(String porque) {
        View v = caixa.get();
        chamada = false;
        caixa = new WeakReference<>(null);
        tela.removeCallbacks(sozinha);
        tela.removeCallbacks(teto);
        if (v == null) return;
        Log.i(TAG, "saiu: " + porque);
        v.setKeepScreenOn(false);
        v.setClickable(false);
        v.animate().alpha(0f).setDuration(180).withEndAction(() -> v.setVisibility(View.GONE));
    }
}
