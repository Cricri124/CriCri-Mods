package dev.allofus.fusioncore.tools;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import dev.allofus.fusioncore.BuildConfig;

/**
 * O aviso "O CriCri está ao vivo!" (pedido do dono, 17/11/2026: "faça uma notificação do app quando eu entrar em live"). Sem push: a cada
 * ~15 min (AlarmManager inexato, o Android junta com outros e pode atrasar), o app pergunta ao servidor quem está ao vivo com a fila aberta
 * (GET /api/mod/fila/aovivo, com a chave do mod do {@link ChaveBr}) e avisa uma vez por live por dia. Tocar abre o app. Sem a chave, nada.
 */
public final class AvisoDeLive extends BroadcastReceiver {
    private static final String TAG = "CriCriMods";
    private static final String CANAL = "cricri_lives";
    private static final String PREFS = "aviso_de_live";
    private static final int ID = 7201;

    /** Liga a pergunta periódica (chamado ao abrir o app e depois de ligar o celular). */
    public static void agendar(Context context) {
        try {
            Context app = context.getApplicationContext();
            AlarmManager alarmes = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (alarmes == null) return;
            alarmes.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                    AlarmManager.INTERVAL_FIFTEEN_MINUTES, pendente(app));
        } catch (Throwable t) {
            Log.w(TAG, "aviso de live: agendar: " + t.getClass().getSimpleName());
        }
    }

    /** Tira o aviso da barra (o botão ENTRAR NA FILA dele foi tocado: o aviso já cumpriu o papel). */
    public static void fechar(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID);
    }

    private static PendingIntent pendente(Context app) {
        Intent i = new Intent(app, AvisoDeLive.class).setAction("dev.allofus.fusioncore.AVISO_DE_LIVE");
        return PendingIntent.getBroadcast(app, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        if (intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            agendar(app);
            return;
        }
        PendingResult fim = goAsync();
        new Thread(() -> {
            try {
                perguntar(app);
            } catch (Throwable t) {
                Log.w(TAG, "aviso de live: " + t.getClass().getSimpleName());
            }
            try {
                // (06/12) the notification center rides on the same ~15 min check
                CentralDeAvisos.avisarNoAndroid(app);
            } catch (Throwable t) {
                Log.w(TAG, "avisos: " + t.getClass().getSimpleName());
            }
            try {
                // (06/12) the Sábado CriCri: once when it goes live, once when a summary brings a reward for the account
                SabadoDoApp.avisarNoAndroid(app);
            } catch (Throwable t) {
                Log.w(TAG, "sabado: " + t.getClass().getSimpleName());
            } finally {
                fim.finish();
            }
        }, "CriCriAvisoDeLive").start();
    }

    private static void perguntar(Context app) throws Exception {
        String chave = ChaveBr.ler(app);
        if (chave == null) return;
        HttpURLConnection c = (HttpURLConnection) new URL(BuildConfig.SITE_URL + "/api/mod/fila/aovivo").openConnection();
        String corpo;
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Authorization", "Bearer " + chave);
            c.setRequestProperty("Accept", "application/json");
            if (c.getResponseCode() != 200) return;
            try (InputStream in = c.getInputStream()) {
                corpo = new String(ler(in), StandardCharsets.UTF_8);
            }
        } finally {
            c.disconnect();
        }

        JSONArray lives = new JSONObject(corpo).optJSONArray("lives");
        if (lives == null) return;
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String hoje = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(new java.util.Date());
        for (int i = 0; i < lives.length(); i++) {
            JSONObject l = lives.optJSONObject(i);
            if (l == null || !l.optBoolean("aoVivo", false) || !l.optBoolean("filaAberta", false) || l.optBoolean("euNaFila", false)) continue;
            String id = l.optString("id", "");
            String marca = id + ":" + hoje;
            if (id.isEmpty() || marca.equals(prefs.getString("avisou:" + id, ""))) continue;
            prefs.edit().putString("avisou:" + id, marca).apply();
            String url = l.optString("url", "");
            avisar(app, limpo(l.optString("nick", "O CriCri"), 24), l.optInt("naFila", 0), id,
                    url.startsWith("https://www.twitch.tv/") ? url : null);
            return;   // um aviso por vez
        }
    }

    private static void avisar(Context app, String nick, int naFila, String id, String url) {
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CANAL, "Lives ao vivo", NotificationManager.IMPORTANCE_DEFAULT));
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        // (22/11, ele: "notificação [...] um botão pra assistir live ou entrar na fila") tocar abre o app com o cartão da live em cima;
        // ENTRAR NA FILA entra (logando antes, se o login venceu) e abre o jogo; ASSISTIR abre a live na Twitch
        Intent abrir = new Intent(app, dev.allofus.fusioncore.SelectorActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent toque = PendingIntent.getActivity(app, 1, abrir, flags);
        Intent entrar = new Intent(abrir).putExtra(dev.allofus.fusioncore.SelectorActivity.EXTRA_ENTRAR_NA_FILA, id);
        PendingIntent naFilaJa = PendingIntent.getActivity(app, 2, entrar, flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(app, CANAL) : new Notification.Builder(app);
        b.setSmallIcon(dev.allofus.fusioncore.R.drawable.ic_notificacao)
                .setColor(app.getColor(dev.allofus.fusioncore.R.color.cricri_accent))
                .setContentTitle(nick + " está ao vivo!")
                .setContentText(naFila > 0 ? "A fila está aberta (" + naFila + " na fila)." : "A fila está aberta.")
                .setAutoCancel(true);
        b.setContentIntent(toque);
        b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon) null, app.getString(dev.allofus.fusioncore.R.string.live_entrar), naFilaJa).build());
        if (url != null) {
            Intent ver = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon) null, app.getString(dev.allofus.fusioncore.R.string.live_assistir),
                    PendingIntent.getActivity(app, 3, ver, flags)).build());
        }
        try {
            nm.notify(ID, b.build());
        } catch (SecurityException e) {
            Log.w(TAG, "aviso de live: sem permissão de notificação");
        }
    }

    private static byte[] ler(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > 64 * 1024) break;
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

    private static String limpo(String s, int max) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; s != null && i < s.length() && b.length() < max; i++) {
            char ch = s.charAt(i);
            b.append(Character.isISOControl(ch) ? ' ' : ch);
        }
        return b.toString().trim();
    }
}
