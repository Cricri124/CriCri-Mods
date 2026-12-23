package dev.allofus.fusioncore;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import dev.allofus.fusioncore.hooks.GameRuntime;

/**
 * (21/12, login fácil) cricrimods://conta: o "ENTRAR PELO APP" da página de entrar do site do CRICRI BR. Abre a aba Conta e, com
 * {@code ?site=1} (23/12), pede ao servidor o link e volta ao navegador já logado: o site é sempre o do CRICRI BR e a página ainda pede a
 * confirmação. Mais nada é lido do link (qualquer página ou app pode chamar esta tela). Com o jogo aberto, traz o jogo de volta: a tela inicial nunca abre por cima.
 */
public class LinkDaContaActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (GameRuntime.voltouDosRecentes(this)) return;
        if (GameRuntime.jogoAberto()) {
            GameRuntime.voltarAoJogo(this);
            return;
        } else {
            startActivity(new Intent(this, SelectorActivity.class)
                    .putExtra(SelectorActivity.EXTRA_ABA_CONTA, true)
                    .putExtra(SelectorActivity.EXTRA_SITE_LOGADO, getIntent().getData() != null && "site=1".equals(getIntent().getData().getEncodedQuery()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        }
        finish();
    }
}
