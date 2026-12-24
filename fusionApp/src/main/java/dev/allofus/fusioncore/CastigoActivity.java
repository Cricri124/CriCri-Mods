package dev.allofus.fusioncore;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.allofus.fusioncore.tools.SuporteBr;

/**
 * (24/12, folha 2, tela 2) POR QUE FUI SUSPENSO: o motivo, quando, até quando, se foi o sistema ou a equipe (nunca quem) e as frases da própria
 * pessoa que ficaram registradas. Embaixo, PEDIR REVISÃO; com um pedido já feito, o botão leva a ele.
 */
public class CastigoActivity extends SuporteTela {
    /** VER O MOTIVO: com um pedido de revisão desse castigo, direto para ele (de lá dá para voltar ao motivo). */
    static void abrir(Activity tela) {
        SuporteBr.Situacao s = SuporteBr.situacao(tela);
        if (s != null && s.apelo != null) tela.startActivity(pedido(tela, s.apelo.pedido));
        else tela.startActivity(new Intent(tela, CastigoActivity.class));
    }

    static Intent pedido(Activity tela, String id) { return new Intent(tela, CastigoPedidoActivity.class).putExtra(EXTRA_ID, id); }

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        desenhar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        desenhar();
        SuporteBr.perguntar(this, () -> { if (!foiEmbora()) desenhar(); });
    }

    static boolean soOChat(SuporteBr.Castigo c) { return SuporteBr.SILENCIO.equals(c.tipo); }

    private void desenhar() {
        SuporteBr.Situacao s = SuporteBr.situacao(this);
        SuporteBr.Castigo c = SuporteBr.castigo(this);
        if (c == null) {
            titulo(getString(R.string.suporte_titulo));
            estado(R.string.castigo_acabou_titulo, R.string.castigo_acabou, R.string.castigo_voltar, v -> inicio(new Intent()), 0, null);
            return;
        }
        titulo(getString(soOChat(c) ? R.string.motivo_titulo_sem_chat
                : SuporteBr.BANIMENTO.equals(c.tipo) ? R.string.motivo_titulo_banido : R.string.motivo_titulo_suspenso));
        por(R.layout.suporte_motivo);
        long agora = System.currentTimeMillis();
        LinearLayout linhas = findViewById(R.id.motivo_linhas);
        linhas.removeAllViews();
        linha(linhas, R.string.motivo_motivo, c.motivo.isEmpty() ? getString(R.string.motivo_sem_motivo) : c.motivo);
        if (c.desde > 0) linha(linhas, R.string.motivo_quando, SuporteBr.dia(c.desde, agora));
        linha(linhas, R.string.motivo_volta, c.ate < 0 ? getString(R.string.motivo_sem_data) : SuporteBr.dia(c.ate, agora));
        linha(linhas, R.string.motivo_decidido, getString(c.automatico ? R.string.motivo_sistema : R.string.motivo_equipe));

        ViewGroup frases = findViewById(R.id.motivo_frases);
        while (frases.getChildCount() > 1) frases.removeViewAt(1);
        for (String f : c.frases) {
            TextView t = (TextView) LayoutInflater.from(this).inflate(R.layout.item_suporte_frase, frases, false);
            t.setText(getString(R.string.castigo_frase, f));
            frases.addView(t);
        }
        frases.setVisibility(c.frases.isEmpty() ? View.GONE : View.VISIBLE);
        if (c.frases.isEmpty()) semRiscoNaUltima(linhas);

        // "pessoa" na letra preta do app: a Barlow semi não tem negrito, e o <b> sozinho não aparece
        android.text.SpannableString engano = new android.text.SpannableString(getText(R.string.castigo_uma_pessoa));
        android.graphics.Typeface forte = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.barlow_black);
        for (android.text.style.StyleSpan b : engano.getSpans(0, engano.length(), android.text.style.StyleSpan.class)) {
            engano.setSpan(new android.text.style.MetricAffectingSpan() {
                @Override public void updateMeasureState(android.text.TextPaint p) { p.setTypeface(forte); }
                @Override public void updateDrawState(android.text.TextPaint p) { p.setTypeface(forte); }
            }, engano.getSpanStart(b), engano.getSpanEnd(b), 0);
            engano.removeSpan(b);
        }
        ((TextView) findViewById(R.id.motivo_engano)).setText(engano);

        boolean jaPediu = s != null && s.apelo != null, podePedir = !c.contesta.isEmpty();
        findViewById(R.id.motivo_engano).setVisibility(jaPediu || !podePedir ? View.GONE : View.VISIBLE);
        if (jaPediu) {
            String id = s.apelo.pedido;
            botaoGrande(R.string.castigo_ver_pedido, 0, R.drawable.peca_botao_agua, LETRA_AGUA, v -> {
                startActivity(pedido(this, id));
                finish();
            });
        } else if (podePedir) {
            botaoGrande(R.string.castigo_pedir, R.drawable.ic_suporte_martelo, R.drawable.peca_botao_agua, LETRA_AGUA,
                    v -> startActivity(new Intent(this, CastigoPedirActivity.class).putExtra(CastigoPedirActivity.EXTRA_CONTESTA, c.contesta)));
        } else semPe();
    }

    private void linha(LinearLayout linhas, int nome, String valor) {
        View v = LayoutInflater.from(this).inflate(R.layout.item_suporte_motivo, linhas, false);
        ((TextView) v.findViewById(R.id.motivo_nome)).setText(nome);
        ((TextView) v.findViewById(R.id.motivo_valor)).setText(valor);
        v.setContentDescription(getString(nome) + ": " + valor);
        v.setFocusable(false);
        androidx.core.view.ViewCompat.setScreenReaderFocusable(v, true);
        linhas.addView(v);
    }
}
