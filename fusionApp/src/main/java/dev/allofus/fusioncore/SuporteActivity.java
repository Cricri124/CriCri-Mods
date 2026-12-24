package dev.allofus.fusioncore;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

import dev.allofus.fusioncore.tools.ChaveBr;
import dev.allofus.fusioncore.tools.SuporteBr;

/**
 * (24/12, folha 1, tela 2) SUPORTE: o que a equipe respondeu, "O que aconteceu?" com seis escolhas e os pedidos da pessoa. As escolhas servem
 * mesmo sem internet (o texto fica guardado); só sem a conta do CRICRI BR a tela pede para entrar nela.
 */
public class SuporteActivity extends SuporteTela {
    /** Veio de "A equipe respondeu você": abre a conversa respondida assim que a lista chega. */
    static final String EXTRA_A_RESPOSTA = "a_resposta";
    /** Pedidos terminados que ainda aparecem embaixo, para reler. */
    private static final int TERMINADOS = 3;

    private SuporteBr.Lista lista;
    private boolean aResposta, buscando;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        titulo(getString(R.string.suporte_titulo));
        aResposta = estado == null && getIntent().getBooleanExtra(EXTRA_A_RESPOSTA, false);
    }

    /** Já aberta embaixo de uma conversa, e o sino manda para a resposta: ela vem para a frente e abre a que chegou. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        aResposta = intent.getBooleanExtra(EXTRA_A_RESPOSTA, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        SuporteBr.fecharAviso(this);
        if (!ChaveBr.temChave(this)) {
            semConta();
            return;
        }
        SuporteBr.perguntar(this, () -> { });   // "Fui suspenso ou banido" precisa saber o que vale agora
        if (aResposta) procurando();
        else desenhar();
        buscar();
    }

    private void buscar() {
        if (buscando) return;
        buscando = true;
        SuporteBr.listar(this, v -> {
            buscando = false;
            if (foiEmbora()) return;
            if (v.semConta()) {
                aResposta = false;
                semConta();
                return;
            }
            if (v.ok()) lista = v.valor;
            SuporteBr.Pedido p = aResposta && v.ok() ? aRespondida(v.valor.pedidos) : null;
            aResposta = false;
            desenhar();
            avisar(v.ok() ? "" : getString(fraseDeFalha(v.status)));
            if (p != null) abrir(p);
        });
    }

    /** A resposta que ainda não foi lida; senão a última conversa em que a equipe mexeu (ela pode ter respondido e terminado o pedido). */
    private SuporteBr.Pedido aRespondida(List<SuporteBr.Pedido> pedidos) {
        for (SuporteBr.Pedido p : pedidos) if (SuporteBr.naoLida(this, p)) return p;
        for (SuporteBr.Pedido p : pedidos) if (!SuporteBr.ABERTO.equals(p.estado)) return p;
        return null;
    }

    private void avisar(String frase) {
        View aviso = findViewById(R.id.suporte_aviso);
        if (aviso == null) return;
        aviso.setVisibility(frase.isEmpty() ? View.GONE : View.VISIBLE);
        escrever(findViewById(R.id.suporte_aviso_texto), frase);
        botao(findViewById(R.id.suporte_aviso_botao), v -> { avisar(""); buscar(); });
    }

    private void desenhar() {
        por(R.layout.suporte_lista);
        LinearLayout respondidos = findViewById(R.id.suporte_respondidos), opcoes = findViewById(R.id.suporte_opcoes), meus = findViewById(R.id.suporte_pedidos);
        respondidos.removeAllViews();
        meus.removeAllViews();
        List<SuporteBr.Pedido> outros = new ArrayList<>();
        int terminados = 0;
        for (SuporteBr.Pedido p : lista == null ? new ArrayList<SuporteBr.Pedido>() : lista.pedidos) {
            if (SuporteBr.naoLida(this, p)) {
                linha(respondidos, R.drawable.ic_suporte_balao, getString(R.string.suporte_respondeu), nome(p), "1", v -> abrir(p)).setMinimumHeight(dp(64));
            } else if (!SuporteBr.FECHADO.equals(p.estado) || terminados++ < TERMINADOS) outros.add(p);
        }
        for (SuporteBr.Pedido p : outros) {
            String como = getString(SuporteBr.FECHADO.equals(p.estado) ? R.string.suporte_fechado
                    : SuporteBr.RESPONDIDO.equals(p.estado) ? R.string.suporte_ja_lida : R.string.suporte_esperando);
            linha(meus, R.drawable.ic_suporte_balao, nome(p), p.hora.isEmpty() ? como : como + " · " + p.hora, "", v -> abrir(p));
        }
        for (ViewGroup g : new ViewGroup[] { respondidos, meus }) semRiscoNaUltima(g);
        respondidos.setVisibility(respondidos.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        findViewById(R.id.suporte_meus).setVisibility(meus.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        if (opcoes.getChildCount() > 0) return;
        linha(opcoes, R.drawable.ic_suporte_porta, getString(R.string.suporte_op_entrar), "", "", v -> contar(SuporteContarActivity.ENTRAR));
        linha(opcoes, R.drawable.ic_suporte_erro, getString(R.string.suporte_op_erro), "", "", v -> contar(SuporteContarActivity.ERRO));
        linha(opcoes, R.drawable.ic_suporte_megafone, getString(R.string.suporte_op_denuncia), "", "", v -> contar(SuporteContarActivity.DENUNCIA));
        linha(opcoes, R.drawable.ic_suporte_martelo, getString(R.string.suporte_op_castigo), "", "", v -> fuiSuspenso());
        linha(opcoes, R.drawable.ic_suporte_lampada, getString(R.string.suporte_op_ideia), "", "", v -> contar(SuporteContarActivity.IDEIA));
        linha(opcoes, R.drawable.ic_suporte_balao, getString(R.string.suporte_op_outra), "", "", v -> contar(SuporteContarActivity.OUTRA));
        semRiscoNaUltima(opcoes);
    }

    /** Com a gravação ligada no site, o assunto não aparece em quem está mostrando a tela. */
    private String nome(SuporteBr.Pedido p) { return lista != null && lista.gravando ? getString(R.string.suporte_escondido) : p.assunto; }

    private void abrir(SuporteBr.Pedido p) {
        SuporteBr.Situacao s = SuporteBr.situacao(this);
        boolean revisao = s != null && s.apelo != null && s.apelo.pedido.equals(p.id);
        startActivity(new Intent(this, revisao ? CastigoPedidoActivity.class : SuporteConversaActivity.class)
                .putExtra(EXTRA_ID, p.id).putExtra(EXTRA_ASSUNTO, p.assunto));
    }

    private void contar(String opcao) { startActivity(paraContar(opcao)); }

    private Intent paraContar(String opcao) {
        Intent i = new Intent(this, SuporteContarActivity.class).putExtra(SuporteContarActivity.EXTRA_OPCAO, opcao)
                .putExtra(SuporteContarActivity.EXTRA_PODE_ABRIR, lista == null || lista.podeAbrir);
        return lista == null ? i : opcoes(i, lista.sugestoes);
    }

    static Intent opcoes(Intent i, List<SuporteBr.Opcao> opcoes) {
        String[] ids = new String[opcoes.size()], nomes = new String[opcoes.size()];
        for (int k = 0; k < ids.length; k++) {
            ids[k] = opcoes.get(k).id;
            nomes[k] = opcoes.get(k).rotulo;
        }
        return i.putExtra(EXTRA_OPCOES, ids).putExtra(EXTRA_NOMES, nomes);
    }

    static final String EXTRA_OPCOES = "opcoes", EXTRA_NOMES = "nomes";

    /** O motivo, se há um castigo valendo; senão o que o servidor deixa contestar; senão a conta está livre e a pessoa pode contar. */
    private void fuiSuspenso() {
        if (SuporteBr.castigo(this) != null || SuporteBr.aceitoSemVer(this) != null) CastigoActivity.abrir(this);
        else if (lista != null && !lista.contestaveis.isEmpty()) startActivity(opcoes(new Intent(this, CastigoPedirActivity.class), lista.contestaveis));
        else startActivity(paraContar(SuporteContarActivity.CASTIGO).putExtra(SuporteContarActivity.EXTRA_LIVRE, lista != null));
    }
}
