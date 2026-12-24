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
        CINZA(0xFF4F5252, 0, 0xFF3B3E3E),
        /** (24/12, folhas do suporte) RESOLVEU! e FUNCIONOU; e VER O MOTIVO, na janela vermelha. */
        ESCURO(0xFF14572C, 0xFF316B46, 0xFF0E4020),
        AMARELO(0xFFF7C71F, 0xFFF8CE3A, 0xFFC79A0F);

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

        Desenho(Context c) { this(c.getResources().getDisplayMetrics().density); }

        Desenho(float dp) { this.dp = dp; }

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
            p.setColor(0xFF000000);
            p.setShader(gradiente(area, graus, cores, pontos));
            c.drawRect(area, p);
            p.setShader(null);
        }

        /** O degradê das faixas, para quem desenha muitas vezes e guarda o pronto (o {@link Vidro}). */
        static LinearGradient gradiente(RectF area, float graus, int[] cores, float[] pontos) {
            double a = Math.toRadians(graus);
            float dx = (float) Math.sin(a), dy = (float) -Math.cos(a);
            float meio = (Math.abs(area.width() * dx) + Math.abs(area.height() * dy)) / 2;
            float cx = area.centerX(), cy = area.centerY();
            return new LinearGradient(cx - dx * meio, cy - dy * meio, cx + dx * meio, cy + dy * meio, cores, pontos, Shader.TileMode.CLAMP);
        }

        static int transparente(int cor) { return cor & 0x00FFFFFF; }
    }

    /** A parede: verde escuro em degradê, com as emendas das placas. {@code emCima} e {@code embaixo}: as barras do celular, que ficam fora da view. */
    public static final class Parede extends Desenho {
        private static final float EM_CIMA = 26, EMBAIXO = 18;
        private final float emCima;

        public Parede(Context c, boolean deitado) { this(c.getResources().getDisplayMetrics().density, deitado); }

        Parede(float dp, boolean deitado) {
            super(dp);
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
        public Botao(Context c, Cor cor, boolean colado) { this(c.getResources().getDisplayMetrics().density, cor, colado); }

        Botao(float dp, Cor cor, boolean colado) {
            super(dp);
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

    /**
     * O vidro da janela: espaço escuro, estrelas e o reflexo fraco.
     *
     * (22/12, 40208, o CriCri: "o app assim tá muito congelado") Com a tela na frente, o espaço anda sozinho, como o fundo do menu do
     * jogo: estrelas em 3 distâncias correndo devagar para a esquerda (as de longe menores, mais fracas e mais lentas), um brilho leve
     * em algumas e, de 15 a 25 s, uma estrela cadente. Desenho nosso: só pontos e um risco, nenhuma peça do jogo. Quem dá o passo é a
     * {@link TelaInicial} ({@link #tempo}), no máximo 30 vezes por segundo; parado ({@link #parado}: bateria em economia, animações
     * desligadas no Android) fica o desenho da folha 1, com as cinco estrelas. Nada é criado a cada quadro: as estrelas nascem aqui, e o
     * recorte e o reflexo quando o tamanho muda.
     *
     * (22/12 14h25, coordenação: "num celular quase não se nota") Mais vivo: 42 estrelas em 3 tamanhos (as grandes com o dobro de antes
     * e mais rápidas, para dar profundidade), quase todas com um piscar suave; a primeira cadente aos 2 s de tela aberta e depois a cada
     * 5 a 8 s, mais grossa e longa; e o boneco do Among Us INSTALADO no celular (a camada da frente do ícone dele, lida do Android agora,
     * não vem no app) passando pequeno e girando pelo céu, como no menu do jogo, a cada 12 a 15 s. Sem o ícone em camadas, não passa
     * boneco nenhum (nunca um quadrado). Tudo atrás do texto e dos botões: é o fundo da janela.
     */
    public static final class Vidro extends Desenho {
        /** O desenho parado (o da folha 1): x%, y%, raio em dp. */
        private static final float[][] ESTRELAS = { { .97f, .08f, 1.3f }, { .88f, .30f, 1.3f }, { .96f, .46f, 1.15f }, { .60f, .04f, 1.15f }, { .02f, .04f, 1.3f } };
        private static final int[] CORES = { 0xFFFFFFFF, 0xFFCFD6DC, 0xFF9999AA, 0xFFAAAABB, 0xFFFFFFFF };
        /** As 3 distâncias (longe, meio, perto): quantas estrelas, raio em dp, velocidade em dp por segundo e a luz (0 a 255). */
        private static final int[] QUANTAS = { 22, 13, 7 };
        private static final float[] RAIO = { .75f, 1.4f, 2.6f };
        private static final float[] VELOCIDADE = { 3f, 7f, 14f };
        private static final int[] LUZ = { 115, 175, 215 };
        /** A estrela cadente: a primeira depois de abrir a tela, de quanto em quanto tempo (ms), quanto dura e o rastro (dp). */
        public static final int CADENTE_PRIMEIRA = 2000, CADENTE_MIN = 5000, CADENTE_MAX = 8000, CADENTE_DURA = 1000;
        private static final float RASTRO = 56, CADENTE_ANDA = .42f;
        /** O boneco: o primeiro depois de abrir, de quanto em quanto tempo (ms), quanto leva para atravessar, tamanho (dp), giro (graus/s). */
        public static final int BONECO_PRIMEIRO = 5000, BONECO_MIN = 12000, BONECO_MAX = 15000, BONECO_DURA = 9000;
        private static final float BONECO_LADO = 30, BONECO_GIRO = 38;
        /** Para a esquerda e um pouco para baixo (já com o tamanho 1). */
        private static final float CAD_DX = -.88f, CAD_DY = .47f;
        private static final int PEDACOS_DO_RASTRO = 7;

        private final int total;
        private final float[] x, y, raio, velocidade, fase, periodo;
        private final int[] luz, cor;
        private final boolean[] pisca;
        private final java.util.Random sorte = new java.util.Random(2212);
        private final RectF fora = new RectF(), miolo = new RectF();
        private final Path recorte = new Path();
        private LinearGradient reflexo;
        private boolean vivo;
        private long agora, inicio = -1, proximaCadente, comecoDaCadente = -1;
        /** Onde a cadente nasce, em fração do vidro. */
        private float cadX, cadY;
        /** A camada da frente do ícone do jogo instalado (uma cópia só nossa), ou null: sem ela, nenhum boneco. */
        @Nullable private Drawable boneco;
        private long proximoBoneco = -1, comecoDoBoneco = -1;
        private float bonY, bonGiro0;
        private boolean bonParaDireita;

        public Vidro(Context c) {
            super(c);
            total = QUANTAS[0] + QUANTAS[1] + QUANTAS[2];
            x = new float[total];
            y = new float[total];
            raio = new float[total];
            velocidade = new float[total];
            fase = new float[total];
            periodo = new float[total];
            luz = new int[total];
            cor = new int[total];
            pisca = new boolean[total];
            int i = 0;
            for (int camada = 0; camada < 3; camada++) {
                for (int k = 0; k < QUANTAS[camada]; k++, i++) {
                    x[i] = sorte.nextFloat();
                    y[i] = .03f + .94f * sorte.nextFloat();
                    raio[i] = RAIO[camada] * (.85f + .3f * sorte.nextFloat());
                    velocidade[i] = VELOCIDADE[camada] * (.9f + .2f * sorte.nextFloat());
                    luz[i] = LUZ[camada];
                    cor[i] = CORES[1 + sorte.nextInt(3)] & 0x00FFFFFF;
                    if (sorte.nextInt(3) == 0) cor[i] = 0x00FFFFFF;
                    // um piscar suave em quase todas (3 de 4)
                    pisca[i] = sorte.nextInt(4) != 0;
                    fase[i] = (float) (sorte.nextFloat() * Math.PI * 2);
                    periodo[i] = 2.2f + 2.6f * sorte.nextFloat();
                }
            }
        }

        @Override protected void onBoundsChange(@NonNull Rect b) {
            fora.set(b);
            miolo.set(fora);
            miolo.inset(2.5f * dp, 2.5f * dp);
            recorte.reset();
            recorte.addRoundRect(miolo, 6.5f * dp, 6.5f * dp, Path.Direction.CW);
            int a = 0x12FFFFFF, bb = 0x0DFFFFFF, t = 0x00FFFFFF;
            reflexo = miolo.isEmpty() ? null
                    : gradiente(miolo, 115, new int[] { t, t, a, a, t, t, bb, bb, t, t }, new float[] { 0, .62f, .62f, .72f, .72f, .75f, .75f, .78f, .78f, 1 });
        }

        /** Um passo do céu, no relógio do Android ({@code SystemClock.uptimeMillis}). {@code podeCadente}: nada mais está pulsando. */
        public void tempo(long agoraMs, boolean podeCadente) {
            vivo = true;
            agora = agoraMs;
            if (inicio < 0) {
                inicio = agoraMs;
                proximaCadente = agoraMs + CADENTE_PRIMEIRA;
                proximoBoneco = agoraMs + BONECO_PRIMEIRO;
            }
            if (comecoDoBoneco >= 0 && agoraMs - comecoDoBoneco >= BONECO_DURA) comecoDoBoneco = -1;
            if (comecoDoBoneco < 0 && agoraMs >= proximoBoneco) {
                if (boneco != null) {
                    comecoDoBoneco = agoraMs;
                    bonY = .18f + .64f * sorte.nextFloat();
                    bonParaDireita = sorte.nextBoolean();
                    bonGiro0 = 360 * sorte.nextFloat();
                }
                proximoBoneco = agoraMs + BONECO_MIN + sorte.nextInt(BONECO_MAX - BONECO_MIN + 1);
            }
            if (comecoDaCadente >= 0 && agoraMs - comecoDaCadente >= CADENTE_DURA) comecoDaCadente = -1;
            if (comecoDaCadente < 0 && agoraMs >= proximaCadente) {
                if (podeCadente) {
                    comecoDaCadente = agoraMs;
                    cadX = .5f + .45f * sorte.nextFloat();
                    cadY = .04f + .3f * sorte.nextFloat();
                    proximaCadente = agoraMs + intervalo();
                } else {
                    proximaCadente = agoraMs + 1500;   // espera o brilho do JOGAR passar: uma coisa de cada vez
                }
            }
        }

        /** A tela voltou para a frente: a cadente vem de novo aos 2 s e o boneco aos 5 s (o relógio andou enquanto ela estava atrás). */
        public void voltou(long agoraMs) {
            comecoDaCadente = -1;
            comecoDoBoneco = -1;
            if (inicio >= 0) {
                proximaCadente = agoraMs + CADENTE_PRIMEIRA;
                proximoBoneco = agoraMs + BONECO_PRIMEIRO;
            }
        }

        /**
         * O boneco que passa pelo céu: a camada da frente do ícone em camadas do Among Us instalado (o próprio boneco do jogo, lido do
         * Android, nada vem no app). Ícone sem camadas ou sem como copiar: nenhum boneco. Chamado quando a tela pinta, não a cada quadro.
         */
        public void boneco(@Nullable Drawable iconeDoJogo) {
            Drawable novo = null;
            if (Build.VERSION.SDK_INT >= 26 && iconeDoJogo instanceof AdaptiveIconDrawable) {
                Drawable frente = ((AdaptiveIconDrawable) iconeDoJogo).getForeground();
                Drawable.ConstantState molde = frente == null ? null : frente.getConstantState();
                // uma cópia: a camada original é a mesma que o botão JOGAR desenha, e aqui ela muda de tamanho e de luz
                if (molde != null) novo = molde.newDrawable().mutate();
            }
            if (novo != null) {
                // as camadas têm 108 e o boneco fica nos 72 do meio: o lado do boneco é BONECO_LADO
                int meio = Math.round(BONECO_LADO * dp * 1.5f / 2);
                novo.setBounds(-meio, -meio, meio, meio);
                novo.setAlpha(205);
            }
            boneco = novo;
            if (novo == null) comecoDoBoneco = -1;
        }

        public boolean bonecoNoAr() { return comecoDoBoneco >= 0 && boneco != null; }

        public boolean temBoneco() { return boneco != null; }

        /** O desenho parado da folha 1 (bateria em economia ou animações desligadas no Android). */
        public void parado() {
            vivo = false;
            comecoDaCadente = -1;
            comecoDoBoneco = -1;
        }

        public boolean andando() { return vivo; }

        public boolean cadenteNoAr() { return comecoDaCadente >= 0; }

        /** Para os testes e o vídeo de prova: quando cai a próxima. */
        public long proximaCadente() { return proximaCadente; }

        private long intervalo() { return CADENTE_MIN + sorte.nextInt(CADENTE_MAX - CADENTE_MIN + 1); }

        @Override public void draw(@NonNull Canvas c) {
            if (miolo.isEmpty()) return;
            caixa(c, fora, 9, 0xFF121212);
            caixa(c, miolo, 6.5f, 0xFF05070A);
            c.save();
            c.clipPath(recorte);
            if (reflexo != null) {
                p.setColor(0xFF000000);
                p.setShader(reflexo);
                c.drawRect(miolo, p);
                p.setShader(null);
            }
            if (vivo) {
                estrelas(c);
                bonecoNoCeu(c);
                cadente(c);
            } else {
                for (int i = 0; i < ESTRELAS.length; i++) {
                    p.setColor(CORES[i]);
                    c.drawCircle(miolo.left + miolo.width() * ESTRELAS[i][0], miolo.top + miolo.height() * ESTRELAS[i][1], ESTRELAS[i][2] * dp, p);
                }
            }
            c.restore();
        }

        private void estrelas(Canvas c) {
            float t = (agora - inicio) / 1000f, larguraDp = miolo.width() / dp;
            for (int i = 0; i < total; i++) {
                float r = raio[i] * dp;
                // anda a largura do vidro mais o tamanho dela: sai inteira por um lado e entra inteira pelo outro
                float f = x[i] - velocidade[i] * t / (larguraDp + 2 * raio[i]);
                f -= (float) Math.floor(f);
                float px = miolo.left - r + f * (miolo.width() + 2 * r);
                float py = miolo.top + y[i] * miolo.height();
                int a = luz[i];
                if (pisca[i]) a = (int) (a * (.7f + .3f * (float) Math.sin(fase[i] + t * (float) (Math.PI * 2) / periodo[i])));
                p.setColor((a << 24) | cor[i]);
                c.drawCircle(px, py, r, p);
            }
        }

        private void bonecoNoCeu(Canvas c) {
            if (!bonecoNoAr()) return;
            float k = (agora - comecoDoBoneco) / (float) BONECO_DURA;
            if (k < 0 || k >= 1) return;
            float meio = BONECO_LADO * dp;   // entra e sai inteiro, de fora do vidro
            float ida = miolo.left - meio + k * (miolo.width() + 2 * meio);
            float x = bonParaDireita ? ida : miolo.right - (ida - miolo.left);
            // sobe e desce um pouco, devagar, como quem flutua
            float y = miolo.top + miolo.height() * bonY + 6 * dp * (float) Math.sin(k * Math.PI * 2);
            c.save();
            c.translate(x, y);
            c.rotate(bonGiro0 + (bonParaDireita ? 1 : -1) * BONECO_GIRO * (agora - comecoDoBoneco) / 1000f);
            boneco.draw(c);
            c.restore();
        }

        private void cadente(Canvas c) {
            if (comecoDaCadente < 0) return;
            float k = (agora - comecoDaCadente) / (float) CADENTE_DURA;
            if (k < 0 || k >= 1) return;
            float anda = miolo.width() * CADENTE_ANDA;
            float hx = miolo.left + cadX * miolo.width() + CAD_DX * anda * k;
            float hy = miolo.top + cadY * miolo.height() + CAD_DY * anda * k;
            // acende rápido e apaga devagar
            float forca = k < .15f ? k / .15f : k > .6f ? (1 - k) / .4f : 1;
            float rastro = RASTRO * dp * Math.min(1, k * 3);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int j = 0; j < PEDACOS_DO_RASTRO; j++) {
                float a0 = j / (float) PEDACOS_DO_RASTRO, a1 = (j + 1) / (float) PEDACOS_DO_RASTRO;
                p.setStrokeWidth((2.6f - 2f * a0) * dp);
                p.setColor(((int) (220 * forca * (1 - a0)) << 24) | 0xFFFFFF);
                c.drawLine(hx - CAD_DX * rastro * a0, hy - CAD_DY * rastro * a0, hx - CAD_DX * rastro * a1, hy - CAD_DY * rastro * a1, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setColor(((int) (255 * forca) << 24) | 0xFFFFFF);
            c.drawCircle(hx, hy, 2f * dp, p);
        }
    }

    /**
     * (22/12, 40208) O brilho que passa no botão JOGAR a cada 6 s, só com tudo pronto para jogar: uma faixa de luz no ângulo das listras
     * do botão, por cima dele (fica no foreground, junto do toque). Quem dá o passo é a {@link TelaInicial}. Nada criado a cada quadro.
     */
    public static final class Brilho extends Desenho {
        public static final int DURA = 900;
        /** O ângulo das listras do botão (118 graus): a cada dp para baixo, a faixa anda isto para a esquerda. */
        private static final float INCLINA = .53f;
        private final RectF miolo = new RectF();
        private final Path recorte = new Path();
        private LinearGradient luz;
        private float largura;
        private long comeco = -1, agora;

        public Brilho(Context c) { super(c); }

        @Override protected void onBoundsChange(@NonNull Rect b) {
            miolo.set(b);
            miolo.bottom -= Botao.SOMBRA * dp;
            miolo.inset(3 * dp, 3 * dp);
            recorte.reset();
            if (miolo.isEmpty()) return;
            recorte.addRoundRect(miolo, 6 * dp, 6 * dp, Path.Direction.CW);
            largura = 30 * dp;
            luz = new LinearGradient(0, 0, largura, 0, new int[] { 0x00FFFFFF, 0x73FFFFFF, 0x00FFFFFF }, null, Shader.TileMode.CLAMP);
        }

        public void comecar(long agoraMs) {
            comeco = agoraMs;
            agora = agoraMs;
        }

        /** @return se ainda está passando */
        public boolean tempo(long agoraMs) {
            agora = agoraMs;
            if (comeco >= 0 && agoraMs - comeco >= DURA) comeco = -1;
            return comeco >= 0;
        }

        public boolean correndo() { return comeco >= 0; }

        public void apagar() { comeco = -1; }

        @Override public void draw(@NonNull Canvas c) {
            if (comeco < 0 || luz == null || miolo.isEmpty()) return;
            float k = (agora - comeco) / (float) DURA;
            if (k < 0 || k >= 1) return;
            float h = miolo.height();
            float x = miolo.left - largura + k * (miolo.width() + largura + INCLINA * h);
            c.save();
            c.clipPath(recorte);
            c.translate(x, miolo.top);
            c.skew(-INCLINA, 0);
            p.setColor(0xFF000000);
            p.setShader(luz);
            c.drawRect(0, 0, largura, h, p);
            p.setShader(null);
            c.restore();
        }
    }

    /** O pé com o botão grande: fundo escuro e uma linha em cima. */
    public static final class Pe extends Desenho {
        public Pe(Context c) { super(c); }

        Pe(float dp) { super(dp); }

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
