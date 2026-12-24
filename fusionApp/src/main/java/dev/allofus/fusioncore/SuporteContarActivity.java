package dev.allofus.fusioncore;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import dev.allofus.fusioncore.tools.SuporteBr;

/**
 * (24/12, folha 1, tela 3) Contar o problema: a dica primeiro (com o vídeo, quando há um), o texto e a chave "Mandar junto o erro do app". A
 * chave mostra a frase exata que vai; desligada, nada do aparelho vai. Na denúncia, na ideia e no castigo ela nem aparece: não serve para nada.
 */
public class SuporteContarActivity extends SuporteTela {
    static final String EXTRA_OPCAO = "opcao", EXTRA_PODE_ABRIR = "pode_abrir", EXTRA_LIVRE = "livre";
    static final String ENTRAR = "entrar", ERRO = "erro", DENUNCIA = "denuncia", IDEIA = "ideia", OUTRA = "outra", CASTIGO = "castigo";
    private static final String ESTADO_JUNTO = "junto", ESTADO_ASSUNTO = "assunto_escolhido";

    private String opcao, doApp;
    private boolean junto = true;
    private int assunto = -1;
    private String[] assuntos = {}, nomesDosAssuntos = {};

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        String pedida = getIntent().getStringExtra(EXTRA_OPCAO);
        opcao = pedida == null ? OUTRA : pedida;
        if (estado != null) {
            junto = estado.getBoolean(ESTADO_JUNTO, true);
            assunto = estado.getInt(ESTADO_ASSUNTO, -1);
        }
        titulo(getString(nome(opcao)));
        por(R.layout.suporte_contar);
        dica();
        if (!getIntent().getBooleanExtra(EXTRA_PODE_ABRIR, true)) {
            // o servidor já disse que não aceita outro: a dica ainda serve, e ninguém escreve à toa
            for (int id : new int[] { R.id.suporte_conte, R.id.suporte_texto, R.id.suporte_junto }) findViewById(id).setVisibility(View.GONE);
            problema(getString(R.string.suporte_muitos_abertos));
            return;
        }
        sobreOQue();
        TextView conte = findViewById(R.id.suporte_conte);
        conte.setText(DENUNCIA.equals(opcao) ? R.string.suporte_conte_denuncia : IDEIA.equals(opcao) ? R.string.suporte_conte_ideia
                : findViewById(R.id.suporte_dica).getVisibility() == View.VISIBLE ? R.string.suporte_nao_resolveu : R.string.suporte_conte);
        EditText campo = findViewById(R.id.suporte_texto);
        if (DENUNCIA.equals(opcao)) campo.setHint(R.string.suporte_hint_denuncia);
        guardarSempre(campo, "contar:" + opcao);
        chaveDoErro();
        botaoGrande(R.string.suporte_enviar, 0, R.drawable.peca_botao_agua, LETRA_AGUA, v -> enviar());
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putBoolean(ESTADO_JUNTO, junto);
        estado.putInt(ESTADO_ASSUNTO, assunto);
    }

    static int nome(String opcao) {
        switch (opcao) {
            case ENTRAR: return R.string.suporte_op_entrar;
            case ERRO: return R.string.suporte_op_erro;
            case DENUNCIA: return R.string.suporte_op_denuncia;
            case IDEIA: return R.string.suporte_op_ideia;
            case CASTIGO: return R.string.suporte_op_castigo;
            default: return R.string.suporte_op_outra;
        }
    }

    /** A categoria do servidor. A do castigo é "conta": sem nada valendo não há o que contestar, e "punicao" pede o quê. */
    private String categoria() {
        switch (opcao) {
            case ENTRAR: case ERRO: return "problema";
            case DENUNCIA: return "denuncia";
            case CASTIGO: return "conta";
            case IDEIA: return assuntos.length == 0 ? "sugestao-funcoes" : assuntos[assunto];
            default: return "outro";
        }
    }

    // ------------------------------------------------------------------ tente isto primeiro

    private void dica() {
        boolean livre = CASTIGO.equals(opcao) && getIntent().getBooleanExtra(EXTRA_LIVRE, false);
        int texto = ENTRAR.equals(opcao) ? R.string.suporte_dica_entrar : ERRO.equals(opcao) ? R.string.suporte_dica_erro
                : livre ? R.string.suporte_dica_livre : 0;
        findViewById(R.id.suporte_dica).setVisibility(texto == 0 ? View.GONE : View.VISIBLE);
        if (texto == 0) return;
        ((TextView) findViewById(R.id.suporte_dica_texto)).setText(texto);
        botao(findViewById(R.id.suporte_dica_resolveu), v -> {
            SuporteBr.guardarRascunho(this, "contar:" + opcao, "");
            Toast.makeText(this, R.string.suporte_que_bom, Toast.LENGTH_SHORT).show();
            inicio(new Intent());
        });
        if (livre) {
            video(false);
            return;
        }
        botao(findViewById(R.id.suporte_dica_video), v -> Tutorial.abrir(this, Tutorial.JOGAR));
        video(SuporteBr.temVideo(this));
        SuporteBr.verSeTemVideo(this, () -> { if (!foiEmbora()) video(SuporteBr.temVideo(this)); });
    }

    /** Sem vídeo ligado no site, o cartão mostra só a dica. */
    private void video(boolean tem) {
        findViewById(R.id.suporte_dica_video).setVisibility(tem ? View.VISIBLE : View.GONE);
        ((android.widget.ImageView) findViewById(R.id.suporte_dica_icone)).setImageResource(tem ? R.drawable.ic_inicio_tocar : R.drawable.ic_inicio_sobre);
    }

    // ------------------------------------------------------------------ o que vai

    private void sobreOQue() {
        String[] ids = getIntent().getStringArrayExtra(SuporteActivity.EXTRA_OPCOES), nomes = getIntent().getStringArrayExtra(SuporteActivity.EXTRA_NOMES);
        if (!IDEIA.equals(opcao) || ids == null || nomes == null || ids.length == 0 || ids.length != nomes.length) return;
        assuntos = ids;
        nomesDosAssuntos = new String[nomes.length];
        for (int i = 0; i < nomes.length; i++) {
            // "Sugestão: site" vira "Site": o título da tela já diz que é uma ideia
            String n = nomes[i].replaceFirst("(?i)^sugest[aã]o:\\s*", "");
            nomesDosAssuntos[i] = n.isEmpty() ? nomes[i] : Character.toUpperCase(n.charAt(0)) + n.substring(1);
        }
        if (assunto >= assuntos.length) assunto = -1;
        findViewById(R.id.suporte_assuntos).setVisibility(View.VISIBLE);
        escolhas(findViewById(R.id.suporte_assuntos_lista), nomesDosAssuntos, assunto, i -> { assunto = i; problema(""); });
    }

    private void chaveDoErro() {
        View cartao = findViewById(R.id.suporte_junto);
        boolean serve = ENTRAR.equals(opcao) || ERRO.equals(opcao) || OUTRA.equals(opcao);
        cartao.setVisibility(serve ? View.VISIBLE : View.GONE);
        if (!serve) {
            junto = false;
            return;
        }
        doApp = SuporteBr.doApp(this);
        cartao.setFocusable(true);
        cartao.setOnClickListener(v -> { junto = !junto; pintarChave(); });
        cartao.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(junto);
            }
        });
        pintarChave();
    }

    private void pintarChave() {
        ((CheckBox) findViewById(R.id.suporte_junto_chave)).setChecked(junto);
        String oQue = junto ? getString(R.string.suporte_junto_vai, doApp) : getString(R.string.suporte_junto_nao_vai);
        escrever(findViewById(R.id.suporte_junto_oque), oQue);
        findViewById(R.id.suporte_junto).setContentDescription(getString(R.string.suporte_junto) + ". " + oQue);
    }

    private void enviar() {
        if (enviando) return;
        String texto = ((EditText) findViewById(R.id.suporte_texto)).getText().toString().trim();
        if (IDEIA.equals(opcao) && assuntos.length > 0 && assunto < 0) {
            problema(getString(R.string.suporte_falta_assunto));
            return;
        }
        if (texto.length() < SuporteBr.MENOR_TEXTO) {
            problema(getString(R.string.suporte_pouco_texto));
            return;
        }
        mandando(true, R.string.suporte_enviar);
        SuporteBr.criar(this, categoria(), getString(nome(opcao)), SuporteBr.comDoApp(texto, junto ? doApp : null), null, v -> {
            if (v.ok()) SuporteBr.guardarRascunho(this, "contar:" + opcao, "");
            if (foiEmbora()) return;
            if (!v.ok()) {
                naoFoi(v, R.string.suporte_enviar);
                return;
            }
            startActivity(new Intent(this, SuporteConversaActivity.class).putExtra(EXTRA_ID, v.valor.id).putExtra(EXTRA_ASSUNTO, v.valor.assunto));
            finish();
        });
    }
}
