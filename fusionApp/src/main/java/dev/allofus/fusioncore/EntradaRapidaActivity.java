package dev.allofus.fusioncore;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import dev.allofus.fusioncore.hooks.GameRuntime;
import dev.allofus.fusioncore.tools.Conta;
import dev.allofus.fusioncore.tools.VoltaSozinha;

/**
 * CriCri Mods: the second icon on the home screen ("Jogar com mods"). One tap opens Among Us with the mods.
 *  - game already open: just brings it back (never starts a second one);
 *  - the player uses a Google login and it expired: opens the login tab, and after its ✓ the game opens by itself (ContaActivity
 *    sees the flag); back from the tab without the ✓: the login sheet (FolhaDoLogin: sign in again, or play as guest);
 *  - otherwise: straight into the game, through the home screen's own launch flow (permissions, metadata).
 */
public class EntradaRapidaActivity extends AppCompatActivity {
    private static final String PREFS = "cricri_entrada_rapida";
    private static final String JOGAR_DEPOIS_DO_LOGIN = "jogar_depois_do_login";
    private static final String CONVIDADO = "convidado";
    private static final String VOLTAR_PARA_A_CONTA = "voltar_para_a_conta";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (GameRuntime.jogoAberto()) {
            GameRuntime.voltarAoJogo(this);
            return;
        }
        if (!amongUsInstalado()) {
            abrirInicio(false);
            return;
        }
        Conta.Login login = Conta.carregar(this);
        String lembrado = Conta.nomeLembrado(this);
        boolean precisaEntrar = lembrado != null && (login == null || !login.valido());
        if (!precisaEntrar) {
            abrirInicio(true);
            return;
        }
        if (abrirLoginDireto(this)) {
            finish();
            return;
        }
        // (21/12) back from a login tab left without the ✓: the sheet with the 3 steps (the drawing shows where the ✓ is)
        FolhaDoLogin.mostrar(this, true, true, true, this::entrarEDepoisJogar, () -> abrirInicio(true), this::finish);
    }

    private void entrarEDepoisJogar() {
        marcarJogarDepoisDoLogin(this, true);
        if (Conta.abrirLogin(this)) {
            Toast.makeText(this, lembreteDoLogin(this), Toast.LENGTH_LONG).show();
        } else {
            marcarJogarDepoisDoLogin(this, false);
            Toast.makeText(this, R.string.conta_sem_navegador, Toast.LENGTH_LONG).show();
        }
        finish();
    }

    // The home screen, optionally told to press PLAY by itself.
    private void abrirInicio(boolean jogar) {
        Intent inicio = new Intent(this, SelectorActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (jogar) inicio.putExtra(SelectorActivity.EXTRA_JOGAR_AGORA, true);
        startActivity(inicio);
        finish();
    }

    private boolean amongUsInstalado() {
        try {
            getPackageManager().getPackageInfo(BuildConfig.TARGET_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /**
     * (06/12, ele: "pq nao fazer um sistema automatico que ja da esse comando do V") Login expired: go straight to the
     * login tab on the remembered account, without asking first. He only taps the ✓ and the game starts. The ✓ itself
     * cannot be skipped: the Google token (1 hour) only exists in the browser, on Innersloth's page.
     * A tab opened in the last 15 minutes and left without the ✓ falls back to the login sheet (FolhaDoLogin, with "Jogar como
     * convidado"), so closing the tab never loops back into it.
     */
    static boolean abrirLoginDireto(android.app.Activity tela) {
        if (Conta.loginFoiPedido(tela)) return false;
        marcarJogarDepoisDoLogin(tela, true);
        if (Conta.abrirLogin(tela)) {
            Toast.makeText(tela, lembreteDoLogin(tela), Toast.LENGTH_LONG).show();
            return true;
        }
        marcarJogarDepoisDoLogin(tela, false);
        return false;
    }

    /** O que dizer enquanto a aba do login abre: com a volta sozinha ligada não há ✓ para tocar. */
    static int lembreteDoLogin(Context context) {
        return Conta.renovaSozinho(context) ? R.string.login_auto_renovando
                : VoltaSozinha.ligada(context) && VoltaSozinha.soComLogin(context) ? R.string.login_auto_escolha : R.string.login_lembrete;
    }

    /** (21/12) The login was asked from the "Conta" tab: after the ✓ the app comes back to it, not to "Início". */
    static void marcarVoltarParaAConta(Context context, boolean valor) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(VOLTAR_PARA_A_CONTA, valor).apply();
    }

    static boolean consumirVoltarParaAConta(Context context) {
        var prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean marcado = prefs.getBoolean(VOLTAR_PARA_A_CONTA, false);
        prefs.edit().remove(VOLTAR_PARA_A_CONTA).apply();
        return marcado;
    }

    /** (21/12, login fácil) "Jogar como convidado" was chosen once: JOGAR stops asking for the login first. "Conta" still offers it. */
    static void preferirConvidado(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(CONVIDADO, true).apply();
    }

    /** (23/12) Pediu para entrar com a conta: o JOGAR volta a perguntar, em vez de entrar como convidado sem avisar. */
    static void esquecerConvidado(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(CONVIDADO).apply();
    }

    static boolean prefereConvidado(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(CONVIDADO, false);
    }

    static void marcarJogarDepoisDoLogin(Context context, boolean valor) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(JOGAR_DEPOIS_DO_LOGIN, valor)
                .putLong("quando", System.currentTimeMillis()).apply();
    }

    // True once, and only within 15 minutes of asking (an abandoned login must not start the game hours later).
    static boolean consumirJogarDepoisDoLogin(Context context) {
        var prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean marcado = prefs.getBoolean(JOGAR_DEPOIS_DO_LOGIN, false)
                && System.currentTimeMillis() - prefs.getLong("quando", 0) < 15 * 60 * 1000L;
        prefs.edit().putBoolean(JOGAR_DEPOIS_DO_LOGIN, false).apply();
        return marcado;
    }
}
