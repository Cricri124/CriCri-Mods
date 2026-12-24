package dev.allofus.fusioncore;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

import dev.allofus.fusioncore.tools.CentralDeAvisos;
import dev.allofus.fusioncore.tools.SuporteBr;
import dev.allofus.fusioncore.tools.TelaDaCentral;
import dev.allofus.fusioncore.tools.TelaDoSabado;

/**
 * (24/12, folhas 1 e 2 aprovadas pelo CriCri) A moldura das telas do suporte: a barra com voltar e o sino, o conteúdo que rola, o pé com o
 * botão grande, e as telas de sem conta, sem internet e sem resposta. Deitado não sobra altura: o botão grande vai para o fim do conteúdo.
 */
abstract class SuporteTela extends AppCompatActivity {
    static final String EXTRA_ID = "id", EXTRA_ASSUNTO = "assunto";
    private static final int LARGURA_EM_PE = 480, LARGURA_DEITADO = 640;

    ViewGroup conteudo, pe;
    boolean deitado;
    /** Um pedido de cada vez: dois toques não mandam duas mensagens. */
    boolean enviando;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_suporte);
        Configuration c = getResources().getConfiguration();
        deitado = c.orientation == Configuration.ORIENTATION_LANDSCAPE;
        conteudo = findViewById(R.id.suporte_conteudo);
        pe = findViewById(R.id.suporte_pe);
        encaixar(findViewById(R.id.suporte_root));
        int sobra = dp(Math.max(0, c.screenWidthDp - (deitado ? LARGURA_DEITADO : LARGURA_EM_PE)) / 2f);
        for (View v : new View[] { conteudo, pe }) {
            v.setPadding(v.getPaddingLeft() + sobra, v.getPaddingTop(), v.getPaddingRight() + sobra, v.getPaddingBottom());
        }
        botao(findViewById(R.id.suporte_voltar), v -> getOnBackPressedDispatcher().onBackPressed());
        botao(findViewById(R.id.suporte_avisos), v -> TelaDaCentral.abrir(this, this::abrirDestino, () -> { }));
    }

    /** As barras do Android, o recorte da câmera e o teclado: o pé sobe com ele. */
    private static void encaixar(View raiz) {
        raiz.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        raiz.requestApplyInsets();
    }

    // ------------------------------------------------------------------ montar

    void titulo(String texto) {
        String grande = texto.toUpperCase(new Locale("pt", "BR"));
        escrever(findViewById(R.id.suporte_titulo), grande);
        setTitle(texto);
    }

    /** Troca o conteúdo por este layout, sem pé. Se ele já é o que está na tela, fica (o que a pessoa escreveu continua). */
    View por(int layout) {
        View atual = conteudo.getChildAt(0);
        if (atual != null && Integer.valueOf(layout).equals(atual.getTag())) return atual;
        conteudo.removeAllViews();
        semPe();
        View v = LayoutInflater.from(this).inflate(layout, conteudo, false);
        v.setTag(layout);
        conteudo.addView(v);
        return v;
    }

    void semPe() {
        pe.removeAllViews();
        pe.setVisibility(View.GONE);
        while (conteudo.getChildCount() > 1) conteudo.removeViewAt(1);
    }

    /** O botão grande do pé. {@code icone} 0: só a letra. */
    View botaoGrande(int texto, int icone, int fundo, int cor, View.OnClickListener toque) {
        semPe();
        ViewGroup lugar = deitado ? conteudo : pe;
        View b = LayoutInflater.from(this).inflate(R.layout.suporte_pe_botao, lugar, false);
        b.setBackgroundResource(fundo);
        ((TextView) b.findViewById(R.id.suporte_pe_letra)).setTextColor(cor);
        ImageView i = b.findViewById(R.id.suporte_pe_icone);
        i.setVisibility(icone == 0 ? View.GONE : View.VISIBLE);
        if (icone != 0) i.setImageResource(icone);
        if (deitado) ((LinearLayout.LayoutParams) b.getLayoutParams()).topMargin = dp(18);
        lugar.addView(b);
        pe.setVisibility(deitado ? View.GONE : View.VISIBLE);
        letraGrande(texto);
        botao(b, toque);
        return b;
    }

    void letraGrande(int texto) {
        View b = findViewById(R.id.suporte_pe_botao);
        if (b == null) return;
        ((TextView) b.findViewById(R.id.suporte_pe_letra)).setText(texto);
        b.setContentDescription(getString(texto));
    }

    static final int LETRA_AGUA = 0xFF0B2F2A, LETRA_CLARA = 0xFFF5F7FF;

    /** Uma linha que abre outra tela, com o risco embaixo menos na última. */
    View linha(ViewGroup lista, int icone, String nome, String sub, String numero, View.OnClickListener toque) {
        View v = LayoutInflater.from(this).inflate(R.layout.item_suporte_linha, lista, false);
        ((ImageView) v.findViewById(R.id.linha_icone)).setImageResource(icone);
        ((TextView) v.findViewById(R.id.linha_nome)).setText(nome);
        mostrarTexto(v.findViewById(R.id.linha_sub), sub);
        mostrarTexto(v.findViewById(R.id.linha_numero), numero);
        v.findViewById(R.id.linha_seta).setVisibility(numero.isEmpty() ? View.VISIBLE : View.GONE);
        v.setContentDescription(nome + (sub.isEmpty() ? "" : ". " + sub));
        botao(v, toque);
        lista.addView(v);
        return v;
    }

    static void semRiscoNaUltima(ViewGroup lista) {
        if (lista.getChildCount() > 0) lista.getChildAt(lista.getChildCount() - 1).setBackground(null);
    }

    /** Escolhas de uma só: a marcada fica acesa. */
    interface Escolheu { void indice(int i); }

    void escolhas(ViewGroup lista, String[] nomes, int marcada, Escolheu fim) {
        lista.removeAllViews();
        for (int i = 0; i < nomes.length; i++) {
            int este = i;
            View v = LayoutInflater.from(this).inflate(R.layout.item_suporte_opcao, lista, false);
            ((TextView) v.findViewById(R.id.opcao_texto)).setText(nomes[i]);
            v.setContentDescription(nomes[i]);
            v.setSelected(i == marcada);
            v.setFocusable(true);
            v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(RadioButton.class.getName());
                    info.setCheckable(true);
                    info.setChecked(host.isSelected());
                }
            });
            v.setOnClickListener(x -> {
                for (int k = 0; k < lista.getChildCount(); k++) lista.getChildAt(k).setSelected(k == este);
                fim.indice(este);
            });
            lista.addView(v);
        }
    }

    /** As mensagens, uma embaixo da outra. {@code lados}: as da pessoa à direita; senão tudo à esquerda. */
    void baloes(ViewGroup lista, java.util.List<SuporteBr.Mensagem> mensagens, boolean lados) {
        lista.removeAllViews();
        int coluna = Math.min(getResources().getConfiguration().screenWidthDp, deitado ? LARGURA_DEITADO : LARGURA_EM_PE) - 20;
        int maior = dp(coluna * 0.78f) - dp(28);
        boolean antesEraDaEquipe = false;
        for (SuporteBr.Mensagem m : mensagens) {
            View v = LayoutInflater.from(this).inflate(R.layout.item_suporte_balao, lista, false);
            LinearLayout balao = v.findViewById(R.id.balao);
            balao.setBackgroundResource(m.equipe ? R.drawable.suporte_balao_equipe : R.drawable.suporte_balao_meu);
            ((LinearLayout.LayoutParams) balao.getLayoutParams()).gravity = lados && !m.equipe ? Gravity.END : Gravity.START;
            // quem fala: a equipe se apresenta uma vez, e as seguidas dela não repetem
            v.findViewById(R.id.balao_equipe).setVisibility(m.equipe && !antesEraDaEquipe ? View.VISIBLE : View.GONE);
            antesEraDaEquipe = m.equipe;
            ((TextView) v.findViewById(R.id.balao_texto)).setText(m.texto);
            mostrarTexto(v.findViewById(R.id.balao_do_app), m.doApp.isEmpty() ? "" : getString(R.string.suporte_foi_junto, m.doApp));
            mostrarTexto(v.findViewById(R.id.balao_hora), m.hora);
            for (int id : new int[] { R.id.balao_texto, R.id.balao_do_app, R.id.balao_hora }) ((TextView) v.findViewById(id)).setMaxWidth(maior);
            balao.setContentDescription(getString(m.equipe ? R.string.suporte_equipe : R.string.suporte_voce) + ": " + m.texto + ". " + m.hora);
            lista.addView(v);
        }
    }

    // ------------------------------------------------------------------ as telas de quando não dá

    void procurando() {
        estado(R.string.suporte_procurando, R.string.suporte_procurando_texto, 0, null, 0, null);
    }

    /** Sem a conta ligada, ou com a chave que não vale mais: entrar (o app já sabe como) ou o suporte do site. Nunca um erro. */
    void semConta() {
        estado(R.string.suporte_entre_titulo, R.string.suporte_entre_texto, R.string.suporte_entre_botao,
                v -> inicio(new Intent().putExtra(SelectorActivity.EXTRA_ABA_CONTA, true)),
                R.string.suporte_no_site, v -> navegador(BuildConfig.SITE_URL + "/suporte"));
    }

    void semResposta(int status, View.OnClickListener tentar) {
        boolean rede = semInternet();
        estado(status == 429 ? R.string.suporte_espere_titulo : rede ? R.string.suporte_sem_internet_titulo : R.string.suporte_sem_resposta_titulo,
                status != 429 && rede ? R.string.suporte_sem_internet : fraseDeFalha(status), R.string.inicio_tentar, tentar, 0, null);
    }

    void estado(int titulo, int texto, int botao, View.OnClickListener toque, int outro, View.OnClickListener toqueDoOutro) {
        View v = por(R.layout.suporte_estado);
        escrever(v.findViewById(R.id.suporte_estado_titulo), getString(titulo));
        escrever(v.findViewById(R.id.suporte_estado_texto), getString(texto));
        botaoOuNada(v.findViewById(R.id.suporte_estado_botao), botao, toque);
        botaoOuNada(v.findViewById(R.id.suporte_estado_outro), outro, toqueDoOutro);
    }

    private void botaoOuNada(TextView b, int texto, View.OnClickListener toque) {
        b.setVisibility(texto == 0 ? View.GONE : View.VISIBLE);
        if (texto == 0) return;
        b.setText(texto);
        b.setContentDescription(getString(texto));
        botao(b, toque);
    }

    int fraseDeFalha(int status) {
        return status == 429 ? R.string.suporte_espere : semInternet() ? R.string.suporte_sem_internet_inteira : R.string.suporte_sem_resposta;
    }

    // ------------------------------------------------------------------ mandar

    /** Começou a mandar: o botão grande diz, e a tela não vira no meio (a resposta chegaria a uma tela que já não existe). */
    void mandando(boolean sim, int textoParado) {
        enviando = sim;
        setRequestedOrientation(sim ? ActivityInfo.SCREEN_ORIENTATION_LOCKED : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        if (findViewById(R.id.suporte_pe_botao) != null) letraGrande(sim ? R.string.suporte_enviando : textoParado);
        View b = findViewById(R.id.suporte_pe_botao);
        if (b != null) b.setEnabled(!sim);
        if (sim) problema("");
    }

    /** Não foi: a frase diz por quê, o texto continua na tela e no aparelho, e o botão vira TENTAR DE NOVO. */
    void naoFoi(SuporteBr.Volta<?> v, int textoParado) {
        mandando(false, v.status == 400 ? textoParado : R.string.inicio_tentar);
        problema(v.status == 400 && !v.problema.isEmpty() ? v.problema
                : getString(v.semConta() ? R.string.suporte_nao_foi_conta : v.status == 404 ? R.string.suporte_nao_existe
                : v.status == 429 ? R.string.suporte_nao_foi_espere
                : semInternet() ? R.string.suporte_nao_foi_internet : R.string.suporte_nao_foi_resposta));
    }

    void problema(String texto) {
        TextView t = findViewById(R.id.suporte_problema);
        if (t == null) return;
        mostrarTexto(t, texto);
        // embaixo do texto e às vezes fora da tela: rola até a frase
        if (!texto.isEmpty()) t.post(() -> t.requestRectangleOnScreen(new android.graphics.Rect(0, 0, t.getWidth(), t.getHeight()), false));
    }

    /** O que a pessoa escreve fica guardado no aparelho a cada letra; some quando chega na equipe. */
    void guardarSempre(EditText campo, String lugar) {
        if (campo.getText().length() == 0) campo.setText(SuporteBr.rascunho(this, lugar));
        campo.setSelection(campo.getText().length());
        campo.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { SuporteBr.guardarRascunho(SuporteTela.this, lugar, s.toString()); }
        });
    }

    /** A resposta chegou a uma tela que já fechou. */
    boolean foiEmbora() { return isFinishing() || isDestroyed(); }

    // ------------------------------------------------------------------ ir

    /** De volta à primeira tela, com um pedido para ela. */
    void inicio(Intent pedido) {
        startActivity(new Intent(this, SelectorActivity.class).putExtras(pedido).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    /** O mesmo caminho do JOGAR da primeira tela (o login vencido é renovado antes). */
    void jogar() {
        inicio(new Intent().putExtra(SelectorActivity.EXTRA_JOGAR_AGORA, true).putExtra(SelectorActivity.EXTRA_DOS_TERMOS, true));
    }

    void navegador(String endereco) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(endereco)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.chave_sem_navegador, Toast.LENGTH_LONG).show();
        }
    }

    /** Para onde um aviso do sino leva, aberto daqui. */
    private void abrirDestino(String destino) {
        if (CentralDeAvisos.NO_APP_CONTA.equals(destino)) inicio(new Intent().putExtra(SelectorActivity.EXTRA_ABA_CONTA, true));
        else if (CentralDeAvisos.NO_APP_SUPORTE.equals(destino)) startActivity(new Intent(this, SuporteActivity.class)
                .putExtra(SuporteActivity.EXTRA_A_RESPOSTA, true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        else if (TelaDaCentral.SABADO.equals(destino)) TelaDoSabado.abrir(this, this::abrirDestino);
        else if (TelaDoSabado.ABRIR_O_JOGO.equals(destino)) jogar();
        else if (destino.startsWith("/") && !destino.startsWith("//")) navegador(BuildConfig.SITE_URL + destino);
    }

    // ------------------------------------------------------------------ ajuda

    boolean semInternet() {
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            return cm != null && cm.getActiveNetwork() == null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void escrever(TextView t, String texto) { if (!texto.contentEquals(t.getText())) t.setText(texto); }

    static void mostrarTexto(TextView t, String texto) {
        escrever(t, texto);
        t.setVisibility(texto.isEmpty() ? View.GONE : View.VISIBLE);
    }

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /** Estas peças são letras e caixas com desenho: o leitor de tela precisa dizer "botão". */
    static void botao(View v, View.OnClickListener toque) {
        v.setClickable(true);
        v.setFocusable(true);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setOnClickListener(toque);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
    }
}
