package dev.allofus.fusioncore;

import android.app.Activity;
import android.content.Intent;

import dev.allofus.fusioncore.tools.TesterFundador;

/** (07/12, pedido do CriCri) A tela "você ganhou" do conjunto Tester Fundador: aparece UMA vez, quando a marca chega na conta. */
public final class TelaTesterFundador {
    private TelaTesterFundador() {}

    public static void mostrarSeGanhou(Activity tela) {
        if (tela == null || tela.isFinishing() || tela.isDestroyed() || !TesterFundador.ganhouSemVer(tela)) return;
        TesterFundador.marcarTelaVista(tela);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(tela)
                .setTitle(R.string.tester_ganhou_titulo)
                .setMessage(R.string.tester_ganhou_texto)
                .setPositiveButton(R.string.tester_ver_ficha, (d, w) -> tela.startActivity(new Intent(tela, NivelContaActivity.class)))
                .setNegativeButton(R.string.tester_fechar, null)
                .show();
    }
}
