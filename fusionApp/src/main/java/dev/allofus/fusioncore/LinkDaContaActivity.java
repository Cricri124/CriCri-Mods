package dev.allofus.fusioncore;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import dev.allofus.fusioncore.hooks.GameRuntime;

/**
 * (21/12, login fácil) cricrimods://conta: o "ABRIR NO APP" da página de entrar do site do CRICRI BR. Só abre a aba Conta; nada é lido
 * do link (qualquer página ou app pode chamar esta tela). Com o jogo aberto, traz o jogo de volta: a tela inicial nunca abre por cima.
 */
public class LinkDaContaActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (GameRuntime.jogoAberto()) {
            Intent abrir = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (abrir != null) startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            startActivity(new Intent(this, SelectorActivity.class)
                    .putExtra(SelectorActivity.EXTRA_ABA_CONTA, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        }
        finish();
    }
}
