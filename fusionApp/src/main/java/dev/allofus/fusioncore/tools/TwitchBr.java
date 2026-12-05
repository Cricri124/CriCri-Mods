package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.allofus.fusioncore.BuildConfig;

/**
 * A Twitch na conta do CRICRI BR, pelo app (pedido do dono, 17/11/2026: "Faça o login na twitch já no app, o login da twitch fica na conta
 * cricribr"). O app pede ao servidor, com a chave do mod guardada pelo {@link ChaveBr}, o endereço da Twitch e abre no navegador do sistema;
 * a volta da Twitch amarra a Twitch à conta da chave, no servidor (o mesmo vínculo do "Entrar com Twitch" de Minha conta, sem escopo).
 *
 * O app nunca vê senha nem token da Twitch. Só HTTPS, a chave só no cabeçalho, nunca no endereço nem no log.
 * Rotas: GET /api/mod/conta (o campo "twitch"), POST /api/mod/conta/twitch/ligar e POST /api/mod/conta/twitch/desligar.
 */
public final class TwitchBr {
    private static final String TAG = "CriCriMods";
    private static final String BASE = BuildConfig.SITE_URL;
    private static final int LIMITE_RESPOSTA = 64 * 1024;

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static final Handler tela = new Handler(Looper.getMainLooper());

    private TwitchBr() {
    }

    /** Volta na linha da tela. */
    public interface Fim<T> {
        void pronto(T valor);
    }

    /** A Twitch da conta: {@code conhecido} = o servidor respondeu (com a chave aceita). */
    public static final class Estado {
        public final boolean conhecido, ligada;
        public final String nome;

        Estado(boolean conhecido, boolean ligada, String nome) {
            this.conhecido = conhecido;
            this.ligada = ligada;
            this.nome = nome == null ? "" : nome;
        }
    }

    /** Ligar: o endereço da Twitch para abrir, ou o problema que o servidor explicou (conta não verificada, servidor sem a Twitch). */
    public static final class Ligar {
        public final String url, problema;

        Ligar(String url, String problema) {
            this.url = url;
            this.problema = problema;
        }
    }

    /** Se a Twitch está ligada à conta da chave, e o nome. */
    public static void estado(Context context, Fim<Estado> fim) {
        Context app = context.getApplicationContext();
        fila.execute(() -> {
            Estado e = new Estado(false, false, null);
            try {
                Resposta r = pedir(app, "GET", "/api/mod/conta");
                if (r != null && r.status == 200) {
                    JSONObject t = new JSONObject(r.corpo).optJSONObject("twitch");
                    boolean ligada = t != null && t.optBoolean("ligada", false);
                    // Servidor antigo sem esse campo não confirma que a Twitch está desligada.
                    e = new Estado(t != null && t.has("ligada"), ligada, ligada ? limpo(t.optString("nome", ""), 25) : "");
                }
            } catch (Throwable t) {
                Log.w(TAG, "twitch estado: " + t.getClass().getSimpleName());
            }
            final Estado pronto = e;
            tela.post(() -> fim.pronto(pronto));
        });
    }

    /** Pede o endereço da Twitch (o app abre no navegador). */
    public static void ligar(Context context, Fim<Ligar> fim) {
        Context app = context.getApplicationContext();
        fila.execute(() -> {
            Ligar l = new Ligar(null, null);
            try {
                Resposta r = pedir(app, "POST", "/api/mod/conta/twitch/ligar");
                if (r != null && r.status == 200) {
                    String url = new JSONObject(r.corpo).optString("url", "");
                    // só o endereço da própria Twitch, em HTTPS
                    if (url.startsWith("https://id.twitch.tv/")) l = new Ligar(url, null);
                } else if (r != null && r.status == 400) {
                    l = new Ligar(null, limpo(new JSONObject(r.corpo).optString("problema", ""), 200));
                }
            } catch (Throwable t) {
                Log.w(TAG, "twitch ligar: " + t.getClass().getSimpleName());
            }
            final Ligar pronto = l;
            tela.post(() -> fim.pronto(pronto));
        });
    }

    /** Tira a Twitch da conta (e da fila da live, que precisa dela). true = desligou. */
    public static void desligar(Context context, Fim<Boolean> fim) {
        Context app = context.getApplicationContext();
        fila.execute(() -> {
            boolean ok = false;
            try {
                Resposta r = pedir(app, "POST", "/api/mod/conta/twitch/desligar");
                ok = r != null && r.status == 200;
            } catch (Throwable t) {
                Log.w(TAG, "twitch desligar: " + t.getClass().getSimpleName());
            }
            final boolean pronto = ok;
            tela.post(() -> fim.pronto(pronto));
        });
    }

    private static final class Resposta {
        final int status;
        final String corpo;

        Resposta(int status, String corpo) {
            this.status = status;
            this.corpo = corpo;
        }
    }

    private static Resposta pedir(Context app, String metodo, String caminho) throws IOException {
        String chave = ChaveBr.ler(app);
        if (chave == null) return null;
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + caminho).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestMethod(metodo);
            c.setRequestProperty("Authorization", "Bearer " + chave);
            c.setRequestProperty("Accept", "application/json");
            if ("POST".equals(metodo)) {
                byte[] corpo = "{}".getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setFixedLengthStreamingMode(corpo.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(corpo);
                }
            }
            int status = c.getResponseCode();
            InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            String texto = "";
            if (in != null) {
                try (InputStream fechar = in) {
                    texto = new String(ler(fechar), StandardCharsets.UTF_8);
                }
            }
            return new Resposta(status, texto);
        } finally {
            c.disconnect();
        }
    }

    private static byte[] ler(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > LIMITE_RESPOSTA) break;
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

    // Texto do servidor na tela: sem quebras nem caracteres de controle, com tamanho máximo.
    private static String limpo(String s, int max) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length() && b.length() < max; i++) {
            char ch = s.charAt(i);
            b.append(Character.isISOControl(ch) ? ' ' : ch);
        }
        return b.toString().trim();
    }
}
