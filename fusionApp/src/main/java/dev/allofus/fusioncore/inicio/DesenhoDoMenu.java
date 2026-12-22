package dev.allofus.fusioncore.inicio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Os fundos da tela inicial (22/12, folha 1 aprovada), desenhados por código com as cores e medidas do desenho (1 px de lá = 1 dp).
 * É desenho nosso: nenhum sprite, letra ou logo do Among Us entra no app. As classes de brilho refazem o linear-gradient do CSS.
 *
 * A sombra de baixo fica DENTRO dos limites da view (a view é a caixa do desenho mais a sombra), para não ser cortada pelo pai.
 */
public final class DesenhoDoMenu {
    private DesenhoDoMenu() {}

    /** As cores de um botão: corpo, listra clara, faixa de baixo e letra. */
    public enum Cor {
        AGUA(0xFF2CE8C9, 0xFF93F4E2, 0xFF1A9C87),
        VERDE(0xFF2ECC5C, 0xFF8FE6AB, 0xFF219242),
        TEAL(0xFF4A7F79, 0xFF568C86, 0xFF3A6762),
        CINZA(0xFF4F5252, 0, 0xFF3B3E3E);

        final int corpo, listra, faixa;

        Cor(int corpo, int listra, int faixa) {
            this.corpo = corpo;
            this.listra = listra;
            this.faixa = faixa;
        }
    }

    private abstract static class Desenho extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float dp;

        Desenho(Context c) { dp = c.getResources().getDisplayMetrics().density; }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(@Nullable ColorFilter filtro) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        final void caixa(Canvas c, RectF r, float raioDp, int cor) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(cor);
            c.drawRoundRect(r, raioDp * dp, raioDp * dp, p);
        }

        /** Um fio de {@code grossura} dp por dentro da borda da caixa. */
        final void fio(Canvas c, RectF r, float raioDp, float grossura, int cor) {
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(grossura * dp);
            p.setColor(cor);
            RectF meio = dentro(r, grossura / 2);
            float raio = Math.max(0, raioDp - grossura / 2) * dp;
            c.drawRoundRect(meio, raio, raio, p);
            p.setStyle(Paint.Style.FILL);
        }

        final RectF dentro(RectF r, float quanto) {
            float q = quanto * dp;
            return new RectF(r.left + q, r.top + q, r.right - q, r.bottom - q);
        }

        /** Faixas claras em diagonal, no mesmo ângulo e porcentagem do linear-gradient do desenho. */
        final void faixas(Canvas c, RectF area, float graus, int[] cores, float[] pontos) {
            double a = Math.toRadians(graus);
            float dx = (float) Math.sin(a), dy = (float) -Math.cos(a);
            float meio = (Math.abs(area.width() * dx) + Math.abs(area.height() * dy)) / 2;
            float cx = area.centerX(), cy = area.centerY();
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(cx - dx * meio, cy - dy * meio, cx + dx * meio, cy + dy * meio, cores, pontos, Shader.TileMode.CLAMP));
            c.drawRect(area, p);
            p.setShader(null);
        }

        static int transparente(int cor) { return cor & 0x00FFFFFF; }
    }

    /** A parede: verde escuro em degradê, com as emendas das placas. {@code emCima} e {@code embaixo}: as barras do celular, que ficam fora da view. */
    public static final class Parede extends Desenho {
        private static final float EM_CIMA = 26, EMBAIXO = 18;
        private final float emCima;

        public Parede(Context c, boolean deitado) {
            super(c);
            emCima = deitado ? 0 : EM_CIMA;
        }

        @Override public void draw(@NonNull Canvas c) {
            Rect r = getBounds();
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, r.top - emCima * dp, 0, r.bottom + EMBAIXO * dp,
                    new int[] { 0xFF35605A, 0xFF2A4C47, 0xFF213D39 }, new float[] { 0, 0.6f, 1 }, Shader.TileMode.CLAMP));
            c.drawRect(r, p);
            p.setShader(null);
            p.setColor(0xFF24403C);
            for (int x = 0; x <= 240; x += 120) c.drawRect(r.left + x * dp, r.top, r.left + (x + 2) * dp, r.bottom, p);
            for (float y : new float[] { 226 - emCima, 520 - emCima }) c.drawRect(r.left, r.top + y * dp, r.right, r.top + (y + 2) * dp, p);
        }

        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** Uma caixa simples: contorno, corpo, sombra embaixo e fio claro por dentro (barra de cima, quadro dos botões do topo, cartões, listas). */
    public static final class Caixa extends Desenho {
        private final int corpo, contorno, sombra, fioClaro;
        private final float raio, borda, alturaDaSombra, fio;
        private float raioDeCima = -1;
        private float folgaX, folgaY;

        public Caixa(Context c, int corpo, int contorno, float borda, float raio, int sombra, float alturaDaSombra, int fioClaro, float fio) {
            super(c);
            this.corpo = corpo;
            this.contorno = contorno;
            this.borda = borda;
            this.raio = raio;
            this.sombra = sombra;
            this.alturaDaSombra = alturaDaSombra;
            this.fioClaro = fioClaro;
            this.fio = fio;
        }

        public Caixa(Context c, int corpo, int contorno, float borda, float raio) {
            this(c, corpo, contorno, borda, raio, 0, 0, 0, 0);
        }

        /** A lista de MAIS OPÇÕES cola no botão de cima: sem canto redondo no topo. */
        public Caixa retaEmCima() {
            raioDeCima = 0;
            return this;
        }

        /** O desenho menor que a área de toque (o sino tem 42x38 e o dedo ganha 50x52). */
        public Caixa comFolga(float x, float y) {
            folgaX = x;
            folgaY = y;
            return this;
        }

        @Override public void draw(@NonNull Canvas c) {
            RectF r = new RectF(getBounds());
            r.inset(folgaX * dp, folgaY * dp);
            c.save();
            if (raioDeCima == 0) {
                c.clipRect(r);
                r.top -= raio * 2 * dp;   // o canto de cima sobe para fora do recorte
            }
            if (sombra != 0) {
                caixa(c, r, raio, sombra);
                r.bottom -= alturaDaSombra * dp;
            }
            caixa(c, r, raio, contorno);
            RectF miolo = dentro(r, borda);
            caixa(c, miolo, raio - borda, corpo);
            if (fioClaro != 0) fio(c, miolo, raio - borda, fio, fioClaro);
            c.restore();
            if (raioDeCima == 0) {
                RectF topo = new RectF(getBounds());
                p.setColor(contorno);
                c.drawRect(topo.left, topo.top, topo.right, topo.top + borda * dp, p);
                if (fioClaro != 0) {
                    p.setColor(fioClaro);
                    c.drawRect(topo.left + borda * dp, topo.top + borda * dp, topo.right - borda * dp, topo.top + (borda + fio) * dp, p);
                }
            }
        }
    }

    /** O botão: contorno preto, corpo, duas listras claras em diagonal, faixa escura embaixo e sombra. */
    public static final class Botao extends Desenho {
        public static final float SOMBRA = 3;
        private final Cor cor;
        private final boolean colado;

        public Botao(Context c, Cor cor) { this(c, cor, false); }

        /** {@code colado}: MAIS OPÇÕES aberto, sem canto embaixo e sem sombra, encostado na lista. */
        public Botao(Context c, Cor cor, boolean colado) {
            super(c);
            this.cor = cor;
            this.colado = colado;
        }

        @Override public void draw(@NonNull Canvas c) {
            RectF r = new RectF(getBounds());
            c.save();
            if (colado) {
                c.clipRect(r);
                r.bottom += 12 * dp;
            } else {
                caixa(c, r, 9, 0x73000000);
                r.bottom -= SOMBRA * dp;
            }
            caixa(c, r, 9, 0xFF101010);
            RectF miolo = dentro(r, 3);
            Path recorte = new Path();
            recorte.addRoundRect(miolo, 6 * dp, 6 * dp, Path.Direction.CW);
            caixa(c, miolo, 6, cor.corpo);
            c.save();
            c.clipPath(recorte);
            if (colado) miolo.bottom = getBounds().bottom - 3 * dp;
            p.setColor(cor.faixa);
            c.drawRect(miolo.left, miolo.bottom - 5 * dp, miolo.right, miolo.bottom, p);
            if (cor.listra != 0) {
                int t = transparente(cor.listra), l = cor.listra;
                // no desenho a faixa de baixo passa por cima das listras
                c.clipRect(miolo.left, miolo.top, miolo.right, miolo.bottom - 5 * dp);
                faixas(c, miolo, 118, new int[] { t, t, l, l, t, t, l, l, t, t }, new float[] { 0, .34f, .34f, .52f, .52f, .57f, .57f, .62f, .62f, 1 });
            }
            c.restore();
            if (colado) {
                p.setColor(0xFF101010);
                c.drawRect(getBounds().left, getBounds().bottom - 3 * dp, getBounds().right, getBounds().bottom, p);
            }
            c.restore();
        }

        @Override public void getOutline(@NonNull Outline o) {
            o.setRoundRect(getBounds(), 9 * dp);
        }
    }

    /** A janela da nave: moldura cinza grossa com o fio claro por dentro. O vidro é a view de dentro ({@link Vidro}). */
    public static final class Janela extends Desenho {
        public static final float SOMBRA = 4;

        public Janela(Context c) { super(c); }

        @Override public void draw(@NonNull Canvas c) {
            RectF r = new RectF(getBounds());
            caixa(c, r, 18, 0xFF0D1716);
            r.bottom -= SOMBRA * dp;
            caixa(c, r, 18, 0xFF141414);
            RectF miolo = dentro(r, 3);
            caixa(c, miolo, 15, 0xFF5A6063);
            fio(c, miolo, 15, 3, 0xFF80878C);
        }
    }

    /** O vidro da janela: espaço escuro, cinco estrelas e o reflexo fraco. */
    public static final class Vidro extends Desenho {
        /** x%, y%, raio em dp. */
        private static final float[][] ESTRELAS = { { .97f, .08f, 1.3f }, { .88f, .30f, 1.3f }, { .96f, .46f, 1.15f }, { .60f, .04f, 1.15f }, { .02f, .04f, 1.3f } };
        private static final int[] CORES = { 0xFFFFFFFF, 0xFFCFD6DC, 0xFF9999AA, 0xFFAAAABB, 0xFFFFFFFF };

        public Vidro(Context c) { super(c); }

        @Override public void draw(@NonNull Canvas c) {
            RectF r = new RectF(getBounds());
            caixa(c, r, 9, 0xFF121212);
            RectF miolo = dentro(r, 2.5f);
            caixa(c, miolo, 6.5f, 0xFF05070A);
            Path recorte = new Path();
            recorte.addRoundRect(miolo, 6.5f * dp, 6.5f * dp, Path.Direction.CW);
            c.save();
            c.clipPath(recorte);
            int a = 0x12FFFFFF, b = 0x0DFFFFFF, t = 0x00FFFFFF;
            faixas(c, miolo, 115, new int[] { t, t, a, a, t, t, b, b, t, t }, new float[] { 0, .62f, .62f, .72f, .72f, .75f, .75f, .78f, .78f, 1 });
            for (int i = 0; i < ESTRELAS.length; i++) {
                p.setColor(CORES[i]);
                c.drawCircle(miolo.left + miolo.width() * ESTRELAS[i][0], miolo.top + miolo.height() * ESTRELAS[i][1], ESTRELAS[i][2] * dp, p);
            }
            c.restore();
        }
    }

    /** O pé com o botão grande: fundo escuro e uma linha em cima. */
    public static final class Pe extends Desenho {
        public Pe(Context c) { super(c); }

        @Override public void draw(@NonNull Canvas c) {
            Rect r = getBounds();
            p.setColor(0xFF17211F);
            c.drawRect(r, p);
            p.setColor(0xFF0C1413);
            c.drawRect(r.left, r.top, r.right, r.top + 3 * dp, p);
        }
    }

    /**
     * Um ícone de app (o nosso, e o do Among Us INSTALADO, lido do Android na hora: não vem no APK) em quadrado de canto redondo, igual em
     * todo celular: o ícone adaptável é desenhado sem a máscara do aparelho, que em alguns é um círculo.
     */
    public static final class Icone extends Desenho {
        private final Drawable icone;
        private final float raio, borda;

        public Icone(Context c, Drawable icone, float raio, float borda) {
            super(c);
            this.icone = icone.getConstantState() != null ? icone.getConstantState().newDrawable(c.getResources()).mutate() : icone;
            this.raio = raio;
            this.borda = borda;
        }

        @Override public void draw(@NonNull Canvas c) {
            RectF r = new RectF(getBounds());
            if (borda > 0) caixa(c, r, raio, 0xFF101010);
            RectF miolo = dentro(r, borda);
            float raioDentro = Math.max(0, raio - borda) * dp;
            Path recorte = new Path();
            recorte.addRoundRect(miolo, raioDentro, raioDentro, Path.Direction.CW);
            c.save();
            c.clipPath(recorte);
            Rect alvo = new Rect(Math.round(miolo.left), Math.round(miolo.top), Math.round(miolo.right), Math.round(miolo.bottom));
            if (Build.VERSION.SDK_INT >= 26 && icone instanceof AdaptiveIconDrawable) {
                // as camadas têm 108 e a parte que aparece são os 72 do meio: um quarto a mais de cada lado
                alvo.inset(-Math.round(miolo.width() * .25f), -Math.round(miolo.height() * .25f));
                AdaptiveIconDrawable a = (AdaptiveIconDrawable) icone;
                for (Drawable camada : new Drawable[] { a.getBackground(), a.getForeground() }) {
                    if (camada == null) continue;
                    camada.setBounds(alvo);
                    camada.draw(c);
                }
            } else {
                icone.setBounds(alvo);
                icone.draw(c);
            }
            c.restore();
        }
    }
}
