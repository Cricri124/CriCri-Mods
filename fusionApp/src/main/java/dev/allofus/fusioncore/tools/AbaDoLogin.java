package dev.allofus.fusioncore.tools;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.browser.customtabs.CustomTabsClient;
import androidx.browser.customtabs.CustomTabsServiceConnection;
import androidx.browser.customtabs.CustomTabsSession;

/**
 * (21/12, login fácil) O navegador do login já aquecido, para a aba abrir rápido ("demora carregar", queixa de dois jogadores).
 * Com o login vencido, a tela inicial pede ao navegador (Custom Tabs, API oficial) para ligar antes e buscar a página de contas da
 * Innersloth, que é pública e a mesma para todo mundo. O link do Google nunca é buscado antes: ele leva a conta da pessoa e só pode
 * sair com o toque dela. Nada de cookie, senha ou endereço da página passa por aqui.
 * Só na thread principal. Sem navegador com Custom Tabs, ou em celular com pouca memória, não faz nada e o login abre como sempre.
 */
public final class AbaDoLogin {
    private static final String TAG = "CriCriConta";

    private static Context app;
    private static CustomTabsServiceConnection ligacao;
    private static CustomTabsSession sessao;

    private AbaDoLogin() {}

    /** Chamado a cada volta à tela inicial enquanto falta login; repetir não faz nada. */
    public static void aquecer(Context context) {
        if (ligacao != null) return;
        Context aplicativo = context.getApplicationContext();
        ActivityManager memoria = (ActivityManager) aplicativo.getSystemService(Context.ACTIVITY_SERVICE);
        if (memoria == null || memoria.isLowRamDevice()) return;   // o navegador ligado à toa tiraria memória do jogo
        String navegador = CustomTabsClient.getPackageName(aplicativo, null);
        if (navegador == null) return;
        CustomTabsServiceConnection nova = new CustomTabsServiceConnection() {
            @Override public void onCustomTabsServiceConnected(@NonNull ComponentName nome, @NonNull CustomTabsClient cliente) {
                if (ligacao != this) return;   // soltou antes de ligar
                try {
                    cliente.warmup(0);
                    sessao = cliente.newSession(null);
                    if (sessao != null) sessao.mayLaunchUrl(Uri.parse(Conta.PAGINA_DA_INNERSLOTH), null, null);
                } catch (RuntimeException e) {
                    Log.w(TAG, "o navegador nao aqueceu: " + e.getClass().getSimpleName());
                    sessao = null;
                }
            }

            @Override public void onServiceDisconnected(ComponentName nome) {
                if (ligacao == this) soltar();   // o navegador fechou; a próxima volta à tela aquece de novo
            }
        };
        ligacao = nova;
        app = aplicativo;
        try {
            if (!CustomTabsClient.bindCustomTabsService(aplicativo, navegador, nova)) soltar();
        } catch (RuntimeException e) {
            Log.w(TAG, "nao liguei no navegador: " + e.getClass().getSimpleName());
            soltar();
        }
    }

    /** O login chegou, o jogo vai abrir ou a pessoa saiu do app: o navegador não precisa mais ficar ligado por nós. */
    public static void soltar() {
        CustomTabsServiceConnection velha = ligacao;
        ligacao = null;
        sessao = null;
        if (velha == null) return;
        try {
            app.unbindService(velha);
        } catch (RuntimeException e) {
            Log.w(TAG, "ja estava solto: " + e.getClass().getSimpleName());
        }
    }

    /** A sessão aquecida, ou null (a aba abre do mesmo jeito, só sem a vantagem). */
    static CustomTabsSession sessao() {
        return sessao;
    }
}
