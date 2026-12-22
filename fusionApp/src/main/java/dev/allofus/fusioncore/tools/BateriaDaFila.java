package dev.allofus.fusioncore.tools;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;

import java.util.List;
import java.util.Locale;

import dev.allofus.fusioncore.R;

/**
 * CriCri Mods (22/12/2026, o CriCri: "pede pra desligar a otimização de bateria, não sei se todos os celulares têm isso"): quem espera na fila
 * da live com o jogo em segundo plano pode deixar o app sem restrição de bateria, para o celular não fechar o jogo no meio da espera.
 *
 * Só quem já ficou na fila vê o pedido, uma vez, com AGORA NÃO. Ele volta uma única vez, e só se o sistema fechou o jogo durante a espera.
 * Sem permissão nova: o app só abre a tela do próprio Android, e a pessoa escolhe lá. Quem já está sem restrição não vê nada.
 */
public final class BateriaDaFila {
    private static final String TAG = "CriCriFila";
    private static final String PREFS = "bateria_da_fila";
    private static final String FICOU = "ficou", PEDIU = "pediu", ESPERANDO = "esperando", FECHOU = "fechou";

    private BateriaDaFila() {}

    // ---------------- o que a espera na fila anota (BolhaDaFila) ----------------

    static void comecouAEsperar(Context c) {
        conferirQueda(c);
        prefs(c).edit().putBoolean(FICOU, true).putLong(ESPERANDO, System.currentTimeMillis()).apply();
    }

    static void parouDeEsperar(Context c) {
        prefs(c).edit().remove(ESPERANDO).apply();
    }

    /** A espera anterior não terminou direito: foi o sistema que fechou o jogo? */
    private static void conferirQueda(Context c) {
        long desde = prefs(c).getLong(ESPERANDO, 0);
        if (desde == 0) return;
        SharedPreferences.Editor e = prefs(c).edit().remove(ESPERANDO);
        if (sistemaFechou(c, desde)) e.putBoolean(FECHOU, true);
        e.apply();
    }

    private static boolean sistemaFechou(Context c, long desde) {
        if (Build.VERSION.SDK_INT < 30) return false;
        try {
            List<ApplicationExitInfo> saidas = c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(c.getPackageName(), 0, 4);
            for (ApplicationExitInfo s : saidas) {
                if (s.getTimestamp() < desde || !c.getPackageName().equals(s.getProcessName())) continue;
                int r = s.getReason();
                return r == ApplicationExitInfo.REASON_LOW_MEMORY || r == ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE
                        || r == ApplicationExitInfo.REASON_OTHER || r == ApplicationExitInfo.REASON_SIGNALED && s.getStatus() == 9;
            }
        } catch (Throwable t) {
            Log.w(TAG, "saidas: " + t.getClass().getSimpleName());
        }
        return false;
    }

    // ---------------- o pedido (SelectorActivity) ----------------

    static boolean comRestricao(Context c) {
        if (Build.VERSION.SDK_INT < 23) return false;
        try {
            PowerManager p = c.getSystemService(PowerManager.class);
            return p != null && !p.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    /** Nunca com a pessoa sendo chamada: aí ela precisa entrar. */
    public static boolean devePedir(Context c) {
        if (!BolhaDaFila.ligada()) conferirQueda(c);
        SharedPreferences p = prefs(c);
        int vezes = p.getInt(PEDIU, 0);
        boolean hora = vezes == 0 ? p.getBoolean(FICOU, false) : vezes == 1 && p.getBoolean(FECHOU, false);
        return hora && !BolhaDaFila.foiChamado() && comRestricao(c);
    }

    public static void marcarPedido(Context c) {
        SharedPreferences p = prefs(c);
        p.edit().putInt(PEDIU, p.getInt(PEDIU, 0) + 1).putBoolean(FECHOU, false).apply();
    }

    /** O caminho escrito é o da tela que {@link #abrir} abre. Só a Xiaomi foi conferida num aparelho; as outras leem o texto geral. */
    public static int texto() {
        return xiaomi() ? R.string.bateria_texto_xiaomi : R.string.bateria_texto;
    }

    private static boolean xiaomi() {
        String m = String.valueOf(Build.MANUFACTURER).toLowerCase(Locale.ROOT);
        return m.equals("xiaomi") || m.equals("redmi") || m.equals("poco");
    }

    /** Abre a tela do Android com menos passos até a bateria deste app. false: o aparelho não tem nenhuma delas. */
    public static boolean abrir(Context c) {
        Uri eu = Uri.parse("package:" + c.getPackageName());
        return tentar(c, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, eu))
                || Build.VERSION.SDK_INT >= 23 && tentar(c, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                || tentar(c, new Intent(Settings.ACTION_SETTINGS));
    }

    private static boolean tentar(Context c, Intent i) {
        try {
            c.startActivity(i);
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "tela da bateria: " + t.getClass().getSimpleName());
            return false;
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
