package dev.allofus.fusioncore;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;

import dev.allofus.fusioncore.tools.ChaveBr;
import dev.allofus.fusioncore.tools.SuporteBr;

/**
 * (24/12, folha 2, telas 4 e 5) MEU PEDIDO: enviado, a equipe está olhando, resposta. Quando a equipe decide, a mesma tela vira A RESPOSTA:
 * aceita (e o início volta ao normal depois que a pessoa lê) ou não (com quanto falta e as regras).
 */
public class CastigoPedidoActivity extends SuporteTela {
    private String id;
    private SuporteBr.Conversa conversa;
    private boolean buscando;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        id = getIntent().getStringExtra(EXTRA_ID);
        titulo(getString(R.string.revisao_meu_pedido));
    }

    @Override
    protected void onResume() {
        super.onResume();
        SuporteBr.fecharAviso(this);
        if (!ChaveBr.temChave(this)) {
            semConta();
            return;
        }
        if (conversa == null) procurando();
        else desenhar();
        SuporteBr.perguntar(this, () -> { if (!foiEmbora() && conversa != null) desenhar(); });
        buscar();
    }

    private void buscar() {
        if (buscando) return;
        buscando = true;
        SuporteBr.abrir(this, id, v -> {
            buscando = false;
            if (foiEmbora()) return;
            if (v.ok()) {
                conversa = v.valor;
                SuporteBr.lida(this, conversa);
                desenhar();
            } else if (v.semConta()) semConta();
            else if (v.status == 404) estado(R.string.revisao_meu_pedido, R.string.suporte_nao_existe, R.string.castigo_voltar, b -> finish(), 0, null);
            else if (conversa == null) semResposta(v.status, b -> { procurando(); buscar(); });
        });
    }

    /** O que o servidor disse do pedido; de um pedido que não é o do castigo de agora só se sabe o estado da conversa. */
    private String resultado() {
        SuporteBr.Situacao s = SuporteBr.situacao(this);
        if (s != null && s.apelo != null && s.apelo.pedido.equals(id)) return s.apelo.resultado;
        return conversa.fechada() ? SuporteBr.FECHADO : conversa.equipeFalouPorUltimo() ? SuporteBr.RESPONDIDO : SuporteBr.ESPERANDO;
    }

    private void desenhar() {
        String r = resultado();
        if (SuporteBr.ACEITO.equals(r) || SuporteBr.NEGADO.equals(r)) resposta(SuporteBr.ACEITO.equals(r));
        else passos(r);
    }

    // ------------------------------------------------------------------ os três passos

    private void passos(String r) {
        titulo(getString(R.string.revisao_meu_pedido));
        por(R.layout.suporte_meu_pedido);
        boolean terminou = SuporteBr.FECHADO.equals(r), escreveu = !terminou && conversa.equipeFalouPorUltimo();
        List<SuporteBr.Mensagem> m = conversa.mensagens;
        passo(R.id.passo1, R.id.passo1_bola, R.id.passo1_icone, R.id.passo1_nome, R.id.passo1_sub, FEITO,
                getString(R.string.revisao_passo_enviado), m.isEmpty() || m.get(0).equipe ? "" : m.get(0).hora);
        passo(R.id.passo2, R.id.passo2_bola, R.id.passo2_icone, R.id.passo2_nome, R.id.passo2_sub, terminou ? FEITO : AGORA,
                getString(terminou ? R.string.revisao_passo_olhou : R.string.revisao_passo_olhando),
                terminou ? "" : getString(escreveu ? R.string.revisao_passo_escreveu : R.string.revisao_passo_avisa));
        passo(R.id.passo3, R.id.passo3_bola, R.id.passo3_icone, R.id.passo3_nome, R.id.passo3_sub, terminou ? FEITO : DEPOIS,
                getString(R.string.revisao_passo_resposta), terminou ? getString(R.string.revisao_passo_terminou) : "");

        boolean soEla = true;
        for (SuporteBr.Mensagem x : m) if (x.equipe) soEla = false;
        escrever(findViewById(R.id.pedido_escreveu), getString(soEla ? R.string.revisao_voce_escreveu : R.string.revisao_conversa));
        baloes(findViewById(R.id.suporte_baloes), m, !soEla);

        SuporteBr.Castigo c = SuporteBr.castigo(this);
        findViewById(R.id.pedido_tempo).setVisibility(c == null ? View.GONE : View.VISIBLE);
        if (c != null) {
            boolean semData = c.ate < 0;
            escrever(findViewById(R.id.pedido_tempo_rotulo), getString(semData ? R.string.revisao_enquanto_isso_sem_data
                    : CastigoActivity.soOChat(c) ? R.string.revisao_enquanto_isso_chat : R.string.revisao_enquanto_isso));
            escrever(findViewById(R.id.pedido_tempo_falta), semData ? getString(R.string.castigo_sem_data) : SuporteBr.duracao(c.ate - System.currentTimeMillis()));
        }
        View motivo = findViewById(R.id.pedido_motivo);
        motivo.setVisibility(c == null ? View.GONE : View.VISIBLE);
        botao(motivo, v -> startActivity(new Intent(this, CastigoActivity.class)));

        if (terminou) botaoGrande(R.string.suporte_falar, 0, R.drawable.peca_botao_cinza, LETRA_CLARA, v -> startActivity(new Intent(this, SuporteActivity.class)));
        else botaoGrande(R.string.revisao_escrever_mais, 0, R.drawable.peca_botao_cinza, LETRA_CLARA, v -> escreverMais());
    }

    private static final int FEITO = 0, AGORA = 1, DEPOIS = 2;

    private void passo(int linha, int bola, int icone, int nome, int sub, int como, String texto, String embaixo) {
        findViewById(bola).setBackgroundResource(como == FEITO ? R.drawable.suporte_passo_feito : como == AGORA ? R.drawable.suporte_passo_agora : R.drawable.suporte_passo_depois);
        ImageView i = findViewById(icone);
        i.setVisibility(como == DEPOIS ? View.GONE : View.VISIBLE);
        i.setImageResource(como == FEITO ? R.drawable.ic_inicio_certo : R.drawable.ic_suporte_ampulheta);
        escrever(findViewById(nome), texto);
        mostrarTexto(findViewById(sub), embaixo);
        findViewById(linha).setAlpha(como == DEPOIS ? .55f : 1f);
    }

    private void escreverMais() {
        startActivity(new Intent(this, SuporteConversaActivity.class).putExtra(EXTRA_ID, id).putExtra(EXTRA_ASSUNTO, conversa.assunto));
    }

    // ------------------------------------------------------------------ a resposta

    private void resposta(boolean aceita) {
        titulo(getString(R.string.revisao_a_resposta));
        por(R.layout.suporte_resposta);
        semPe();
        SuporteBr.Castigo c = SuporteBr.castigo(this);
        String tipo = SuporteBr.ultimoTipo(this);
        boolean chat = SuporteBr.SILENCIO.equals(tipo);
        findViewById(R.id.resposta_faixa).setBackgroundResource(aceita ? R.drawable.suporte_faixa_verde : R.drawable.suporte_faixa_vermelha);
        ((ImageView) findViewById(R.id.resposta_icone)).setImageResource(aceita ? R.drawable.ic_inicio_certo : R.drawable.ic_suporte_xis);
        escrever(findViewById(R.id.resposta_titulo), getString(!aceita ? R.string.revisao_negada : chat ? R.string.revisao_aceita_chat : R.string.revisao_aceita));
        String sub = aceita ? getString(chat ? R.string.revisao_saiu_silencio : SuporteBr.BANIMENTO.equals(tipo) ? R.string.revisao_saiu_banimento : R.string.revisao_saiu_suspensao)
                : c == null ? getString(R.string.revisao_negada_acabou)
                : c.ate < 0 ? getString(R.string.revisao_negada_sem_data)
                : getString(CastigoActivity.soOChat(c) ? R.string.revisao_negada_chat : R.string.revisao_negada_volta, SuporteBr.duracao(c.ate - System.currentTimeMillis()));
        escrever(findViewById(R.id.resposta_sub), sub);

        String daEquipe = conversa.respostaDaEquipe();
        findViewById(R.id.resposta_equipe).setVisibility(daEquipe.isEmpty() ? View.GONE : View.VISIBLE);
        mostrarTexto(findViewById(R.id.resposta_texto), daEquipe);
        View novo = findViewById(R.id.resposta_algo_novo);
        novo.setVisibility(aceita || conversa.fechada() ? View.GONE : View.VISIBLE);   // terminado, o servidor não aceita mais texto nele
        botao(novo, v -> escreverMais());

        TextView b = findViewById(R.id.resposta_botao);
        b.setText(aceita ? R.string.inicio_jogar : R.string.revisao_regras);
        b.setContentDescription(b.getText());
        b.setTextColor(aceita ? LETRA_AGUA : LETRA_CLARA);
        b.setBackgroundResource(aceita ? R.drawable.peca_botao_agua : R.drawable.peca_botao_cinza);
        botao(b, v -> { if (aceita) jogar(); else navegador(BuildConfig.SITE_URL + "/termos#parte-regras"); });
        if (aceita) SuporteBr.respostaVista(this, id);
    }
}
