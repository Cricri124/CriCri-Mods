package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import dev.allofus.fusioncore.BuildConfig;

/** Consultas sob demanda, sem polling nem persistência de dados privados. */
public final class ContaNivelRepositorio {
    public enum Rota {
        CONTA("/api/mod/conta", 30000), FILA("/api/mod/fila", 5000);
        final String caminho; final long intervalo;
        Rota(String caminho, long intervalo) { this.caminho = caminho; this.intervalo = intervalo; }
    }
    public enum Estado { PRONTO, SEM_CONTA, SEM_INTERNET, RECUSADO, INDISPONIVEL, AGUARDE, ERRO }
    public static final class Resultado {
        public final Estado estado;
        public final String json;
        public Resultado(Estado estado, String json) { this.estado = estado; this.json = json; }
    }
    public interface Fim { void pronto(Resultado resultado); }
    private static final ExecutorService REDE = Executors.newSingleThreadExecutor();
    private static final Handler TELA = new Handler(Looper.getMainLooper());
    private static final EnumMap<Rota, Cache> CACHE = new EnumMap<>(Rota.class);
    private static String dono;
    private static final class Cache {
        String json, etag;
        long validoAte, tentarEm;
        Estado estado = Estado.ERRO;
    }
    private ContaNivelRepositorio() { }

    public static void consultar(Context context, Rota rota, Fim fim) {
        Context app = context.getApplicationContext();
        REDE.execute(() -> {
            String chave = ChaveBr.ler(app);
            if (chave == null || !chave.equals(dono)) { CACHE.clear(); dono = chave; }
            Resultado r = chave == null ? new Resultado(Estado.SEM_CONTA, null) : buscar(app, rota, chave);
            // Uma resposta da conta antiga nunca chega na tela depois de desligar/trocar a conta.
            if (chave != null && !chave.equals(ChaveBr.ler(app))) {
                CACHE.clear(); dono = null; r = new Resultado(Estado.SEM_CONTA, null);
            }
            Resultado pronto = r;
            TELA.post(() -> fim.pronto(chave != null && !chave.equals(ChaveBr.ler(app))
                    ? new Resultado(Estado.SEM_CONTA, null) : pronto));
        });
    }

    private static Resultado buscar(Context app, Rota rota, String chave) {
        Cache c = CACHE.get(rota);
        if (c == null) { c = new Cache(); CACHE.put(rota, c); }
        long agora = SystemClock.elapsedRealtime();
        if (agora < c.validoAte && c.json != null) return new Resultado(Estado.PRONTO, c.json);
        if (agora < c.tentarEm) return new Resultado(c.estado, c.json);
        if (!temInternet(app)) return new Resultado(Estado.SEM_INTERNET, c.json);
        HttpURLConnection conexao = null;
        try {
            URL url = new URL(BuildConfig.SITE_URL + rota.caminho);
            if (!"https".equals(url.getProtocol())) throw new IOException("HTTPS obrigatório");
            conexao = (HttpURLConnection) url.openConnection();
            conexao.setInstanceFollowRedirects(false);
            conexao.setConnectTimeout(8000); conexao.setReadTimeout(10000);
            conexao.setRequestProperty("Accept", "application/json");
            conexao.setRequestProperty("Authorization", "Bearer " + chave);
            if (rota == Rota.FILA) FilaBr.contrato(conexao);
            if (c.etag != null && c.json != null) conexao.setRequestProperty("If-None-Match", c.etag);
            int status = conexao.getResponseCode();
            if (status == 200) {
                String json;
                try (InputStream in = conexao.getInputStream()) { json = ler(in); }
                JSONObject objeto = new JSONObject(json);
                if (!respostaValida(rota, objeto))
                    throw new IOException("Resposta incompleta");
                c.json = json; c.etag = conexao.getHeaderField("ETag");
            } else if (status != 304 || c.json == null) {
                Estado estado = estadoHttp(status);
                if (estado == Estado.RECUSADO) { c.json = null; c.etag = null; }
                c.estado = estado;
                c.tentarEm = agora + (status == 429 ? espera(conexao.getHeaderField("Retry-After")) : rota.intervalo);
                return new Resultado(estado, c.json);
            }
            c.estado = Estado.PRONTO;
            c.validoAte = agora + rota.intervalo;
            c.tentarEm = c.validoAte;
            return new Resultado(Estado.PRONTO, c.json);
        } catch (Exception e) {
            c.estado = temInternet(app) ? Estado.ERRO : Estado.SEM_INTERNET;
            c.tentarEm = agora + 5000;
            return new Resultado(c.estado, c.json);
        } finally { if (conexao != null) conexao.disconnect(); }
    }

    static Estado estadoHttp(int status) {
        if (status == 401 || status == 403) return Estado.RECUSADO;
        if (status == 404 || status == 405) return Estado.INDISPONIVEL;
        if (status == 429) return Estado.AGUARDE;
        return Estado.ERRO;
    }
    static boolean respostaValida(Rota rota, JSONObject objeto) {
        // {} ou fila de tipo errado não podem se passar por uma fila vazia.
        if (rota == Rota.CONTA) return objeto.has("nick") || objeto.has("nivel");
        return objeto.has("fila") && (objeto.isNull("fila") || objeto.optJSONObject("fila") != null);
    }
    static long espera(String valor) {
        try { return Math.max(1, Math.min(3600, Long.parseLong(valor))) * 1000L; }
        catch (Exception e) { return 30000; }
    }
    private static boolean temInternet(Context app) {
        ConnectivityManager cm = app.getSystemService(ConnectivityManager.class);
        if (cm == null) return true;
        NetworkCapabilities cap = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return cap != null && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
    static String ler(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (out.size() + n > 65536) throw new IOException("Resposta grande demais");
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
