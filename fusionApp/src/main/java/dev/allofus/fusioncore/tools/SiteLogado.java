package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.allofus.fusioncore.BuildConfig;

/**
 * (23/12, ele: "ajuda o login do cricribr e do jogo... pra não confundirem", "pra ficar mais fácil de logar") "Abrir o site já logado": com a
 * chave da conta, o servidor dá um link de uso único (POST /api/mod/site/entrar), o mesmo do botão ENTRAR NO SITE do jogo, e o app abre no
 * navegador. O link é um acesso à conta: não vai para o log nem para a tela.
 */
public final class SiteLogado {
    private static final String TAG = "SiteLogado";
    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static final Handler tela = new Handler(Looper.getMainLooper());

    /** link pronto, ou null com o motivo: "espere" (pediu demais), "conta" (a chave não vale mais) ou "rede". */
    public interface Fim { void pronto(String link, String motivo); }

    private SiteLogado() {}

    public static void pedir(Context context, Fim fim) {
        Context app = context.getApplicationContext();
        fila.execute(() -> {
            String link = null, motivo = "rede";
            try {
                TwitchBr.Resposta r = TwitchBr.pedir(app, "POST", "/api/mod/site/entrar");
                if (r == null || r.status == 401) motivo = "conta";
                else if (r.status == 429) motivo = "espere";
                else if (r.status == 200) link = seguro(new JSONObject(r.corpo).optString("link", ""));
            } catch (Throwable t) {
                Log.w(TAG, "site: " + t.getClass().getSimpleName());
            }
            final String pronto = link, porque = motivo;
            tela.post(() -> fim.pronto(pronto, porque));
        });
    }

    /** Só o link de entrar (/l/) ou de aceitar os termos (/v/) do próprio site. */
    static String seguro(String link) {
        if (link == null || link.length() > 200) return null;
        String l = BuildConfig.SITE_URL + "/l/", v = BuildConfig.SITE_URL + "/v/";
        String codigo = link.startsWith(l) ? link.substring(l.length()) : link.startsWith(v) ? link.substring(v.length()) : "";
        return codigo.matches("[A-Za-z0-9_-]{4,64}") ? link : null;
    }
}
