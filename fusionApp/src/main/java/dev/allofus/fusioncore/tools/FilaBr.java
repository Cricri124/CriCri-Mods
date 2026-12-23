package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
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
 * A fila da live pelo app (pedido do dono, 22/11/2026: "no app tambem quando eu to em live aparece destacado [...] um botao pra assistir
 * live ou entrar na fila [...] quando loga ja entra na fila automatico"). Com a chave do mod guardada pelo {@link ChaveBr}:
 * GET /api/mod/fila/aovivo (quem está ao vivo com a fila aberta) e POST /api/mod/fila/entrar {id}. As mesmas rotas do mod no jogo.
 *
 * (22/12, tela inicial nova) Com uma fila aberta ou em pausa, pergunta também GET /api/mod/fila, a rota do mod: o lugar da pessoa e se ela
 * é VIP (o selo só aparece para quem é).
 *
 * Só HTTPS, a chave só no cabeçalho, nunca no endereço nem no log.
 */
public final class FilaBr {
    private static final String TAG = "CriCriMods";
    private static final int LIMITE_RESPOSTA = 64 * 1024;

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static final Handler tela = new Handler(Looper.getMainLooper());

    private FilaBr() {
    }

    /** Volta na linha da tela. */
    public interface Fim<T> {
        void pronto(T valor);
    }

    public static final class Consulta {
        public final Live live;
        /** (22/12) Sem nenhuma aberta, a primeira que está em pausa (ou null). */
        public final Live pausada;
        public final int status;
        /** (22/12) A própria pessoa: VIP da fila, e o lugar dela (0 = não está ou não veio). */
        public final boolean vip;
        public final int meuLugar;

        Consulta(Live live, Live pausada, int status, boolean vip, int meuLugar) {
            this.live = live;
            this.pausada = pausada;
            this.status = status;
            this.vip = vip;
            this.meuLugar = meuLugar;
        }
    }

    /** Uma live com a fila aberta. */
    public static final class Live {
        public final String id, nick, url;
        public final boolean aoVivo, euNaFila;
        public final int naFila;

        Live(JSONObject l) {
            id = l.optString("id", "");
            nick = limpo(l.optString("nick", ""), 24);
            String u = l.optString("url", "");
            // só o endereço da própria Twitch ou (22/12) do YouTube, onde a live é hoje
            url = u.startsWith("https://www.twitch.tv/") || u.startsWith("https://www.youtube.com/") || u.startsWith("https://youtu.be/") ? u : null;
            aoVivo = l.optBoolean("aoVivo", false);
            euNaFila = l.optBoolean("euNaFila", false);
            naFila = Math.max(0, l.optInt("naFila", 0));
        }
    }

    /** O resultado de entrar: {@code ok}, ou o motivo do servidor ("sem-twitch", "fechada", "outra-fila", "recusado") e o texto dele. */
    public static final class Entrada {
        public final boolean ok, semChave;
        public final String motivo, problema;

        Entrada(boolean ok, boolean semChave, String motivo, String problema) {
            this.ok = ok;
            this.semChave = semChave;
            this.motivo = motivo == null ? "" : motivo;
            this.problema = problema == null ? "" : problema;
        }
    }

    /**
     * A fila em destaque no cartão: a primeira ao vivo com a fila aberta; sem nenhuma ao vivo, a primeira fila aberta (25/11, ele: "não dá
     * pra fazer live privada na Twitch pra testar": o cartão aparece com a fila aberta, como o painel do jogo, e o selo diz FILA ABERTA).
     * null: nenhuma fila aberta, sem chave ou sem resposta. O aviso de live continua só com a live no ar.
     */
    public static void aoVivo(Context context, Fim<Live> fim) {
        consultarAoVivo(context, resultado -> fim.pronto(resultado.live));
    }

    /** 200 sem live é vazio; falha de rede/HTTP não é "nenhuma live". */
    public static void consultarAoVivo(Context context, Fim<Consulta> fim) {
        Context app = context.getApplicationContext();
        fila.execute(() -> {
            Consulta c;
            try {
                Resposta r = pedir(app, "GET", "/api/mod/fila/aovivo", null);
                if (r == null) c = juntar(401, null, null);
                else if (r.status != 200) c = juntar(r.status, null, null);
                else {
                    if (new JSONObject(r.corpo).optJSONArray("lives") == null) throw new IOException("Resposta incompleta");
                    c = juntar(200, r.corpo, null);
                    if (c.live != null || c.pausada != null) c = juntar(200, r.corpo, minhaVez(app));
                }
            } catch (Throwable t) {
                c = juntar(0, null, null);
                Log.w(TAG, "fila aovivo: " + t.getClass().getSimpleName());
            }
            final Consulta pronto = c;
            tela.post(() -> {
                if (pronto.live != null && pronto.live.euNaFila) BolhaDaFila.naFila();   // entrou pelo site ou pelo chat e abriu o app
                fim.pronto(pronto);
            });
        });
    }

    /** As duas respostas viram uma consulta: a fila aberta (ao vivo primeiro) ou, sem nenhuma, a que está em pausa; e o que é da pessoa. */
    static Consulta juntar(int status, String aoVivo, JSONObject eu) {
        Live achada = aoVivo == null ? null : primeiraAoVivo(aoVivo);
        if (achada == null && aoVivo != null) achada = primeiraAberta(aoVivo);
        Live emPausa = achada != null || aoVivo == null ? null : primeiraEmPausa(aoVivo);
        JSONObject vip = eu == null ? null : eu.optJSONObject("filaVip"), fila = eu == null ? null : eu.optJSONObject("fila");
        return new Consulta(achada, emPausa, status, vip != null && vip.optBoolean("vip", false),
                fila == null ? 0 : Math.max(0, fila.optInt("posicao", 0)));
    }

    /** A primeira fila aberta, ao vivo ou não. */
    static Live primeiraAberta(String corpo) {
        try {
            JSONArray lives = new JSONObject(corpo).optJSONArray("lives");
            for (int i = 0; lives != null && i < lives.length(); i++) {
                JSONObject l = lives.optJSONObject(i);
                if (l == null || !l.optBoolean("filaAberta", false)) continue;
                Live live = new Live(l);
                if (!live.id.isEmpty()) return live;
            }
        } catch (Throwable t) {
            Log.w(TAG, "fila aberta: " + t.getClass().getSimpleName());
        }
        return null;
    }

    /** (22/12) A primeira fila em pausa: existe, mas agora ninguém entra. */
    static Live primeiraEmPausa(String corpo) {
        try {
            JSONArray lives = new JSONObject(corpo).optJSONArray("lives");
            for (int i = 0; lives != null && i < lives.length(); i++) {
                JSONObject l = lives.optJSONObject(i);
                if (l == null || !l.optBoolean("pausada", false)) continue;
                Live live = new Live(l);
                if (!live.id.isEmpty()) return live;
            }
        } catch (Throwable t) {
            Log.w(TAG, "fila em pausa: " + t.getClass().getSimpleName());
        }
        return null;
    }

    /** GET /api/mod/fila; null quando não veio. O selo e o lugar são um extra: sem eles a fila aparece igual. */
    private static JSONObject minhaVez(Context app) {
        try {
            Resposta r = pedir(app, "GET", "/api/mod/fila", null);
            return r != null && r.status == 200 ? new JSONObject(r.corpo) : null;
        } catch (Throwable t) {
            Log.w(TAG, "fila minha vez: " + t.getClass().getSimpleName());
            return null;
        }
    }

    /** A primeira live ao vivo com a fila aberta, de um corpo de GET fila/aovivo (também usado pelo aviso de live). */
    public static Live primeiraAoVivo(String corpo) {
        try {
            JSONArray lives = new JSONObject(corpo).optJSONArray("lives");
            for (int i = 0; lives != null && i < lives.length(); i++) {
                JSONObject l = lives.optJSONObject(i);
                if (l == null || !l.optBoolean("aoVivo", false) || !l.optBoolean("filaAberta", false)) continue;
                Live live = new Live(l);
                if (!live.id.isEmpty()) return live;
            }
        } catch (Throwable t) {
            Log.w(TAG, "fila aovivo: " + t.getClass().getSimpleName());
        }
        return null;
    }

    /** Entra na fila da live {@code id}. Já estar nessa fila conta como ok (o servidor responde a vez). */
    public static void entrar(Context context, String id, Fim<Entrada> fim) {
        Context app = context.getApplicationContext();
        fila.execute(() -> {
            Entrada e = new Entrada(false, false, "", "");
            try {
                JSONObject corpo = new JSONObject();
                if (id != null && !id.isEmpty()) corpo.put("id", id);
                Resposta r = pedir(app, "POST", "/api/mod/fila/entrar", corpo.toString());
                if (r == null) {
                    e = new Entrada(false, true, "", "");
                } else if (r.status == 200) {
                    e = new Entrada(true, false, "", "");
                } else if (r.status == 401 || r.status == 403) {
                    e = new Entrada(false, true, "", "");
                } else if (r.status == 400) {
                    JSONObject j = new JSONObject(r.corpo);
                    e = new Entrada(false, false, limpo(j.optString("motivo", ""), 40), limpo(j.optString("problema", ""), 200));
                }
            } catch (Throwable t) {
                Log.w(TAG, "fila entrar: " + t.getClass().getSimpleName());
            }
            final Entrada pronto = e;
            tela.post(() -> {
                if (pronto.ok) BolhaDaFila.naFila();   // (22/12) a posição e o aviso da vez, mesmo se a pessoa sair antes de o jogo abrir
                fim.pronto(pronto);
            });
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

    /**
     * (23/12) O contrato 2 da fila: quem confirma é a pessoa, no ESTOU AQUI do jogo. Sem este cabeçalho o servidor acha que é um app antigo e
     * toma cada pergunta como "estou aqui": a janelinha confirmava sozinha quem nem estava olhando. Vale para toda pergunta de GET /api/mod/fila.
     */
    static void contrato(HttpURLConnection c) {
        c.setRequestProperty("X-CriCri-Fila", "2");
    }

    static void cabecalhos(HttpURLConnection c, String chave) {
        c.setRequestProperty("Authorization", "Bearer " + chave);
        c.setRequestProperty("Accept", "application/json");
        contrato(c);
    }

    private static Resposta pedir(Context app, String metodo, String caminho, String json) throws IOException {
        String chave = ChaveBr.ler(app);
        if (chave == null) return null;
        HttpURLConnection c = (HttpURLConnection) new URL(BuildConfig.SITE_URL + caminho).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);   // entrar pergunta à Twitch se é sub: pode levar uns segundos
            c.setRequestMethod(metodo);
            cabecalhos(c, chave);
            if ("POST".equals(metodo)) {
                byte[] corpo = (json == null ? "{}" : json).getBytes(StandardCharsets.UTF_8);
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
    static String limpo(String s, int max) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length() && b.length() < max; i++) {
            char ch = s.charAt(i);
            b.append(Character.isISOControl(ch) ? ' ' : ch);
        }
        return b.toString().trim();
    }
}
