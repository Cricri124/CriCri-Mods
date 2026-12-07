package dev.allofus.fusioncore;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import dev.allofus.fusioncore.tools.ChaveBr;
import dev.allofus.fusioncore.tools.LinkDoReplay;

/**
 * (07/12, pedido do CriCri) {@code cricrimods://replay?t=TOKEN&s=SEGUNDO}: o "Ver replay" da denúncia, aberto pelo app da equipe.
 * Esta tela é exported e o esquema não é verificado: qualquer app ou página pode abri-la. Por isso ela não decide nada: confere o
 * formato, exige a conta do CRICRI BR e entrega o pedido ao mod Replay (LinkDoReplay), que pergunta ao servidor. Sem conta da equipe,
 * o servidor recusa e nada abre.
 */
public class LinkDoReplayActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinkDoReplay.Pedido pedido = LinkDoReplay.doLink(getIntent() == null ? null : getIntent().getData());
        if (pedido == null) {
            Toast.makeText(this, R.string.link_replay_invalido, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (ChaveBr.ler(this) == null) {
            // sem a conta do CRICRI BR não há como o servidor saber quem é: leva para a aba Conta
            Toast.makeText(this, R.string.link_replay_sem_conta, Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SelectorActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
            return;
        }
        if (!LinkDoReplay.guardar(this, pedido, System.currentTimeMillis())) {
            Toast.makeText(this, R.string.link_replay_invalido, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        Toast.makeText(this, R.string.link_replay_abrindo, Toast.LENGTH_LONG).show();
        if (dev.allofus.fusioncore.hooks.GameRuntime.jogoAberto()) {
            // o jogo roda dentro deste app: nada de abrir outro. O mod pega o pedido no menu ou no lobby.
            Intent abrir = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (abrir != null) startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        } else {
            // o mesmo caminho do cricrimods://jogar e do ícone rápido (pede o login do jogo só se ele venceu)
            startActivity(new Intent(this, EntradaRapidaActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        finish();
    }
}
