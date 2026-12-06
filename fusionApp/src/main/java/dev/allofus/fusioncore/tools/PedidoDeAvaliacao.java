package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import dev.allofus.fusioncore.BuildConfig;

/**
 * CriCri Mods (06/12, ele: "queria que ja nao visse o app com poucas avaliaçoes, faça uma tela pra pedir avaliaçao nas regras da
 * playstore"): WHEN to ask for a rating on the Play Store.
 *
 * Only after a good moment, never on the first opening, in the middle of the game or right after an error:
 *  - the 3rd game session of at least 10 minutes that ended without the game closing by itself (counted since the last ask), or
 *  - a replay exported to a video.
 * At most once every 30 days (kept here). Only in the builds that come from the Play (stable and beta).
 *
 * Play rules kept by whoever shows the ask: no reward for rating, no "5 estrelas", and no "gostou?" first (everyone who chooses
 * to rate goes to the same Play page).
 */
public final class PedidoDeAvaliacao {
    private static final String PREFS = "cricri_avaliacao";
    private static final String INICIO = "sessao_inicio", SINAL = "sessao_sinal", BOAS = "sessoes_boas", EXPORTOU = "exportou",
            PEDIU_EM = "pediu_em";
    static final long SESSAO_BOA_MS = 10 * 60 * 1000L;
    static final int SESSOES_PARA_PEDIR = 3;
    static final long INTERVALO_MS = 30L * 24 * 60 * 60 * 1000L;

    private static volatile Context app;

    private PedidoDeAvaliacao() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** A game screen was created (GameRuntime). The session starts at the first one. */
    public static void jogoAbriu(Context context) {
        if (context == null) return;
        Context c = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        app = c;
        SharedPreferences p = prefs(c);
        long agora = System.currentTimeMillis();
        if (p.getLong(INICIO, 0) == 0) p.edit().putLong(INICIO, agora).putLong(SINAL, agora).apply();
    }

    /** The game went to the background (or is closing): the last moment we know it was being played. */
    public static void jogoPausou() {
        Context c = app;
        if (c == null) return;
        SharedPreferences p = prefs(c);
        if (p.getLong(INICIO, 0) != 0) p.edit().putLong(SINAL, System.currentTimeMillis()).apply();
    }

    /** CriCri Replay saved a video: a good moment. */
    public static void videoExportado(Context context) {
        if (context != null) prefs(context).edit().putBoolean(EXPORTOU, true).apply();
    }

    /**
     * Back on the home screen with the game closed: the session that was open is counted if it was long enough and the game did not
     * close by itself (teveErro = a new error report is waiting).
     */
    public static void fecharSessao(Context context, boolean teveErro) {
        SharedPreferences p = prefs(context);
        long inicio = p.getLong(INICIO, 0);
        if (inicio == 0) return;
        long duracao = p.getLong(SINAL, inicio) - inicio;
        SharedPreferences.Editor e = p.edit().remove(INICIO).remove(SINAL);
        if (!teveErro && duracao >= SESSAO_BOA_MS) e.putInt(BOAS, p.getInt(BOAS, 0) + 1);
        e.apply();
    }

    /** True when this is a good moment to ask (see the class comment). */
    public static boolean horaDePedir(Context context, boolean teveErro) {
        if (teveErro || !daPlay()) return false;
        SharedPreferences p = prefs(context);
        long pediu = p.getLong(PEDIU_EM, 0);
        long agora = System.currentTimeMillis();
        if (pediu > 0 && agora - pediu >= 0 && agora - pediu < INTERVALO_MS) return false;
        return p.getInt(BOAS, 0) >= SESSOES_PARA_PEDIR || p.getBoolean(EXPORTOU, false);
    }

    /** The ask was shown (whatever the answer): wait 30 days and count the good moments again. */
    public static void marcarPedido(Context context) {
        prefs(context).edit().putLong(PEDIU_EM, System.currentTimeMillis()).putInt(BOAS, 0).putBoolean(EXPORTOU, false).apply();
    }

    /** The builds that are installed from the Play (the site and the test builds have no Play page to send people to). */
    public static boolean daPlay() {
        return "stable".equals(BuildConfig.CANAL) || "beta".equals(BuildConfig.CANAL);
    }

    /** The app's page on the Play Store: the Play app when there is one, else the web page. */
    public static Intent paginaNaLoja(Context context) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + context.getPackageName()))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static Intent paginaNaWeb(Context context) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + context.getPackageName()))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Opens the app's Play page (Play app, or the browser). */
    public static boolean abrirPagina(Context context) {
        try {
            context.startActivity(paginaNaLoja(context));
            return true;
        } catch (android.content.ActivityNotFoundException e) {
            try {
                context.startActivity(paginaNaWeb(context));
                return true;
            } catch (android.content.ActivityNotFoundException e2) {
                return false;
            }
        }
    }
}
