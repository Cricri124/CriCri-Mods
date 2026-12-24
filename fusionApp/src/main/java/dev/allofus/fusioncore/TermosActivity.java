package dev.allofus.fusioncore;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.method.LinkMovementMethod;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.text.HtmlCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import dev.allofus.fusioncore.tools.Conta;
import dev.allofus.fusioncore.tools.TermosBr;
import dev.allofus.fusioncore.tools.Utilities;

/**
 * (24/12, ele: "pq não faz o aceitar termos direto do app ao invés do jogo pra não ser chato?" e "só aceitar uma coisa com tudo nela ao invés de 5?")
 * Antes do JOGAR: a idade e um botão. Cada parte abre o texto completo, que vem do servidor (tools/TermosBr). O nome no ranking, opcional, não está
 * aqui: fica em Minha conta. Também abre de Conta, para rever e para retirar o aceite.
 */
public class TermosActivity extends AppCompatActivity {
    private static final String EXTRA_REVER = "rever", ESTADO_IDADE = "idade";

    private TermosBr.Documento termos;
    private String idade;
    private boolean rever, soOAceite;

    /** Para os testes: a folha do texto completo na tela. */
    static BottomSheetDialog ultimaFolha;

    /** A única porta (SelectorActivity.maybeLaunchBootstrap): true quando a tela abriu no lugar do jogo; aceito ou pulado, o app volta e abre o jogo. */
    static boolean antesDoJogo(Activity tela) {
        if (!TermosBr.precisa(tela)) return false;
        tela.startActivity(new Intent(tela, TermosActivity.class));
        return true;
    }

    static void abrirEmConta(Activity tela) {
        tela.startActivity(new Intent(tela, TermosActivity.class).putExtra(EXTRA_REVER, true));
    }

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        termos = TermosBr.documento(this);
        if (termos == null) {
            finish();
            return;
        }
        rever = getIntent().getBooleanExtra(EXTRA_REVER, false);
        soOAceite = TermosBr.soOAceite(this);
        idade = estado == null ? null : estado.getString(ESTADO_IDADE);
        setContentView(R.layout.activity_termos);
        Utilities.applyWindowInsets(findViewById(R.id.termos_root), 0);
        com.google.android.material.appbar.MaterialToolbar barra = findViewById(R.id.termos_toolbar);
        barra.setNavigationOnClickListener(v -> finish());
        if (rever) barra.setTitle(R.string.termos_barra_conta);

        ViewGroup partes = findViewById(R.id.termos_partes);
        for (TermosBr.Parte p : termos.partes) {
            View linha = LayoutInflater.from(this).inflate(R.layout.item_termos_parte, partes, false);
            ((TextView) linha.findViewById(R.id.termos_parte_nome)).setText(p.nome);
            ((TextView) linha.findViewById(R.id.termos_parte_curto)).setText(p.curto);
            linha.setOnClickListener(v -> lerTudo(p));
            partes.addView(linha);
        }
        pintarFrase();
        findViewById(R.id.termos_aceitar).setOnClickListener(v -> aceitar());
        pintar();
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putString(ESTADO_IDADE, idade);
    }

    private void pintar() {
        boolean aceito = rever && TermosBr.emDia(this);
        String nome = Conta.nomeLembrado(this);
        TextView titulo = findViewById(R.id.termos_titulo), texto = findViewById(R.id.termos_texto);
        if (aceito) {
            titulo.setText(R.string.termos_titulo_aceito);
            long em = TermosBr.aceitoEm(this);
            texto.setText(em > 0 ? getString(R.string.termos_texto_aceito, dia(em))
                    : getString(R.string.termos_texto_aceito_sem_data));
        } else {
            titulo.setText(soOAceite ? (TermosBr.retirado(this) ? R.string.termos_titulo_retirado : R.string.termos_titulo_mudou) : R.string.termos_titulo);
            String de = soOAceite ? getString(R.string.termos_texto_mudou) : getString(R.string.termos_texto);
            texto.setText(nome == null || nome.isEmpty() ? de : getString(R.string.termos_conta, nome) + "\n" + de);
        }
        findViewById(R.id.termos_idade).setVisibility(aceito || soOAceite ? View.GONE : View.VISIBLE);
        findViewById(R.id.termos_aceitar).setVisibility(aceito ? View.GONE : View.VISIBLE);
        findViewById(R.id.termos_frase).setVisibility(aceito ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.termos_versao)).setText(getString(aceito ? R.string.termos_versao_so : R.string.termos_versao, termos.versao));
        TextView outro = findViewById(R.id.termos_outro);
        outro.setText(aceito ? R.string.termos_retirar : rever ? R.string.login_cancelar : R.string.termos_agora_nao);
        outro.setOnClickListener(v -> { if (aceito) confirmarRetirar(); else if (rever) finish(); else agoraNao(); });
        pintarIdade();
    }

    // A frase do botão, com o nome de cada parte abrindo o texto completo dela.
    private void pintarFrase() {
        android.text.SpannableString s = new android.text.SpannableString(termos.frase);
        String minuscula = termos.frase.toLowerCase(java.util.Locale.ROOT);
        for (TermosBr.Parte p : termos.partes) {
            int de = minuscula.indexOf(p.nome.toLowerCase(java.util.Locale.ROOT));
            if (de < 0) continue;
            s.setSpan(new android.text.style.ClickableSpan() {
                @Override public void onClick(View v) { lerTudo(p); }
                @Override public void updateDrawState(android.text.TextPaint t) {
                    t.setColor(ContextCompat.getColor(TermosActivity.this, R.color.cricri_link));
                    t.setUnderlineText(true);
                }
            }, de, de + p.nome.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        TextView frase = findViewById(R.id.termos_frase);
        frase.setText(s);
        frase.setMovementMethod(LinkMovementMethod.getInstance());
    }

    // As faixas vêm do servidor: duas por linha, com 48 dp de toque.
    private void pintarIdade() {
        ViewGroup grade = findViewById(R.id.termos_faixas);
        if (grade.getChildCount() == 0) {
            android.widget.LinearLayout linha = null;
            for (int i = 0; i < termos.faixas.size(); i++) {
                TermosBr.Faixa f = termos.faixas.get(i);
                if (i % 2 == 0) {
                    linha = new android.widget.LinearLayout(this);
                    grade.addView(linha);
                }
                TextView b = (TextView) LayoutInflater.from(this).inflate(R.layout.item_termos_idade, linha, false);
                b.setText(f.curto);
                b.setTag(f.id);
                b.setOnClickListener(v -> escolher(f.id));
                linha.addView(b);
            }
        }
        for (int l = 0; l < grade.getChildCount(); l++) {
            ViewGroup linha = (ViewGroup) grade.getChildAt(l);
            for (int i = 0; i < linha.getChildCount(); i++) {
                TextView b = (TextView) linha.getChildAt(i);
                boolean esta = b.getTag().equals(idade);
                b.setSelected(esta);
                b.setTextColor(ContextCompat.getColor(this, esta ? R.color.cricri_sobre_accent : R.color.cricri_texto));
            }
        }
        boolean menor = termos.menorId.equals(idade);
        findViewById(R.id.termos_idade).setBackgroundResource(idade == null ? R.drawable.bg_cartao_passo_agora : R.drawable.peca_cartao);
        TextView aviso = findViewById(R.id.termos_idade_aviso);
        aviso.setText(menor ? termos.menorTexto : getString(R.string.termos_idade_aviso));
        aviso.setTextColor(ContextCompat.getColor(this, menor ? R.color.cricri_warning : R.color.cricri_secundario));
        MaterialButton botao = findViewById(R.id.termos_aceitar);
        botao.setText(menor ? R.string.termos_jogar_sem : R.string.termos_aceito);
        botao.setAlpha(soOAceite || idade != null ? 1f : 0.55f);
        if (rever && TermosBr.emDia(this)) return;
        findViewById(R.id.termos_frase).setVisibility(menor ? View.GONE : View.VISIBLE);
        findViewById(R.id.termos_outro).setVisibility(menor ? View.INVISIBLE : View.VISIBLE);   // o botão grande já é o "agora não"
    }

    private void escolher(String id) {
        idade = id;
        pintarIdade();
    }

    private void aceitar() {
        if (!soOAceite && idade == null) {
            // o botão apagado também responde: mostra o que falta
            ((NestedScrollView) findViewById(R.id.termos_rolagem)).smoothScrollTo(0, 0);
            Toast.makeText(this, R.string.termos_falta_idade, Toast.LENGTH_SHORT).show();
            View cartao = findViewById(R.id.termos_idade);
            cartao.animate().translationX(dp(8)).setDuration(60).withEndAction(() -> cartao.animate().translationX(-dp(8)).setDuration(60)
                    .withEndAction(() -> cartao.animate().translationX(0).setDuration(60)));
            return;
        }
        if (!soOAceite && termos.menorId.equals(idade)) {
            agoraNao();   // menos de 13: nada fica guardado; o app continua servindo para os servidores oficiais
            return;
        }
        try {
            TermosBr.aceitar(this, termos, idade);
        } catch (Exception e) {
            Toast.makeText(this, R.string.termos_erro, Toast.LENGTH_LONG).show();
            return;
        }
        if (rever) {
            Toast.makeText(this, R.string.termos_guardado, Toast.LENGTH_LONG).show();
            finish();
        } else jogar();
    }

    private void agoraNao() {
        TermosBr.pular(this);
        if (rever) finish();
        else jogar();
    }

    /** De volta à tela inicial com o pedido de jogar: ela abre o jogo pelo caminho de sempre. */
    private void jogar() {
        startActivity(new Intent(this, SelectorActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(SelectorActivity.EXTRA_JOGAR_AGORA, true).putExtra(SelectorActivity.EXTRA_DOS_TERMOS, true));
        finish();
    }

    private void confirmarRetirar() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.termos_retirar_titulo).setMessage(R.string.termos_retirar_texto)
                .setPositiveButton(R.string.termos_retirar_sim, (d, w) -> TermosBr.retirar(this, texto -> {
                    Toast.makeText(this, texto, Toast.LENGTH_LONG).show();
                    if (!isFinishing()) finish();
                }))
                .setNegativeButton(R.string.login_cancelar, null)
                .show();
    }

    /** O resumo e o texto completo de uma parte, como no site. */
    private void lerTudo(TermosBr.Parte p) {
        BottomSheetDialog folha = new BottomSheetDialog(this, R.style.CriCri_Sheet_Login);
        View v = LayoutInflater.from(folha.getContext()).inflate(R.layout.sheet_termos, null, false);
        ((TextView) v.findViewById(R.id.termos_folha_titulo)).setText(p.titulo);
        SpannableStringBuilder resumo = new SpannableStringBuilder();
        for (String f : p.resumo) {
            int de = resumo.length();
            resumo.append(f).append("\n");
            resumo.setSpan(new android.text.style.BulletSpan(dp(9), ContextCompat.getColor(this, R.color.cricri_accent)), de, resumo.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        ((TextView) v.findViewById(R.id.termos_folha_resumo)).setText(resumo);
        TextView completo = v.findViewById(R.id.termos_folha_texto);
        completo.setText(HtmlCompat.fromHtml(p.html + termos.rodape, HtmlCompat.FROM_HTML_MODE_LEGACY));
        completo.setMovementMethod(LinkMovementMethod.getInstance());
        v.findViewById(R.id.termos_folha_fechar).setOnClickListener(x -> folha.dismiss());
        folha.setContentView(v);
        FolhaDoLogin.acabar(this, folha, null);
        ultimaFolha = folha;
    }

    private static String dia(long ms) { return new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.ROOT).format(new java.util.Date(ms)); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /** O que a linha de Conta diz. */
    static String estado(Context context) {
        if (!TermosBr.emDia(context)) return context.getString(R.string.termos_linha_falta);
        long em = TermosBr.aceitoEm(context);
        return em > 0 ? context.getString(R.string.termos_linha_aceitos, dia(em))
                : context.getString(R.string.termos_linha);
    }
}
