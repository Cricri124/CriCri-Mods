package dev.allofus.fusioncore.inicio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.ViewGroup;

import androidx.appcompat.widget.AppCompatTextView;

import dev.allofus.fusioncore.R;

/**
 * A letra de título da tela inicial (22/12, folha 1 aprovada): Barlow Black apertada (0,82), na altura exata do desenho, com contorno
 * preto opcional.
 *
 * O texto nunca sai cortado nem com "...": primeiro tenta uma linha, encolhendo até {@link #MENOR_NUMA_LINHA}; se não couber (celular
 * pequeno, letra do Android a 150%), quebra em até maxLines linhas, só entre palavras, e encolhe o que for preciso.
 */
public class LetraDoMenu extends AppCompatTextView {
    private static final float APERTO = 0.82f;
    private static final float ESPACO_DP = 0.6f;
    /** A Barlow ocupa 1,2 do tamanho; no desenho a linha tem 1,0. */
    private static final float LINHA_DA_FONTE = 1.2f;
    private static final float MENOR_NUMA_LINHA = 0.8f;
    private static final float MENOR = 0.5f;

    private final float tamanho;
    private final float espaco;
    /** As letras pequenas (as luzes, embaixo de MODS e CONTA) ficam com a linha da própria fonte. */
    private final boolean linhaDaFonte;
    private final int linhas;
    private final int contorno;
    private final float grossura;
    private boolean linhaAparada;

    public LetraDoMenu(Context context, AttributeSet attrs) {
        super(context, attrs);
        tamanho = getTextSize();
        linhas = Math.max(1, getMaxLines() == Integer.MAX_VALUE ? 1 : getMaxLines());
        try (TypedArrayFechavel a = new TypedArrayFechavel(context.obtainStyledAttributes(attrs, R.styleable.LetraDoMenu))) {
            contorno = a.t.getColor(R.styleable.LetraDoMenu_contorno, 0);
            grossura = a.t.getDimension(R.styleable.LetraDoMenu_contornoGrossura, 0);
            setTextScaleX(a.t.getFloat(R.styleable.LetraDoMenu_aperto, APERTO));
            espaco = a.t.getDimension(R.styleable.LetraDoMenu_espaco,
                    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, ESPACO_DP, getResources().getDisplayMetrics()));
            linhaDaFonte = a.t.getBoolean(R.styleable.LetraDoMenu_linhaDaFonte, false);
        }
        setMaxLines(linhas);
        setIncludeFontPadding(false);
        if (!linhaDaFonte) setLineSpacing(0, 1 / LINHA_DA_FONTE);
        setHorizontallyScrolling(false);
        setLetterSpacing(espaco / tamanho);
    }

    private static final class TypedArrayFechavel implements AutoCloseable {
        final TypedArray t;

        TypedArrayFechavel(TypedArray t) { this.t = t; }

        @Override public void close() { t.recycle(); }
    }

    /** O que a linha da fonte tem a mais que a do desenho. */
    private float sobra() {
        return getTextSize() * (LINHA_DA_FONTE - 1f);
    }

    @SuppressLint("DrawAllocation")
    @Override
    protected void onMeasure(int largura, int altura) {
        if (MeasureSpec.getMode(largura) != MeasureSpec.UNSPECIFIED) {
            float cabe = MeasureSpec.getSize(largura) - getCompoundPaddingLeft() - getCompoundPaddingRight();
            usar(tamanhoQueCabe(cabe));
        } else {
            usar(tamanho);
        }
        super.onMeasure(largura, altura);
        // com a altura já dada, quem centraliza é a gravidade; sozinha, a linha perde a sobra da fonte em cima e embaixo
        linhaAparada = !linhaDaFonte && MeasureSpec.getMode(altura) != MeasureSpec.EXACTLY;
        if (linhaAparada) {
            setMeasuredDimension(getMeasuredWidth(), getMeasuredHeight() - Math.round(sobra()));
        }
    }

    private void usar(float px) {
        if (Math.abs(px - getTextSize()) > 0.1f) setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
    }

    private float tamanhoQueCabe(float cabe) {
        String texto = String.valueOf(getText());
        if (cabe <= 0 || texto.isEmpty()) return tamanho;
        TextPaint p = new TextPaint(getPaint());
        p.setTextSize(tamanho);
        if (texto.indexOf('\n') >= 0) {
            // (24/12) a quebra já vem escrita ("SUSPENSO DO / CRICRI BR"): a maior linha é que precisa caber
            float maior = 0;
            for (String linha : texto.split("\n")) maior = Math.max(maior, medir(p, linha));
            return maior <= cabe ? tamanho : Math.max(tamanho * MENOR, tamanho * cabe / maior * 0.985f);
        }
        float inteira = medir(p, texto);
        if (inteira <= cabe) return tamanho;
        float numaLinha = tamanho * cabe / inteira * 0.985f;
        if (numaLinha >= tamanho * MENOR_NUMA_LINHA || linhas == 1) return Math.max(tamanho * MENOR, numaLinha);
        for (float t = tamanho; t > tamanho * MENOR; t *= 0.96f) {
            p.setTextSize(t);
            if (linhasSemQuebrarPalavra(p, texto, cabe) <= linhas) return t;
        }
        return tamanho * MENOR;
    }

    private int linhasSemQuebrarPalavra(TextPaint p, String texto, float cabe) {
        int n = 1;
        String linha = "";
        for (String palavra : texto.split(" ")) {
            if (medir(p, palavra) > cabe) return Integer.MAX_VALUE;
            String junta = linha.isEmpty() ? palavra : linha + " " + palavra;
            if (medir(p, junta) > cabe) {
                n++;
                linha = palavra;
            } else {
                linha = junta;
            }
        }
        return n;
    }

    private static float medir(TextPaint p, String s) {
        return (float) Math.ceil(p.measureText(s)) + 1;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // a linha aparada é mais baixa que a letra com cedilha ou acento: quem segura a letra não pode cortar
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).setClipChildren(false);
    }

    /** Desenha as linhas direto, sem o super: ele corta tudo na altura da caixa, e o Ç de OPÇÕES perdia a cedilha. */
    @Override
    protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        if (linhaDaFonte || layout == null) {
            super.onDraw(canvas);
            return;
        }
        TextPaint p = getPaint();
        int salvo = canvas.save();
        canvas.translate(getTotalPaddingLeft(), getTotalPaddingTop() - (linhaAparada ? sobra() / 2f : 0));
        if (contorno != 0 && grossura > 0) {
            Paint.Style estilo = p.getStyle();
            Paint.Join junta = p.getStrokeJoin();
            float fio = p.getStrokeWidth();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(grossura * 2);
            p.setColor(contorno);
            layout.draw(canvas);
            p.setStyle(estilo);
            p.setStrokeJoin(junta);
            p.setStrokeWidth(fio);
        }
        p.setColor(getCurrentTextColor());
        layout.draw(canvas);
        canvas.restoreToCount(salvo);
    }
}
