package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.allofus.fusioncore.BuildConfig;

/**
 * O link para entrar na fila da live (pedido do dono, 06/12/2026: "um sistema de criar link pra entrar na fila, que abre o cricrimods
 * automaticamente pra quem tem, mostra o passo a passo se precisar, com botões rápidos pra resolver, e se já tiver tudo, já abre o jogo
 * entrando na fila"). O site manda {@code cricrimods://fila/<codigo>} (pela página /f/<codigo>) ou o próprio
 * {@code https://cricribr.com.br/f/<codigo>} (App Link). O código é público (vai no chat da live) e não tem nada da conta.
 *
 * Com a chave do CRICRI BR: GET /api/mod/fila/link/<codigo> (traz o id que o POST fila/entrar aceita e se a Twitch está ligada). Sem a
 * chave: GET /f/<codigo>/dados, o estado público da fila (nick, aberta, quantos). Só HTTPS para o SITE_URL; a chave só no cabeçalho.
 */
public final class LinkDaFila {
    private static final String TAG = "CriCriMods";
    private static final int LIMITE_RESPOSTA = 16 * 1024;
    private static final String PREFS = "link_da_fila";

    /** Quanto tempo o link guardado continua valendo (o passo a passo pode passar pelo navegador e pela Play Store). */
    static final long GUARDADO_VALE_MS = 30 * 60 * 1000L;

    /** As letras do código (as mesmas do servidor, FilaDoCriador.LetrasDoCodigoDoLink). */
    static final String LETRAS = "abcdefghjkmnpqrstuvwxyz23456789";
    static final int TAMANHO = 8;

    private static final ExecutorService rede = Executors.newSingleThreadExecutor();
    private static final Handler tela = new Handler(Looper.getMainLooper());

    private LinkDaFila() {
    }

    /** Volta na linha da tela. */
    public interface Fim<T> {
        void pronto(T valor);
    }

    /** O código de um texto do link, ou null se não for um código válido (maiúsculas viram minúsculas: quem digita do chat). */
    public static String codigoValido(String texto) {
        if (texto == null) return null;
        String c = texto.trim().toLowerCase(java.util.Locale.ROOT);
        if (c.length() != TAMANHO) return null;
        for (int i = 0; i < c.length(); i++) {
            if (LETRAS.indexOf(c.charAt(i)) < 0) return null;
        }
        return c;
    }

    /**
     * O código de um link aberto: {@code cricrimods://fila/<codigo>} ou {@code https://<host do site>/f/<codigo>}. Outro endereço, outro
     * host ou código fora do formato: null (nada é lido de um link estranho).
     */
    public static String codigoDoLink(Uri uri) {
        if (uri == null) return null;
        String esquema = uri.getScheme();
        java.util.List<String> partes = uri.getPathSegments();
        if ("cricrimods".equalsIgnoreCase(esquema) && "fila".equalsIgnoreCase(uri.getHost()) && partes.size() == 1) {
            return codigoValido(partes.get(0));
        }
        if ("https".equalsIgnoreCase(esquema) && hostDoSite().equalsIgnoreCase(uri.getHost())
                && partes.size() == 2 && "f".equals(partes.get(0))) {
            return codigoValido(partes.get(1));
        }
        return null;
    }

    static String hostDoSite() {
        String h = Uri.parse(BuildConfig.SITE_URL).getHost();
        return h == null ? "" : h;
    }

    /** O endereço da página do link (para copiar ou abrir no navegador). */
    public static String urlDaPagina(String codigo) {
        return BuildConfig.SITE_URL + "/f/" + codigo;
    }

    // ---- o link guardado enquanto o passo a passo passa pelo navegador, pela Play Store ou pelo login ----

    public static void guardar(Context c, String codigo) {
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit().putString("codigo", codigo).putLong("em", System.currentTimeMillis());
        // another link never inherits the permission to enter by itself
        if (codigo == null || !codigo.equals(p.getString(AUTOMATICO, null))) e.remove(AUTOMATICO);
        e.apply();
    }

    /** O link guardado nos últimos 30 min, ou null. */
    public static String guardado(Context c) {
        SharedPreferences p = prefs(c);
        String codigo = codigoValido(p.getString("codigo", null));
        if (codigo == null || System.currentTimeMillis() - p.getLong("em", 0) > GUARDADO_VALE_MS) return null;
        return codigo;
    }

    public static void esquecer(Context c) {
        prefs(c).edit().clear().apply();
    }

    // ---- (06/12, achado da segurança) quem pode entrar na fila sozinho ----
    // cricrimods://fila e o extra do SelectorActivity podem vir de qualquer app ou página (o esquema próprio não é verificado): com
    // eles a folha mostra o que falta e só entra depois de um toque da pessoa. Entra sozinho só o App Link https que o Android
    // verificou para este app (assetlinks.json do site), ou depois que a pessoa tocou num passo da folha deste mesmo link.

    private static final String AUTOMATICO = "automatico";

    /** O App Link https do site, verificado pelo Android para este app. Antes do Android 12 não dá para saber: false (pede o toque). */
    public static boolean linkVerificado(Context c, Uri uri) {
        if (uri == null || !"https".equals(uri.getScheme()) || uri.getPort() != -1 || !hostDoSite().equals(uri.getHost())
                || codigoDoLink(uri) == null) return false;
        if (android.os.Build.VERSION.SDK_INT < 31) return false;
        try {
            android.content.pm.verify.domain.DomainVerificationManager m =
                    c.getSystemService(android.content.pm.verify.domain.DomainVerificationManager.class);
            android.content.pm.verify.domain.DomainVerificationUserState s =
                    m == null ? null : m.getDomainVerificationUserState(c.getPackageName());
            Integer estado = s == null ? null : s.getHostToStateMap().get(uri.getHost());
            return estado != null && estado == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_VERIFIED;
        } catch (RuntimeException | android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Este link (o guardado agora) pode entrar sozinho: veio pelo App Link verificado ou a pessoa tocou num passo da folha. */
    public static void permitirAutomatico(Context c, String codigo) {
        if (codigoValido(codigo) == null) return;
        prefs(c).edit().putString(AUTOMATICO, codigo).apply();
    }

    /** Pode entrar sozinho? Só o link guardado (30 min) que foi permitido em {@link #permitirAutomatico}. */
    public static boolean automaticoPermitido(Context c, String codigo) {
        return codigo != null && codigo.equals(guardado(c)) && codigo.equals(prefs(c).getString(AUTOMATICO, null));
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- o estado da fila do link ----

    /** O que o servidor disse do link. {@code existe=false}: o link não vale mais (trocado). {@code status=0}: sem resposta. */
    public static final class Info {
        public final int status;
        public final boolean existe, aberta, aoVivo, comChave, euNaFila, euDono;
        public final String nick, id, twitch;
        public final int naFila;
        /** null: não sabemos (sem a chave, ou sem resposta). */
        public final Boolean twitchLigada;

        Info(int status, boolean comChave, JSONObject j) {
            this.status = status;
            this.comChave = comChave;
            existe = status == 200 && j != null;
            nick = j == null ? "" : limpo(j.optString("nick", ""), 24);
            aberta = j != null && j.optBoolean("aberta", false);
            aoVivo = j != null && j.optBoolean("aoVivo", false);
            naFila = j == null ? 0 : Math.max(0, j.optInt("naFila", 0));
            id = j == null ? "" : limpo(j.optString("id", ""), 80);
            euNaFila = j != null && j.optBoolean("euNaFila", false);
            euDono = j != null && j.optBoolean("euDono", false);
            twitchLigada = j != null && comChave && j.has("twitchLigada") ? j.optBoolean("twitchLigada", false) : null;
            String t = j == null ? "" : j.optString("twitch", "");
            twitch = t.startsWith("https://www.twitch.tv/") ? t : null;
        }

        /** O link não é de nenhuma fila (o dono trocou ou foi copiado pela metade). */
        public boolean naoVale() {
            return status == 404;
        }
    }

    /** Pergunta ao servidor pela fila do link (com a chave, se houver). Nunca lança; volta na linha da tela. */
    public static void consultar(Context context, String codigo, Fim<Info> fim) {
        Context app = context.getApplicationContext();
        rede.execute(() -> {
            Info info;
            String chave = ChaveBr.ler(app);
            try {
                Resposta r = chave != null
                        ? pedir("/api/mod/fila/link/" + codigo, chave)
                        : pedir("/f/" + codigo + "/dados", null);
                // a chave recusada (apagada no site): o estado público ainda serve para mostrar a fila
                if (chave != null && (r.status == 401 || r.status == 403)) {
                    chave = null;
                    r = pedir("/f/" + codigo + "/dados", null);
                }
                JSONObject j = r.status == 200 ? new JSONObject(r.corpo) : null;
                info = new Info(r.status, chave != null, j);
            } catch (Throwable t) {
                Log.w(TAG, "link da fila: " + t.getClass().getSimpleName());
                info = new Info(0, chave != null, null);
            }
            final Info pronto = info;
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

    private static Resposta pedir(String caminho, String chave) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(BuildConfig.SITE_URL + caminho).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept", "application/json");
            if (chave != null) c.setRequestProperty("Authorization", "Bearer " + chave);
            int status = c.getResponseCode();
            InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            return new Resposta(status, ler(in));
        } finally {
            c.disconnect();
        }
    }

    private static String ler(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream entrada = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = entrada.read(buf)) > 0) {
                if (out.size() + n > LIMITE_RESPOSTA) throw new IOException("Resposta grande demais");
                out.write(buf, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    static String limpo(String s, int max) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length() && b.length() < max; i++) {
            char ch = s.charAt(i);
            if (!Character.isISOControl(ch)) b.append(ch);
        }
        return b.toString().trim();
    }
}
