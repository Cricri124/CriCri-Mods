package dev.allofus.fusioncore;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import dev.allofus.fusioncore.hooks.GameRuntime;
import dev.allofus.fusioncore.tools.AbaDoLogin;
import dev.allofus.fusioncore.tools.Conta;

/**
 * CriCri Mods: receives the login page after the player signs in on Innersloth's account site: from the ✓ "Usar este
 * login" button of the login tab (Conta.abrirLogin), or from "Compartilhar" in a browser without that button.
 * Runs in its own task (see the manifest) so it never sits on top of a running game; "Voltar" brings the app's task
 * back as it was (home screen or the game).
 */
public class ContaActivity extends AppCompatActivity {
    private static final String TAG = "CriCriConta";
    /** "Entrou como X" on screen: just enough to read it, because the person is waiting for the game. */
    static final long LER_MS = 900;

    private Runnable seguir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = getIntent();
        String texto = null;
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            texto = intent.getStringExtra(Intent.EXTRA_TEXT);
        } else if (intent != null && Conta.ACAO_USAR.equals(intent.getAction())) {
            // the ✓ "Usar este login" button of the login tab: the browser sends the page's address as the data
            texto = intent.getDataString();
        } else if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction())) {
            // (23/12, login automático) the page came back by itself (tools/VoltaSozinha). Without a login in it, or one nobody asked
            // here, it is just the person visiting Innersloth's page: it goes on in the browser.
            texto = intent.getDataString();
            android.net.Uri pagina = intent.getData();
            boolean pedido = Conta.loginFoiPedido(this), comLogin = pagina != null && pagina.getQueryParameter("token") != null;
            if (pedido && !comLogin && Conta.abrirLogin(this, true)) {   // no meio de um login: a aba de novo, com o ✓
                finish();
                return;
            }
            if (!pedido || !comLogin) {
                seguirNoNavegador(pagina);
                return;
            }
        }
        if (!Conta.loginFoiPedido(this)) {
            Log.w(TAG, "login recebido sem o jogador ter pedido: ignorado");
            mostrarErro(R.string.conta_erro_nao_pedido);
            return;
        }
        try {
            Conta.Login login = Conta.extrair(texto);
            Conta.salvar(this, login);
            Conta.esquecerPedidoDeLogin(this);
            AbaDoLogin.soltar();
            // No dialog to tap through: the "Entrou" screen says it and goes on by itself, to the app's home screen or, when the
            // login was asked by JOGAR or the "Jogar com mods" icon, straight into the game.
            mostrarEntrou(login, EntradaRapidaActivity.consumirJogarDepoisDoLogin(this));
        } catch (Conta.Problema p) {
            mostrarErro(p.mensagem);
        } catch (Exception e) {
            Log.w(TAG, "nao salvei o login: " + e.getClass().getSimpleName());
            mostrarErro(R.string.conta_erro_salvar);
        }
    }

    private void seguirNoNavegador(android.net.Uri pagina) {
        String navegador = Conta.navegador(this);
        if (pagina != null && navegador != null) {
            Intent abrir = new androidx.browser.customtabs.CustomTabsIntent.Builder().build().intent.setData(pagina).setPackage(navegador)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(abrir);
            } catch (android.content.ActivityNotFoundException e) {
                Log.w(TAG, "sem navegador para a pagina da conta");
            }
        }
        finish();
    }

    // (21/12, login fácil; protótipo aprovado 14/12, folha 02 "Na volta") It was a toast that nobody read.
    private void mostrarEntrou(Conta.Login login, boolean jogar) {
        boolean jogoAberto = GameRuntime.jogoAberto();
        boolean naConta = EntradaRapidaActivity.consumirVoltarParaAConta(this);
        setContentView(R.layout.activity_entrou);
        String nome = login.nome.isEmpty() ? getString(R.string.conta_sem_nome) : login.nome;
        ((TextView) findViewById(R.id.entrou_titulo)).setText(getString(R.string.entrou_titulo_format, nome));
        ((TextView) findViewById(R.id.entrou_texto)).setText(jogoAberto ? R.string.entrou_voltando_jogo
                : jogar ? (dev.allofus.fusioncore.tools.TermosBr.precisa(this) ? R.string.entrou_falta_termos : R.string.entrou_abrindo_jogo) : R.string.entrou_voltando_app);
        ProgressBar barra = findViewById(R.id.entrou_barra);
        android.animation.ObjectAnimator.ofInt(barra, "progress", 0, barra.getMax()).setDuration(LER_MS).start();
        seguir = () -> {
            seguir = null;
            if (jogoAberto) {
                GameRuntime.voltarAoJogo(this);   // never restart the task under a running game
                return;
            }
            // a fresh home screen: clearing the app's task also closes the login tab that was opened in it
            Intent inicio = new Intent(this, SelectorActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            if (jogar) inicio.putExtra(SelectorActivity.EXTRA_JOGAR_AGORA, true);
            else if (naConta) inicio.putExtra(SelectorActivity.EXTRA_ABA_CONTA, true);
            startActivity(inicio);
            finish();
        };
        // on the main looper, not on the view: the game must open even if the screen was never drawn
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { if (seguir != null) seguir.run(); }, LER_MS);
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { if (seguir != null) seguir.run(); }
        });
    }

    // Left for the phone's home during "Entrou": the login is saved, and Android would not let the app come back by itself anyway.
    @Override
    protected void onStop() {
        super.onStop();
        if (seguir != null) {
            seguir = null;
            finish();
        }
    }

    private void mostrarErro(int mensagem) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.conta_erro_title)
                .setMessage(mensagem)
                .setPositiveButton(R.string.conta_fechar, null)
                .setOnDismissListener(d -> finish())
                .show();
    }
}
