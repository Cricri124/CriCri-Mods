package dev.allofus.fusioncore;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

import java.io.File;

import dev.allofus.fusioncore.tools.Reabrir;

/**
 * (06/12) Processo ":reabrir", sem tela: espera o processo do jogo sair (Reabrir.depoisDeGerar) e abre o jogo de novo pelo caminho do
 * atalho (EntradaRapidaActivity). Não lê nada do intent além do pid, e não é exportada.
 */
public class ReabrirActivity extends Activity {
    private static final String TAG = "Reabrir";
    private static final long ESPERA_MAXIMA_MS = 8000L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final int pid = getIntent().getIntExtra(Reabrir.EXTRA_PID, 0);
        final Handler principal = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            long limite = System.currentTimeMillis() + ESPERA_MAXIMA_MS;
            while (pid > 0 && pid != Process.myPid() && new File("/proc/" + pid).exists() && System.currentTimeMillis() < limite) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    break;
                }
            }
            principal.post(this::abrirJogo);
        }, "reabrir").start();
    }

    private void abrirJogo() {
        try {
            Intent jogo = new Intent().setClassName(getPackageName(), EntradaRapidaActivity.class.getName());
            jogo.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(jogo);
            Log.i(TAG, "Jogo reaberto");
        } catch (Exception e) {
            Log.w(TAG, "Nao consegui reabrir o jogo: " + e);
        }
        finish();
        overridePendingTransition(0, 0);
        Process.killProcess(Process.myPid());
    }
}
