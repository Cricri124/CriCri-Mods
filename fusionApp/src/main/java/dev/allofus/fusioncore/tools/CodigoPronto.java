package dev.allofus.fusioncore.tools;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.system.Os;
import android.util.Log;

import java.io.File;
import java.util.List;

/**
 * CriCri Mods (21/12, ele: "faça abrir o jogo mais rápido"): o .NET que vai no app já tem código compilado dentro das DLLs dele, e o
 * carregador mandava ignorar e compilar tudo de novo em toda abertura. Aqui se decide se ESTA abertura usa o código pronto (e a lista do
 * que compilar adiantado, ver dotnet.cpp). Medido no Redmi: os segundos do meio da abertura caem.
 *
 * Como ninguém deixou escrito por que aquilo vinha desligado, tem volta automática: cada abertura fica marcada como "aberta" até o jogo
 * estar na tela e seguir vivo por {@link #VIVO_MS}. Se a próxima encontrar a marca ainda lá, a anterior não terminou:
 *  - o jogo caiu ou travou: volta ao jeito antigo já na próxima;
 *  - a pessoa fechou no meio: não conta (só conta se ficou parado tempo demais);
 *  - sumiu sem explicação (falta de memória, celular sem essa informação): conta 1, e com 2 seguidas volta.
 * Desligado, fica desligado até o app ou o Among Us mudar de versão. Uma abertura boa zera a conta.
 */
public final class CodigoPronto {
    private static final String TAG = "CodigoPronto";
    private static final String PREFS = "cricri_codigo_pronto";
    static final String VARIAVEL = "CRICRI_CODIGO_PRONTO", VARIAVEL_DA_LISTA = "CRICRI_LISTA_DO_JIT",
            VARIAVEL_DA_PARTIDA = "CRICRI_PARTIDA";

    static final int DESISTE_COM = 2;
    /** Do jogo na tela até o menu são uns 8 s no Redmi; 20 s de vida depois disso é uma abertura boa. */
    static final long VIVO_MS = 20_000;
    /** Fechar antes disto é a pessoa desistindo; depois disto, o jogo estava parado (a abertura inteira leva uns 15 s). */
    static final long PARADO_MS = 45_000;

    // o contexto do APP: na hora do jogoNaTela a tela aberta é a do jogo, com a pasta e o nome de pacote trocados pelos ganchos
    private static volatile Context app;

    private CodigoPronto() {}

    /** Chamado uma vez por abertura, antes de o jogo ser entregue: confere a anterior e diz ao carregador nativo o que usar nesta. */
    public static boolean preparar(Context context, String jogo) {
        app = context.getApplicationContext();
        boolean liga = false;
        try {
            SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String versao = versao(context, context.getPackageName()) + "/" + versao(context, jogo);
            boolean mesma = versao.equals(p.getString("versao", null));
            int pontos = mesma ? p.getInt("pontos", 0) : 0;
            long aberta = mesma ? p.getLong("aberta", 0) : 0;
            if (aberta != 0) {
                int peso = pesoDaUltima(context, aberta);
                pontos = Math.min(DESISTE_COM, pontos + peso);
                Log.i(TAG, "a abertura anterior nao terminou: +" + peso + " = " + pontos + " de " + DESISTE_COM);
            }
            liga = pontos < DESISTE_COM;
            // commit, não apply: se o jogo cair logo adiante, a marca já tem de estar no disco
            liga &= p.edit().putString("versao", versao).putInt("pontos", pontos).putLong("aberta", liga ? System.currentTimeMillis() : 0).commit();
            if (!mesma) apagar(pastaDaLista(context));
        } catch (Exception e) {
            Log.w(TAG, "nao decidi: " + e.getClass().getSimpleName());
            liga = false;
        }
        try {
            Os.setenv(VARIAVEL, liga ? "1" : "0", true);
            boolean adianta = liga && new File(pastaDaPartida(context), "CriCriPartida.dll").isFile();
            Os.setenv(VARIAVEL_DA_LISTA, adianta ? pastaDaLista(context).getAbsolutePath() : "", true);
            Os.setenv(VARIAVEL_DA_PARTIDA, adianta ? pastaDaPartida(context).getAbsolutePath() : "", true);
        } catch (Exception e) {
            Log.w(TAG, "setenv: " + e.getClass().getSimpleName());
            liga = false;
        }
        Log.i(TAG, liga ? "codigo pronto ligado" : "codigo pronto desligado");
        return liga;
    }

    /** O aviso "Carregando" sumiu e o jogo apareceu. Se ele ainda estiver vivo daqui a pouco, esta abertura foi boa. */
    static void jogoNaTela() {
        Context c = app;
        if (c != null) new Handler(Looper.getMainLooper()).postDelayed(() -> abriuBem(c), VIVO_MS);
    }

    static void abriuBem(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (p.getLong("aberta", 0) == 0) return;
        p.edit().putLong("aberta", 0).putInt("pontos", 0).apply();
        Log.i(TAG, "abertura boa");
    }

    private static int pesoDaUltima(Context context, long aberta) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return 1;
        ActivityManager am = context.getSystemService(ActivityManager.class);
        List<ApplicationExitInfo> saidas = am == null ? null : am.getHistoricalProcessExitReasons(context.getPackageName(), 0, 4);
        if (saidas != null) for (ApplicationExitInfo s : saidas) {
            // a mais nova primeiro; só o processo principal, e só depois de esta abertura ter começado
            if (!context.getPackageName().equals(s.getProcessName())) continue;
            return s.getTimestamp() < aberta ? 1 : peso(s.getReason(), s.getTimestamp() - aberta);
        }
        return 1;
    }

    /** Quanto pesa uma abertura que não terminou, pelo motivo que o Android guardou e por quanto tempo ela ficou aberta. */
    static int peso(int motivo, long duracaoMs) {
        switch (motivo) {
            case ApplicationExitInfo.REASON_CRASH:
            case ApplicationExitInfo.REASON_CRASH_NATIVE:
            case ApplicationExitInfo.REASON_ANR:
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
                return DESISTE_COM;
            case ApplicationExitInfo.REASON_USER_REQUESTED:
            case ApplicationExitInfo.REASON_USER_STOPPED:
                return duracaoMs > PARADO_MS ? 1 : 0;
            case ApplicationExitInfo.REASON_EXIT_SELF:   // o próprio app fechou para reabrir (tools/Reabrir)
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE:
                return 0;
            default:
                return 1;
        }
    }

    /** Onde fica a CriCriPartida.dll (na pasta privada do app, ao lado do .NET). */
    public static File pastaDaPartida(Context context) {
        return new File(context.getDir("fusion_runtime", Context.MODE_PRIVATE), "partida");
    }

    static File pastaDaLista(Context context) {
        return new File(context.getCodeCacheDir(), "lista-do-jit");
    }

    private static void apagar(File pasta) {
        File[] fs = pasta.listFiles();
        if (fs != null) for (File f : fs) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    @SuppressWarnings("deprecation")
    private static String versao(Context context, String pacote) {
        try {
            PackageInfo i = context.getPackageManager().getPackageInfo(pacote, 0);
            return i.versionCode + "." + i.lastUpdateTime;
        } catch (Exception e) {
            return "?";
        }
    }
}
