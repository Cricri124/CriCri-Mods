package dev.allofus.fusioncore.tools;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import dev.allofus.fusioncore.R;

/**
 * (06/12/2026) O bloco "Canal de atualização" no fim da aba Mods: diz em qual canal a pessoa está e troca entre Estável e Beta, sempre
 * com uma confirmação que explica o que muda (CanalDoApp). Some quando o build não deixa trocar (o sabor da Play Store pode desligar) ou
 * quando o app não confere o site.
 */
public final class TelaDoCanal {
    private TelaDoCanal() {}

    /** Desenha o bloco; depoisDeTrocar roda na tela (redesenhar a lista de mods) quando o canal muda e quando os mods do canal chegam. */
    public static void desenhar(Activity tela, Runnable depoisDeTrocar) {
        View bloco = tela.findViewById(R.id.mods_canal_bloco);
        TextView texto = tela.findViewById(R.id.mods_canal_texto);
        MaterialButton botao = tela.findViewById(R.id.mods_canal_botao);
        if (bloco == null || texto == null || botao == null) return;
        if (!CanalDoApp.podeTrocar(tela)) {
            bloco.setVisibility(View.GONE);
            return;
        }
        bloco.setVisibility(View.VISIBLE);
        boolean beta = CanalDoApp.beta(tela);
        texto.setText(beta ? R.string.canal_beta_texto : R.string.canal_estavel_texto);
        botao.setText(beta ? R.string.canal_voltar : R.string.canal_ir_beta);
        botao.setOnClickListener(v -> confirmar(tela, beta ? CanalDoApp.ESTAVEL : CanalDoApp.BETA, depoisDeTrocar));
    }

    private static void confirmar(Activity tela, String para, Runnable depoisDeTrocar) {
        boolean indoProBeta = CanalDoApp.BETA.equals(para);
        new MaterialAlertDialogBuilder(tela)
                .setTitle(indoProBeta ? R.string.canal_confirmar_beta_titulo : R.string.canal_confirmar_voltar_titulo)
                .setMessage(indoProBeta ? R.string.canal_confirmar_beta_texto : R.string.canal_confirmar_voltar_texto)
                .setPositiveButton(indoProBeta ? R.string.canal_ir_beta : R.string.canal_voltar, (d, w) -> {
                    if (!CanalDoApp.trocar(tela, para)) return;
                    Toast.makeText(tela, indoProBeta ? R.string.canal_trocado_beta : R.string.canal_trocado_estavel, Toast.LENGTH_LONG).show();
                    desenhar(tela, depoisDeTrocar);
                    if (depoisDeTrocar != null) depoisDeTrocar.run();
                    // os mods do canal novo descem já (o do beta pela 1ª vez; o estável é conferido de novo)
                    ModsRemotos.verificar(tela, true, () -> {
                        if (!tela.isFinishing() && depoisDeTrocar != null) depoisDeTrocar.run();
                    });
                })
                .setNegativeButton(R.string.canal_cancelar, null)
                .show();
    }
}
