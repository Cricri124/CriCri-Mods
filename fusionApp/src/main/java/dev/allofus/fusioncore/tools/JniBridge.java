package dev.allofus.fusioncore.tools;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.util.Locale;

import dev.allofus.fusioncore.R;

public class JniBridge {
    private static final String TAG = "JniBridge";

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static Runnable timerRunnable;

    public static void SetLoadingState(Activity activity, boolean enabled) {
        activity.runOnUiThread(() -> {
            View view = activity.findViewById(R.id.loader);
            if (view == null) {
                Log.e(TAG, "Could not set loading state, view is null!");
                return;
            }

            // (21/12) quem a fila chamou continua com esta tela por cima do logo e do menu, até a sala (TelaDaEntrada)
            boolean fica = !enabled && TelaDaEntrada.segura(view);
            view.setVisibility(enabled || fica ? View.VISIBLE : View.GONE);
            // (03/12, 0.3.5) preparar os mods para um Among Us novo leva minutos sem ninguém tocar na tela: com ela apagada o Android
            // congela o jogo no meio
            view.setKeepScreenOn(enabled || fica);
            Log.i(TAG, "Set loading state to "+enabled);
            // CriCri Mods: o fim da abertura medida (o aviso "Carregando" some quando o BepInEx termina e o jogo aparece)
            if (!enabled) Abertura.carregadorSumiu();
            if (!enabled) CodigoPronto.jogoNaTela();

            if (!enabled && timerRunnable != null) {
                handler.removeCallbacks(timerRunnable);
            }
            // (11/11, app-telas) o relógio parou: se o aviso voltar, a frase entra como nova
            if (!enabled) dev.allofus.fusioncore.EsperaDoJogo.sumiu(view);
        });
    }

    public static void SetLoadingText(Activity activity, String original) {
        activity.runOnUiThread(() -> {
            TextView view = activity.findViewById(R.id.loadingText);
            if (view == null) {
                Log.e(TAG, "Could not set loading text, view is null!");
                return;
            }

            // CriCri Mods (11/11, app-telas): o BepInEx manda o texto em inglês de programador ("Running Chainloader..."), e era isso que a
            // pessoa lia na espera mais longa. EsperaDoJogo dá a frase em português; null = a mesma frase já está na tela (o relógio segue).
            // (06/12) gerou o interop agora: o jogo reabre sozinho em vez de seguir com 1,6 GB da geração (ver Reabrir)
            if (dev.allofus.fusioncore.EsperaDoJogo.terminouDeGerar(original) && Reabrir.depoisDeGerar(activity)) return;
            final String text = dev.allofus.fusioncore.EsperaDoJogo.frase(view, original);
            if (text == null) return;

            view.setText(text);
            Log.i(TAG, "Set loading text to "+text);

            // reset timer
            if (timerRunnable != null) {
                handler.removeCallbacks(timerRunnable);
            }

            timerRunnable = new Runnable() {
                private int elapsedSeconds = 0;

                @Override
                public void run() {
                    elapsedSeconds++;
                    int minutes = elapsedSeconds / 60;
                    int seconds = elapsedSeconds % 60;

                    String timeString = String.format(Locale.getDefault(),
                            " (%02d:%02d)", minutes, seconds);

                    view.setText(text + timeString);

                    handler.postDelayed(this, 1000);
                }
            };
            handler.post(timerRunnable);
        });
    }
}
