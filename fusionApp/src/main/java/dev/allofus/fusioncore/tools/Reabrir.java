package dev.allofus.fusioncore.tools;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;

import dev.allofus.fusioncore.BuildConfig;

/**
 * CriCri Mods (06/12/2026, frente Play Store): depois de gerar o interop, o jogo reabre sozinho.
 *
 * Por quê: gerar o interop no celular (primeira abertura sem pacote, ou o Among Us atualizou antes do app) leva o processo a 2,2 GB no
 * emulador de 2,5 GB e a 3,0–3,1 GB no Redmi 14C, e o .NET não devolve essa memória: o jogo seguia com 1,66 GB, contra ~800 MB numa
 * abertura normal. Foi o que derrubou os celulares de 3,6 GB depois de alguns minutos. Reabrindo logo que o interop fica pronto (o BepInEx
 * passa para o Chainloader), o jogo começa do zero com o interop já no lugar.
 *
 * Como: o processo do jogo abre a ReabrirActivity (processo ":reabrir", sem tela) e sai. Ela espera o processo do jogo sumir e abre o
 * jogo de novo pelo mesmo caminho do atalho "Among Us com mods" (EntradaRapidaActivity).
 *
 * Travas: só se o assembly-hash.txt do interop foi escrito DESTE processo (gerou agora, não é uma abertura normal), só se o interop está
 * inteiro (Integridade.interopTerminado) e no máximo uma vez a cada 15 minutos (se gerar de novo depois de reabrir, segue sem reabrir).
 */
public final class Reabrir {
    private static final String TAG = "Reabrir";
    static final String PREFS = "reabrir";
    static final String ULTIMA = "ultima";
    static final long INTERVALO_MS = 15 * 60 * 1000L;
    public static final String EXTRA_PID = "pid";

    private Reabrir() {}

    /** Puro: reabrir agora? hash = hora do assembly-hash.txt (0 se não existe); inicio = quando este processo começou. */
    static boolean deveReabrir(boolean terminado, long hash, long inicio, long ultima, long agora) {
        if (!terminado || hash <= 0) return false;
        if (hash < inicio - 2000L) return false;   // o interop é de antes desta abertura: nada foi gerado agora
        return ultima <= 0 || agora - ultima >= INTERVALO_MS || agora < ultima;
    }

    /** Hora (relógio de parede) em que este processo começou. */
    static long inicioDoProcesso() {
        return System.currentTimeMillis() - (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime());
    }

    /** Do JniBridge, quando o BepInEx sai da geração do interop. true = o processo vai sair para o jogo reabrir. */
    public static boolean depoisDeGerar(Activity activity) {
        try {
            File interop = new File(Utilities.getExternalFusionCoreDirectory(BuildConfig.TARGET_PACKAGE, null), "BepInEx/interop");
            File hash = new File(interop, InteropPronto.HASH);
            SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long agora = System.currentTimeMillis();
            boolean terminado = Integridade.interopTerminado(interop);
            if (!deveReabrir(terminado, hash.lastModified(), inicioDoProcesso(), prefs.getLong(ULTIMA, 0L), agora)) {
                Log.i(TAG, "Nao reabre (interop inteiro: " + terminado + ")");
                return false;
            }
            Log.i(TAG, "Interop gerado agora: reabrindo o jogo para ele comecar sem a memoria da geracao");
            // a tela do jogo tem o contexto (e o nome de pacote) do Among Us: a activity é a do app, pelo nome completo
            Intent intent = new Intent().setClassName(BuildConfig.APPLICATION_ID, dev.allofus.fusioncore.ReabrirActivity.class.getName());
            intent.putExtra(EXTRA_PID, Process.myPid());
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            activity.startActivity(intent);
            prefs.edit().putLong(ULTIMA, agora).commit();
            activity.finishAffinity();
            Runtime.getRuntime().exit(0);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Reabrir nao deu, o jogo segue: " + t);
            return false;
        }
    }
}
