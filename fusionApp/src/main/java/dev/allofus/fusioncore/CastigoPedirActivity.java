package dev.allofus.fusioncore;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import dev.allofus.fusioncore.tools.SuporteBr;

/**
 * (24/12, folha 2, tela 3) PEDIR REVISÃO: uma escolha de quatro e o texto do jeito da pessoa. Vai como um pedido de suporte do assunto
 * "punicao", apontando para o castigo. Nada do aparelho vai junto.
 */
public class CastigoPedirActivity extends SuporteTela {
    /** O castigo de agora. Sem ele, a pessoa escolhe entre o que o servidor deixa contestar (SuporteActivity.opcoes). */
    static final String EXTRA_CONTESTA = "contesta";
    private static final int[] ESCOLHAS = { R.string.revisao_nao_fui_eu, R.string.revisao_entenderam_errado, R.string.revisao_desculpa, R.string.revisao_outra };

    private String contesta;
    private int escolha = -1, qual = -1;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        if (estado != null) {
            escolha = estado.getInt("escolha", -1);
            qual = estado.getInt("qual", -1);
        }
        titulo(getString(R.string.revisao_titulo));
        por(R.layout.suporte_pedir);
        contesta = getIntent().getStringExtra(EXTRA_CONTESTA);
        if (contesta == null) oQueRever();

        String[] nomes = new String[ESCOLHAS.length];
        for (int i = 0; i < nomes.length; i++) nomes[i] = getString(ESCOLHAS[i]);
        escolhas(findViewById(R.id.pedir_escolhas), nomes, escolha, i -> { escolha = i; problema(""); });
        guardarSempre(findViewById(R.id.suporte_texto), "revisao");
        botaoGrande(R.string.revisao_enviar, 0, R.drawable.peca_botao_agua, LETRA_AGUA, v -> enviar());
    }

    private void oQueRever() {
        String[] ids = getIntent().getStringArrayExtra(SuporteActivity.EXTRA_OPCOES), nomes = getIntent().getStringArrayExtra(SuporteActivity.EXTRA_NOMES);
        if (ids == null || nomes == null || ids.length == 0 || ids.length != nomes.length) {
            finish();
            return;
        }
        if (ids.length == 1) qual = 0;   // uma só: nada a escolher, mas a pessoa vê o que é
        if (qual >= ids.length) qual = -1;
        contesta = qual < 0 ? null : ids[qual];
        findViewById(R.id.pedir_qual).setVisibility(View.VISIBLE);
        escolhas(findViewById(R.id.pedir_qual_lista), nomes, qual, i -> { qual = i; contesta = ids[i]; problema(""); });
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putInt("escolha", escolha);
        estado.putInt("qual", qual);
    }

    private void enviar() {
        if (enviando) return;
        String texto = ((EditText) findViewById(R.id.suporte_texto)).getText().toString().trim();
        int falta = contesta == null ? R.string.revisao_falta_qual : escolha < 0 ? R.string.revisao_falta_escolha
                : texto.length() < SuporteBr.MENOR_TEXTO ? R.string.suporte_pouco_texto : 0;
        if (falta != 0) {
            problema(getString(falta));
            return;
        }
        mandando(true, R.string.revisao_enviar);
        String este = contesta;
        SuporteBr.criar(this, "punicao", getString(R.string.revisao_assunto), getString(ESCOLHAS[escolha]) + ". " + texto, este, v -> {
            if (v.ok()) {
                SuporteBr.guardarRascunho(this, "revisao", "");
                SuporteBr.pediuRevisao(this, este, v.valor.id);
            }
            if (foiEmbora()) return;
            if (!v.ok()) {
                naoFoi(v, R.string.revisao_enviar);
                return;
            }
            startActivity(CastigoActivity.pedido(this, v.valor.id));
            finish();
        });
    }
}
