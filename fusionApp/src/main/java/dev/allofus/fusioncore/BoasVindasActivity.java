package dev.allofus.fusioncore;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import dev.allofus.fusioncore.tools.Utilities;

/**
 * CriCri Mods (06/12/2026, frente Play Store): as boas-vindas da primeira abertura, em 3 passos — o que é o app, como funciona e
 * "Seus dados". O 3º passo é o aviso claro (prominent disclosure) que a Google Play pede antes de qualquer dado sair do aparelho, com
 * a política de privacidade inteira dentro do app e o aviso de não afiliação da Innersloth.
 *
 * Aparece uma vez por versão do texto ({@link #VERSAO}); quem já usava o app (atualizou) também vê, uma vez. Antes de concordar,
 * "Voltar" no 1º passo fecha o app (a tela inicial não abre sem o aviso). Os textos que mudam por canal (loja x Beta do site) vêm dos
 * recursos do sabor; o selo BETA/TESTE só aparece fora da loja.
 */
public class BoasVindasActivity extends AppCompatActivity {
    static final String PREFS = "cricri_boas_vindas";
    /** Sobe quando o texto de dados mudar de um jeito que a pessoa precise ler de novo. */
    // 2 (06/12): Play, mods embutidos, o que o login guarda, moderação com chat ao vivo, pedido de avaliação: quem já aceitou vê uma vez
    // 3 (07/12): os termos juntos (o que os outros jogadores veem, replay da denúncia, Concordo/Discordo, só o dono fala com todas
    // as salas, relatório de erro sem dado pessoal, microfone e Wi-Fi opcionais, contato): quem já aceitou vê uma vez de novo
    // 4 (21/12): a live (canal do YouTube pelo chat, o que a fila guarda, o chat lido pelo servidor, as ideias do /ia): a política promete
    // mostrar o texto novo quando ela muda, então quem já aceitou vê uma vez de novo
    // 6 (25/12): o que vai junto quando a pessoa pede ajuda pelo app (frase aprovada pelo CriCri)
    static final int VERSAO = 6;
    private static final String CHAVE = "aceitou_versao";
    private static final String ESTADO_PASSO = "passo";

    private static final int[][] PASSOS = {
            { R.string.bv1_titulo, R.string.bv1_texto, R.string.bv1_item1, R.string.bv1_item2 },
            { R.string.bv2_titulo, R.string.bv2_texto, R.string.bv2_item1, R.string.bv2_item2, R.string.bv2_item3 },
            { R.string.bv3_titulo, R.string.bv3_texto, R.string.bv3_item1, R.string.bv3_item2, R.string.bv3_item3, R.string.bv3_item4,
                    R.string.bv3_item5, R.string.bv3_item6 },
    };

    // (06/12) one picture per page, from what the app already has: its art, the mods' blocks, the key of the account
    static final int[] IMAGENS = { R.drawable.icone_cricri_arte, R.drawable.ic_mod_padrao, R.drawable.ic_mod_conta };

    /** (21/12) quem já tinha aceitado o texto 3 vê uma página só: o que mudou. Os outros veem os 3 passos. Ao subir a VERSAO, trocar os textos bv4. */
    private static final int[][] SO_O_QUE_MUDOU = {
            { R.string.bv5_titulo, R.string.bv5_texto, R.string.bv5_item1, R.string.bv5_item2 },
    };

    private int[][] passos = PASSOS;
    private int passo;

    /** Precisa mostrar? (ainda não concordou com esta versão do texto) */
    public static boolean precisa(Context context) {
        return context.getSharedPreferences(PREFS, MODE_PRIVATE).getInt(CHAVE, 0) < VERSAO;
    }

    /**
     * A única chamada da tela inicial (SelectorActivity.onCreate): troca o fundo da janela da abertura (a arte do splash nos Android
     * 7–11) pela cor lisa e, se a pessoa ainda não viu as boas-vindas, abre por cima. Devolve true quando abriu.
     */
    public static boolean aoAbrir(Activity tela) {
        tela.getWindow().setBackgroundDrawableResource(R.color.cricri_fundo);
        if (!precisa(tela)) return false;
        tela.startActivity(new Intent(tela, BoasVindasActivity.class));
        tela.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        return true;
    }

    public static void marcarAceito(Context context) {
        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(CHAVE, VERSAO).apply();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Utilities.init(this);
        setContentView(R.layout.activity_boas_vindas);
        Utilities.applyWindowInsets(findViewById(R.id.bv_raiz), 0);
        if (getSharedPreferences(PREFS, MODE_PRIVATE).getInt(CHAVE, 0) == VERSAO - 1) passos = SO_O_QUE_MUDOU;
        passo = savedInstanceState != null ? savedInstanceState.getInt(ESTADO_PASSO, 0) : 0;

        findViewById(R.id.bv_imagem).setClipToOutline(true);
        findViewById(R.id.bv_imagem).setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getWidth() * 0.24f);
            }
        });
        TextView selo = findViewById(R.id.bv_canal);
        String textoSelo = getString(R.string.bv_canal_selo);
        selo.setText(textoSelo);
        selo.setVisibility(textoSelo.isEmpty() ? View.GONE : View.VISIBLE);

        findViewById(R.id.bv_voltar).setOnClickListener(v -> voltar());
        findViewById(R.id.bv_proximo).setOnClickListener(v -> avancar());
        findViewById(R.id.bv_politica).setOnClickListener(v -> mostrarPolitica());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                voltar();
            }
        });
        montar(false);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(ESTADO_PASSO, passo);
    }

    int passoAtual() {
        return passo;
    }

    void avancar() {
        if (passo < passos.length - 1) {
            passo++;
            montar(true);
        } else {
            marcarAceito(this);
            finish();
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }
    }

    void voltar() {
        if (passo > 0) {
            passo--;
            montar(true);
        } else {
            // sem concordar, a tela inicial não abre: sai do app inteiro (abrir de novo mostra estas boas-vindas)
            finishAffinity();
        }
    }

    private void montar(boolean animar) {
        int[] p = passos[passo];
        ((ImageView) findViewById(R.id.bv_imagem)).setImageResource(IMAGENS[IMAGENS.length - passos.length + passo]);
        ((TextView) findViewById(R.id.bv_titulo)).setText(p[0]);
        ((TextView) findViewById(R.id.bv_texto)).setText(p[1]);
        LinearLayout itens = findViewById(R.id.bv_itens);
        itens.removeAllViews();
        for (int i = 2; i < p.length; i++) itens.addView(item(getString(p[i])));
        boolean ultimo = passo == passos.length - 1;
        findViewById(R.id.bv_politica).setVisibility(ultimo ? View.VISIBLE : View.GONE);
        findViewById(R.id.bv_aviso).setVisibility(ultimo || passo == 0 ? View.VISIBLE : View.GONE);
        // no 1º passo o botão fecha o app: diz isso
        ((MaterialButton) findViewById(R.id.bv_voltar)).setText(passo == 0 ? R.string.bv_sair : R.string.bv_voltar);
        MaterialButton proximo = findViewById(R.id.bv_proximo);
        proximo.setText(ultimo ? R.string.bv_comecar : R.string.bv_proximo);
        pontos();
        ((ScrollView) findViewById(R.id.bv_rolagem)).scrollTo(0, 0);
        View pagina = findViewById(R.id.bv_pagina);
        pagina.setContentDescription(getString(R.string.bv_passo, passo + 1, passos.length));
        if (animar) {
            pagina.setAlpha(0f);
            pagina.setTranslationX(dp(24));
            pagina.animate().alpha(1f).translationX(0f).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private View item(String texto) {
        LinearLayout linha = new LinearLayout(this);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        linha.setPadding(0, dp(7), 0, dp(7));
        View marca = new View(this);
        LinearLayout.LayoutParams lm = new LinearLayout.LayoutParams(dp(8), dp(8));
        lm.topMargin = dp(8);
        lm.setMarginEnd(dp(12));
        marca.setLayoutParams(lm);
        android.graphics.drawable.GradientDrawable bola = new android.graphics.drawable.GradientDrawable();
        bola.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bola.setColor(ContextCompat.getColor(this, R.color.cricri_accent));
        marca.setBackground(bola);
        marca.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        TextView t = new TextView(this);
        t.setText(texto);
        t.setTextColor(ContextCompat.getColor(this, R.color.cricri_texto));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setLineSpacing(dp(2), 1f);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        linha.addView(marca);
        linha.addView(t);
        return linha;
    }

    private void pontos() {
        LinearLayout pontos = findViewById(R.id.bv_pontos);
        pontos.removeAllViews();
        pontos.setVisibility(passos.length > 1 ? View.VISIBLE : View.INVISIBLE);
        for (int i = 0; i < passos.length; i++) {
            View ponto = new View(this);
            boolean atual = i == passo;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(atual ? 22 : 8), dp(8));
            lp.setMarginStart(dp(4));
            lp.setMarginEnd(dp(4));
            lp.gravity = Gravity.CENTER_VERTICAL;
            ponto.setLayoutParams(lp);
            android.graphics.drawable.GradientDrawable forma = new android.graphics.drawable.GradientDrawable();
            forma.setCornerRadius(dp(4));
            forma.setColor(ContextCompat.getColor(this, atual ? R.color.cricri_accent : R.color.cricri_linha));
            ponto.setBackground(forma);
            pontos.addView(ponto);
        }
    }

    private void mostrarPolitica() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.bv_politica_titulo)
                .setMessage(R.string.politica_privacidade_texto)
                .setPositiveButton(R.string.bv_fechar, null)
                .show();
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
