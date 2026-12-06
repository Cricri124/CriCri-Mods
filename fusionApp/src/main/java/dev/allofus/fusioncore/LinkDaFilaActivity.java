package dev.allofus.fusioncore;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import dev.allofus.fusioncore.tools.LinkDaFila;

/**
 * O link da fila da live (06/12/2026): {@code cricrimods://fila/<codigo>} (a página /f/<codigo> do site) e
 * {@code https://cricribr.com.br/f/<codigo>} (App Link). Só confere o código e leva para a tela inicial, que mostra o passo a passo
 * (do mesmo jeito que o ENTRAR NA FILA do aviso de live). Nada além do código é lido do link.
 * (06/12, achado da segurança) Esta tela é exported e o esquema cricrimods:// não é verificado: qualquer app ou página pode
 * abri-la. Por isso só o App Link https verificado ({@link LinkDaFila#linkVerificado}) pode entrar na fila sem um toque; o resto
 * mostra a folha (jogo fechado) ou pergunta antes (jogo aberto).
 */
public class LinkDaFilaActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String codigo = LinkDaFila.codigoDoLink(getIntent() == null ? null : getIntent().getData());
        if (codigo == null) {
            Toast.makeText(this, R.string.link_fila_invalido, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        boolean verificado = LinkDaFila.linkVerificado(this, getIntent().getData());
        if (dev.allofus.fusioncore.hooks.GameRuntime.jogoAberto()) {
            if (verificado) entrarComOJogoAberto(codigo);
            else confirmarComOJogoAberto(codigo);
            return;
        }
        LinkDaFila.guardar(this, codigo);
        if (verificado) LinkDaFila.permitirAutomatico(this, codigo);
        startActivity(new Intent(this, SelectorActivity.class)
                .putExtra(SelectorActivity.EXTRA_LINK_DA_FILA, codigo)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    // Not a verified App Link while the game is open: ask first, with the owner's nick from the server (the link itself says nothing).
    private void confirmarComOJogoAberto(String codigo) {
        LinkDaFila.consultar(this, codigo, info -> {
            if (isFinishing() || isDestroyed()) return;
            if (!info.existe || info.nick.isEmpty()) {
                Toast.makeText(getApplicationContext(), info.naoVale() ? R.string.link_fila_invalido : R.string.link_fila_feche_o_jogo,
                        Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.link_fila_confirmar_titulo, info.nick))
                    .setMessage(R.string.link_fila_confirmar_texto)
                    .setPositiveButton(R.string.link_fila_confirmar_entrar, (d, w) -> entrarComOJogoAberto(codigo))
                    .setNegativeButton(R.string.link_fila_confirmar_nao, (d, w) -> finish())
                    .setOnCancelListener(d -> finish())
                    .show();
        });
    }

    // The game is already open (it runs inside this app): never start a second one. With everything in place the entry goes through the
    // server and the game comes back to the front; the mod shows the queue by itself. Otherwise, a toast says what to do.
    private void entrarComOJogoAberto(String codigo) {
        android.content.Context app = getApplicationContext();
        LinkDaFila.consultar(this, codigo, info -> {
            if (info.existe && info.comChave && !info.euDono && info.aberta && Boolean.TRUE.equals(info.twitchLigada) && !info.id.isEmpty()) {
                if (info.euNaFila) {
                    Toast.makeText(app, R.string.link_fila_ja_esta, Toast.LENGTH_LONG).show();
                } else {
                    dev.allofus.fusioncore.tools.FilaBr.entrar(app, info.id, r -> Toast.makeText(app,
                            r.ok ? app.getString(R.string.link_fila_entrou_jogo_aberto)
                                    : !r.problema.isEmpty() ? r.problema : app.getString(R.string.live_erro), Toast.LENGTH_LONG).show());
                }
            } else {
                Toast.makeText(app, R.string.link_fila_feche_o_jogo, Toast.LENGTH_LONG).show();
            }
        });
        Intent abrir = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (abrir != null) startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}
