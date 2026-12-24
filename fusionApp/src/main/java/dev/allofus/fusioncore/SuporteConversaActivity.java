package dev.allofus.fusioncore;

import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import dev.allofus.fusioncore.tools.ChaveBr;
import dev.allofus.fusioncore.tools.SuporteBr;

/**
 * (24/12, folha 1, tela 4) A conversa com a equipe: os balões, FUNCIONOU / AINDA NÃO e a caixa de escrever. A equipe aparece só como
 * "Equipe CRICRI BR": o servidor nem manda quem foi.
 */
public class SuporteConversaActivity extends SuporteTela {
    private String id;
    private SuporteBr.Conversa conversa;
    private boolean buscando;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        id = getIntent().getStringExtra(EXTRA_ID);
        String assunto = getIntent().getStringExtra(EXTRA_ASSUNTO);
        titulo(assunto == null || assunto.isEmpty() ? getString(R.string.suporte_titulo) : assunto);
    }

    @Override
    protected void onResume() {
        super.onResume();
        SuporteBr.fecharAviso(this);
        if (!ChaveBr.temChave(this)) semConta();
        else {
            if (conversa == null) procurando();
            buscar();
        }
    }

    private void buscar() {
        if (buscando || enviando) return;
        buscando = true;
        SuporteBr.abrir(this, id, v -> {
            buscando = false;
            if (foiEmbora() || enviando) return;
            if (v.ok()) mostrar(v.valor);
            else if (v.semConta()) semConta();
            else if (v.status == 404) estado(R.string.suporte_titulo, R.string.suporte_nao_existe, R.string.castigo_voltar, b -> finish(), 0, null);
            else if (conversa == null) semResposta(v.status, b -> { procurando(); buscar(); });
            else problema(getString(fraseDeFalha(v.status)));   // a conversa de antes continua na tela
        });
    }

    private void mostrar(SuporteBr.Conversa c) {
        boolean mudou = conversa == null || conversa.total != c.total || !conversa.estado.equals(c.estado);
        conversa = c;
        SuporteBr.lida(this, c);
        titulo(c.assunto.isEmpty() ? getString(R.string.suporte_titulo) : c.assunto);
        por(R.layout.suporte_conversa);
        problema("");
        boolean respondeu = !c.fechada() && c.equipeFalouPorUltimo();
        findViewById(R.id.suporte_selo).setBackgroundResource(respondeu ? R.drawable.suporte_selo_verde : R.drawable.suporte_selo_neutro);
        findViewById(R.id.suporte_selo_icone).setVisibility(respondeu || c.fechada() ? View.VISIBLE : View.GONE);
        TextView selo = findViewById(R.id.suporte_selo_letra);
        escrever(selo, getString(c.fechada() ? R.string.suporte_selo_fechado : respondeu ? R.string.suporte_selo_respondeu : R.string.suporte_selo_esperando));
        selo.setTextColor(respondeu ? 0xFFD9FFE4 : LETRA_CLARA);
        if (mudou) baloes(findViewById(R.id.suporte_baloes), c.mensagens, true);
        mostrarTexto(findViewById(R.id.suporte_conversa_fim), c.fechada() ? getString(R.string.suporte_terminou)
                : respondeu ? "" : getString(R.string.suporte_o_app_avisa));
        funcionou(respondeu && perguntaSeFuncionou(c.categoria));
        if (c.fechada()) semPe();
        else caixaDeEscrever();
        // em pé ou deitada, a última mensagem é a que importa
        if (mudou) {
            ScrollView rolagem = findViewById(R.id.suporte_rolagem);
            rolagem.post(() -> rolagem.fullScroll(View.FOCUS_DOWN));
        }
    }

    /** Só onde a pergunta faz sentido: um problema funciona ou não. Uma denúncia, uma ideia ou uma revisão, não. */
    private static boolean perguntaSeFuncionou(String categoria) {
        return "problema".equals(categoria) || "conta".equals(categoria) || "outro".equals(categoria);
    }

    private void funcionou(boolean sim) {
        findViewById(R.id.suporte_funcionou_linha).setVisibility(sim ? View.VISIBLE : View.GONE);
        if (!sim) return;
        botao(findViewById(R.id.suporte_funcionou), v -> mandar(fim -> SuporteBr.fechar(this, id, fim), false));
        botao(findViewById(R.id.suporte_ainda_nao), v -> {
            EditText campo = findViewById(R.id.suporte_mensagem);
            campo.setHint(R.string.suporte_ainda_hint);
            campo.requestFocus();
            InputMethodManager teclado = getSystemService(InputMethodManager.class);
            if (teclado != null) teclado.showSoftInput(campo, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void caixaDeEscrever() {
        if (findViewById(R.id.suporte_mensagem) != null) return;
        // esta fica embaixo mesmo deitado: é baixa, e quem escreve precisa ver a conversa
        View v = LayoutInflater.from(this).inflate(R.layout.suporte_pe_escrever, pe, false);
        ((ViewGroup) pe).addView(v);
        pe.setVisibility(View.VISIBLE);
        guardarSempre(v.findViewById(R.id.suporte_mensagem), "conversa:" + id);
        botao(v.findViewById(R.id.suporte_mandar), b -> {
            String texto = ((EditText) findViewById(R.id.suporte_mensagem)).getText().toString().trim();
            if (texto.isEmpty()) {
                findViewById(R.id.suporte_mensagem).requestFocus();
                return;
            }
            mandar(fim -> SuporteBr.responder(this, id, texto, fim), true);
        });
    }

    private interface Pedido { void fazer(SuporteBr.Fim<SuporteBr.Volta<SuporteBr.Conversa>> fim); }

    private void mandar(Pedido pedido, boolean escrita) {
        if (enviando) return;
        travar(true);
        problema(getString(R.string.suporte_mandando));
        pedido.fazer(v -> {
            if (v.ok() && escrita) SuporteBr.guardarRascunho(this, "conversa:" + id, "");
            if (foiEmbora()) return;
            travar(false);
            if (!v.ok()) {
                naoFoi(v, 0);
                if (!escrita && v.status != 400) problema(getString(fraseDeFalha(v.status)));
                else if (escrita && v.status != 400 && !v.semConta()) problema(getString(R.string.suporte_mande_de_novo,
                        ((TextView) findViewById(R.id.suporte_problema)).getText()));
                return;
            }
            EditText campo = findViewById(R.id.suporte_mensagem);
            if (escrita && campo != null) {
                campo.setText("");
                campo.setHint(R.string.suporte_escreva_aqui);
            }
            mostrar(v.valor);
        });
    }

    private void travar(boolean sim) {
        enviando = sim;
        setRequestedOrientation(sim ? ActivityInfo.SCREEN_ORIENTATION_LOCKED : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        for (int i : new int[] { R.id.suporte_mandar, R.id.suporte_funcionou, R.id.suporte_ainda_nao }) {
            View v = findViewById(i);
            if (v != null) v.setEnabled(!sim);
        }
    }
}
