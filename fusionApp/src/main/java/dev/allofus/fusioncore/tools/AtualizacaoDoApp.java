package dev.allofus.fusioncore.tools;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

import dev.allofus.fusioncore.R;

/**
 * CriCri Mods 0.3.6 (04/12, the CriCri: "eu quero um sistema no apk que ele fala quando tem atualizaçao disponivel e pra atualizar
 * com um botao").
 *
 * Where the new version comes from: the "app" field of the SIGNED catalog the app already downloads for the mods (ModsRemotos,
 * https://cricribr.com.br/mods/catalogo.json + .sig). No other request, no other key: a catalog that fails the signature is never
 * read, so nobody but the CriCri's PC can offer an APK. The format (docs/atualizacao-do-app.md):
 *
 *     "app": { "versionCode": 11, "versao": "0.3.7", "url": "https://cricribr.com.br/mods/CriCri-Mods-0.3.7.apk",
 *              "sha256": "<64 hex>", "tamanho": 123456789 }
 *
 * An app before 0.3.6 ignores the field (it reads the catalog with opt* and never looks at unknown keys).
 *
 * What protects the player: only https://cricribr.com.br/...apk; the download is checked against the signed size and sha256
 * BEFORE the Android installer sees it (a wrong one is deleted); and the Android itself refuses an APK signed with another key
 * than the installed app (the error message says so). The notice waits while the game is open, "Depois" hides that version for
 * 24 h, and the downloaded APK is deleted when the install fails, when its hash is wrong, and once the new version is running.
 */
public final class AtualizacaoDoApp {
    static final String HOST = "cricribr.com.br";
    static final long LIMITE_APK = 400L * 1024 * 1024;
    /** Room left on the phone besides the APK itself (the installer copies it once more). */
    static final long FOLGA = 64L * 1024 * 1024;
    static final long ADIAR_MS = 24L * 60 * 60 * 1000;
    private static final String PREFS = "cricri_atualizacao_app";
    private static final String PASTA = "atualizacao";
    /** The broadcast the Android installer sends back (to SelectorActivity's receiver, not exported). */
    public static final String ACAO_RESULTADO = "br.com.cricribr.mods.ATUALIZACAO_RESULTADO";

    private AtualizacaoDoApp() {}

    /** A new version offered by the signed catalog. */
    public static final class Oferta {
        public final int versionCode;
        public final String versao;
        public final String url;
        public final String sha256;
        public final long tamanho;

        Oferta(int versionCode, String versao, String url, String sha256, long tamanho) {
            this.versionCode = versionCode;
            this.versao = versao;
            this.url = url;
            this.sha256 = sha256;
            this.tamanho = tamanho;
        }
    }

    /** Why the update did not go on; mensagem is the line shown above "Tentar de novo". */
    public static final class Falha extends Exception {
        public final int mensagem;

        Falha(int mensagem, String motivo) {
            super(motivo);
            this.mensagem = mensagem;
        }
    }

    public interface Progresso {
        void em(long feito, long total);
    }

    // ---------------- checks (pure: no network) ----------------

    /** The catalog's "app" field, or null when it is missing or any part of it is wrong (then nothing is offered). */
    static Oferta ler(JSONObject app) {
        if (app == null) return null;
        if (!(app.opt("versionCode") instanceof Number) || !(app.opt("tamanho") instanceof Number)
                || !(app.opt("versao") instanceof String) || !(app.opt("url") instanceof String)
                || !(app.opt("sha256") instanceof String)) return null;
        int codigo = app.optInt("versionCode", 0);
        String versao = app.optString("versao", "").trim();
        String url = app.optString("url", "");
        String sha = app.optString("sha256", "").toLowerCase(Locale.ROOT);
        long tamanho = app.optLong("tamanho", 0);
        if (((Number) app.opt("versionCode")).doubleValue() != codigo
                || ((Number) app.opt("tamanho")).doubleValue() != tamanho) return null;
        if (codigo <= 0 || versao.isEmpty() || versao.length() > 20) return null;
        if (!urlPermitida(url) || !sha.matches("[0-9a-f]{64}")) return null;
        if (tamanho <= 0 || tamanho > LIMITE_APK) return null;
        return new Oferta(codigo, versao, url, sha, tamanho);
    }

    /** https://cricribr.com.br/<...>.apk only: no other host, port, user or scheme. */
    static boolean urlPermitida(String url) {
        if (url == null || url.length() > 300) return false;
        try {
            URI u = new URI(url);
            return "https".equals(u.getScheme()) && HOST.equals(u.getHost()) && u.getRawUserInfo() == null
                    && (u.getPort() == -1 || u.getPort() == 443) && u.getRawQuery() == null && u.getRawFragment() == null
                    && u.getRawPath() != null && u.getRawPath().endsWith(".apk") && !u.getRawPath().contains("..");
        } catch (Exception e) {
            return false;
        }
    }

    /** What to show, from a catalog that already passed the signature check (null = nothing). */
    static Oferta escolher(ModsRemotos.Catalogo catalogo, int instalado, SharedPreferences prefs, long agora) {
        if (catalogo == null) return null;
        Oferta o = ler(catalogo.app);
        if (o == null || o.versionCode <= instalado) return null;
        if (adiada(prefs, o.versionCode, agora)) return null;
        return o;
    }

    static boolean adiada(SharedPreferences prefs, int versionCode, long agora) {
        return prefs.getInt("adiada_versao", 0) == versionCode && agora < prefs.getLong("adiada_ate", 0);
    }

    static void adiar(SharedPreferences prefs, int versionCode, long agora) {
        prefs.edit().putInt("adiada_versao", versionCode).putLong("adiada_ate", agora + ADIAR_MS).apply();
    }

    // ---------------- what the home screen uses ----------------

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The version to offer now, or null. Reads the signed catalog on disk (checked again); no network here. With nothing to offer, a
     *  leftover APK (the version now installed, or one the catalog no longer offers) is deleted. */
    public static Oferta disponivel(Context context, int instalado) {
        Oferta o = ModsRemotos.ligado() ? escolher(ModsRemotos.atual(context), instalado, prefs(context), System.currentTimeMillis()) : null;
        if (o == null) apagarBaixados(context, null);
        return o;
    }

    /** "Depois": this version leaves the home screen for 24 h. */
    public static void adiar(Context context, Oferta o) {
        adiar(prefs(context), o.versionCode, System.currentTimeMillis());
    }

    static File pasta(Context context) {
        return new File(context.getCacheDir(), PASTA);
    }

    /** Deletes every downloaded APK but the one kept (null = all). */
    public static void apagarBaixados(Context context, File manter) {
        File[] todos = pasta(context).listFiles();
        if (todos == null) return;
        for (File f : todos) if (manter == null || !f.equals(manter)) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    /** Downloads the APK (blocking: call it off the main thread), checks size and sha256 and returns it. A complete one from an earlier
     *  tap is reused. */
    public static synchronized File baixar(Context context, Oferta o, Progresso progresso) throws Falha {
        if (Thread.currentThread().isInterrupted()) throw new Falha(R.string.atualizacao_erro_rede, "download interrompido");
        File dir = pasta(context);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Falha(R.string.atualizacao_erro_espaco, "sem pasta " + dir);
        File destino = new File(dir, "CriCri-Mods-" + o.versionCode + ".apk");
        apagarBaixados(context, destino);
        if (destino.isFile()) {
            try {
                conferir(destino, o);
                return destino;
            } catch (Falha f) {
                //noinspection ResultOfMethodCallIgnored
                destino.delete();
            }
        }
        if (dir.getUsableSpace() < o.tamanho + FOLGA) throw new Falha(R.string.atualizacao_erro_espaco, "pouco espaco");
        File temp = new File(dir, destino.getName() + ".parte");
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(o.url).openConnection();
            con.setConnectTimeout(10000);
            con.setReadTimeout(30000);
            con.setInstanceFollowRedirects(false);
            try {
                if (con.getResponseCode() != 200) throw new IOException("HTTP " + con.getResponseCode());
                try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(temp, false)) {
                    copiar(in, out, o, progresso);
                }
            } finally {
                con.disconnect();
            }
        } catch (Falha f) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw f;
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new Falha(R.string.atualizacao_erro_rede, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        try {
            conferir(temp, o);
        } catch (Falha f) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw f;
        }
        if (!temp.renameTo(destino)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new Falha(R.string.atualizacao_erro_espaco, "nao movi " + temp);
        }
        return destino;
    }

    /** Nunca descarta bytes extras para fazer um download maior parecer ter o tamanho correto. */
    static void copiar(InputStream in, OutputStream out, Oferta o, Progresso progresso) throws IOException, Falha {
        byte[] buffer = new byte[64 * 1024];
        long feito = 0;
        while (true) {
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("download interrompido");
            int n = in.read(buffer);
            if (n == -1) return;
            feito += n;
            if (feito > o.tamanho) throw new Falha(R.string.atualizacao_erro_hash, "download maior que o tamanho informado");
            out.write(buffer, 0, n);
            if (progresso != null) progresso.em(feito, o.tamanho);
        }
    }

    /** The file is exactly the signed one (size and sha256), or Falha(hash). */
    static void conferir(File apk, Oferta o) throws Falha {
        if (apk.length() != o.tamanho) throw new Falha(R.string.atualizacao_erro_hash, "tamanho " + apk.length() + " != " + o.tamanho);
        String sha;
        try {
            sha = sha256(apk);
        } catch (IOException e) {
            throw new Falha(R.string.atualizacao_erro_hash, "nao li " + apk);
        }
        if (!sha.equalsIgnoreCase(o.sha256)) throw new Falha(R.string.atualizacao_erro_hash, "sha256 " + sha + " != " + o.sha256);
    }

    static String sha256(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) md.update(buffer, 0, n);
            StringBuilder hex = new StringBuilder(64);
            for (byte b : md.digest()) hex.append(String.format(Locale.ROOT, "%02x", b));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------------- the Android installer ----------------

    /** Android 8+: this app may install apps ("Instalar apps desconhecidos" for the CriCri Mods). */
    public static boolean podeInstalar(Context context) {
        return Build.VERSION.SDK_INT < 26 || context.getPackageManager().canRequestPackageInstalls();
    }

    /** The Android screen where the person allows this app to install the update. */
    public static Intent telaDaPermissao(Context context) {
        return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.getPackageName()));
    }

    /** Hands the checked APK to the Android installer (a session of PackageInstaller). The answer (confirm, done or the error) comes
     *  as ACAO_RESULTADO to the app's own receiver. */
    public static void instalar(Context context, File apk) throws IOException {
        PackageInstaller instalador = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        params.setSize(apk.length());
        int id = instalador.createSession(params);
        try (PackageInstaller.Session sessao = instalador.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = sessao.openWrite("base.apk", 0, apk.length())) {
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                sessao.fsync(out);
            }
            Intent resultado = new Intent(ACAO_RESULTADO).setPackage(context.getPackageName());
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pendente = PendingIntent.getBroadcast(context, id, resultado, flags);
            sessao.commit(pendente.getIntentSender());
        } catch (IOException | RuntimeException e) {
            try { instalador.abandonSession(id); } catch (Exception ignorado) { /* already gone */ }
            throw e;
        }
    }

    /** The line for an installer answer that is not success/confirm/cancel (0 = none to show). */
    public static int mensagemDoStatus(int status) {
        switch (status) {
            case PackageInstaller.STATUS_SUCCESS:
            case PackageInstaller.STATUS_PENDING_USER_ACTION:
            case PackageInstaller.STATUS_FAILURE_ABORTED:
                return 0;
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                return R.string.atualizacao_erro_espaco;
            default:
                // CONFLICT / INCOMPATIBLE / INVALID / BLOCKED: almost always an APK signed with another key than the installed app
                return R.string.atualizacao_erro_instalar;
        }
    }
}
