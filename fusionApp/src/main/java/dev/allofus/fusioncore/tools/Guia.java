package dev.allofus.fusioncore.tools;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.google.android.material.button.MaterialButton;

import java.util.List;

import dev.allofus.fusioncore.R;

/**
 * CriCri Mods: first-run guide. Dims the screen, leaves a rounded window over one part of the home screen at a
 * time and explains it in a small panel ("1 de 2", title, one line, Pular / Próximo). While it is up,
 * touches don't reach the screen below (nobody launches the game by accident in the middle of it).
 *
 * (11/11, ele: "menos texto, menos complexidade") The home screen passes two steps now (the account is optional; JOGAR),
 * not four. The panel's own button is neutral: the only orange under the guide is the window's outline and JOGAR, the
 * button the guide is pointing at. On the last step "Pular" goes away (it would do the same as "Entendi").
 */
public final class Guia {
    private static final String PREFS = "cricri_guia";
    // (0.3.7) v2: the guide became "Como jogar comigo" (Google, Twitch, fila); who saw the old one sees this one once
    private static final String VISTO = "visto_v2";

    public static final class Passo {
        final View alvo;
        final int titulo;
        final int texto;
        boolean feito;
        View cabecalho;

        public Passo(View alvo, int titulo, int texto) {
            this.alvo = alvo;
            this.titulo = titulo;
            this.texto = texto;
        }

        /** The step is already done (logged in, Twitch linked): the panel says "Feito" beside the counter. */
        public Passo feito(boolean feito) {
            this.feito = feito;
            return this;
        }

        /** The section title right above the block also goes inside the window, so the panel never hides what the step is about. */
        public Passo comCabecalho(View cabecalho) {
            this.cabecalho = cabecalho;
            return this;
        }
    }

    private Guia() {}

    public static boolean jaVisto(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(VISTO, false);
    }

    public static void marcarVisto(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(VISTO, true).apply();
    }

    /** Shows the guide over the activity; when it ends (finished or skipped) it is marked as seen. */
    public static void mostrar(Activity activity, List<Passo> passos) { mostrar(activity, passos, 0); }

    /** The same, starting at {@code passo}. */
    public static void mostrar(Activity activity, List<Passo> passos, int passo) {
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        if (decor.findViewWithTag(GuiaView.TAG) != null || passos.isEmpty()) return;
        GuiaView view = new GuiaView(activity, passos, () -> marcarVisto(activity));
        view.setTag(GuiaView.TAG);
        decor.addView(view, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        view.irPara(Math.max(0, Math.min(passo, passos.size() - 1)));
    }

    /** (22/12) The phone turned and the first screen was laid out again: the guide pointing at the old parts leaves, without counting as
     *  seen. Returns the step it was at, to show it again there; -1 when there was no guide. */
    public static int tirar(Activity activity) {
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        GuiaView view = decor.findViewWithTag(GuiaView.TAG);
        if (view == null) return -1;
        if (view.voltar != null) view.voltar.remove();
        decor.removeView(view);
        return view.atual;
    }

    /** True while the guide is on screen (tests use it). */
    public static boolean aberto(Activity activity) {
        return ((ViewGroup) activity.getWindow().getDecorView()).findViewWithTag(GuiaView.TAG) != null;
    }

    @SuppressLint("ViewConstructor")
    static final class GuiaView extends FrameLayout {
        /** As cores da tela inicial nova: o amarelo do "falta" e o texto claro embaixo do botão grande. */
        private static final int AMARELO = 0xFFF7C71F, CLARO = 0xFFCFE0DD;

        static final String TAG = "cricri_guia";

        private final List<Passo> passos;
        private final Runnable aoTerminar;
        private final Paint escuro = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borda = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path furo = new Path();
        private final RectF janela = new RectF();
        private final LinearLayout painel;
        private final TextView contador, titulo, texto;
        private final MaterialButton proximo;
        private final MaterialButton pular;
        private int atual;

        GuiaView(Activity activity, List<Passo> passos, Runnable aoTerminar) {
            super(activity);
            this.passos = passos;
            this.aoTerminar = aoTerminar;
            setWillNotDraw(false);
            setClickable(true);
            setFocusable(true);
            escuro.setColor(Color.argb(200, 6, 4, 8));
            borda.setStyle(Paint.Style.STROKE);
            borda.setStrokeWidth(dp(2));
            // (22/12, 40208) as cores e a letra da tela inicial nova: o amarelo do "falta", a caixa escura de contorno preto e a Barlow
            borda.setColor(AMARELO);

            painel = new LinearLayout(activity);
            painel.setOrientation(LinearLayout.VERTICAL);
            int p = dp(18);
            painel.setPadding(p, dp(16), p, dp(10));
            painel.setBackground(new dev.allofus.fusioncore.inicio.DesenhoDoMenu.Caixa(activity, 0xFF292929, 0xFF121212, 2.5f, 9, 0xFF0C0C0C, 3, 0, 0));
            painel.setElevation(0);

            contador = textoComo(activity, 14, R.font.barlow_bold);
            contador.setTextColor(CLARO);
            titulo = textoComo(activity, 21, R.font.barlow_black);
            titulo.setPadding(0, dp(4), 0, 0);
            texto = textoComo(activity, 16, R.font.barlow_semibold);
            texto.setPadding(0, dp(6), 0, dp(10));
            texto.setLineSpacing(0, 1.15f);
            painel.addView(contador);
            painel.addView(titulo);
            painel.addView(texto);

            LinearLayout botoes = new LinearLayout(activity);
            botoes.setOrientation(LinearLayout.HORIZONTAL);
            botoes.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            // a quiet text button next to the filled "Próximo"
            pular = new MaterialButton(activity);
            pular.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.TRANSPARENT));
            pular.setBackground(null);
            pular.setTextColor(0xFF93F4E2);
            pular.setTypeface(ResourcesCompat.getFont(activity, R.font.barlow_bold));
            pular.setElevation(0);
            pular.setStateListAnimator(null);
            pular.setText(R.string.guia_pular);
            pular.setOnClickListener(v -> terminar());
            // o azul-petróleo dos botões do app: a cor viva é só do JOGAR
            proximo = new MaterialButton(activity);
            proximo.setTextColor(0xFFF4FFFD);
            proximo.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(activity, R.color.cricri_teal)));
            proximo.setBackgroundResource(R.drawable.peca_botao_teal);
            proximo.setTypeface(ResourcesCompat.getFont(activity, R.font.barlow_black));
            proximo.setRippleColor(android.content.res.ColorStateList.valueOf(Color.argb(40, 0, 0, 0)));
            proximo.setOnClickListener(v -> {
                if (atual + 1 < passos.size()) irPara(atual + 1); else terminar();
            });
            botoes.addView(pular);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(dp(8));
            botoes.addView(proximo, lp);
            painel.addView(botoes);

            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = plp.rightMargin = dp(16);
            addView(painel, plp);
            // the screen reader says each step when it changes
            painel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

            // (11/11) "Voltar" closes the guide, not the app: it used to leave the app with the guide up, and the guide came
            // back on the next opening. Through the dispatcher: with the predictive back of Android 13+ no key event comes.
            if (activity instanceof androidx.activity.ComponentActivity) {
                voltar = new androidx.activity.OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        terminar();
                    }
                };
                ((androidx.activity.ComponentActivity) activity).getOnBackPressedDispatcher().addCallback(voltar);
            }
        }

        private androidx.activity.OnBackPressedCallback voltar;

        private TextView textoComo(Context c, int sp, int letra) {
            TextView t = new TextView(c);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
            t.setTextColor(0xFFF5F7FF);
            t.setTypeface(ResourcesCompat.getFont(c, letra));
            return t;
        }

        private int dp(float v) {
            return Math.round(v * getResources().getDisplayMetrics().density);
        }

        void irPara(int indice) {
            atual = indice;
            Passo passo = passos.get(indice);
            String quanto = getContext().getString(R.string.guia_contador_format, indice + 1, passos.size());
            contador.setText(passo.feito ? getContext().getString(R.string.guia_contador_feito_format, quanto,
                    getContext().getString(R.string.guia_feito)) : quanto);
            contador.setTextColor(passo.feito ? ContextCompat.getColor(getContext(), R.color.cricri_ok) : CLARO);
            titulo.setText(passo.titulo);
            texto.setText(passo.texto);
            boolean ultimo = indice + 1 >= passos.size();
            proximo.setText(ultimo ? R.string.guia_entendi : R.string.guia_proximo);
            pular.setVisibility(ultimo ? View.GONE : View.VISIBLE);
            // one step only: "1 de 1" says nothing
            contador.setVisibility(passos.size() > 1 || passo.feito ? View.VISIBLE : View.GONE);
            // bring the highlighted part on screen (it may be below the fold), then measure where it ended up
            if (passo.cabecalho != null) {
                passo.cabecalho.requestRectangleOnScreen(new Rect(0, 0, passo.cabecalho.getWidth(), passo.cabecalho.getHeight()), true);
            }
            Rect r = new Rect(0, 0, passo.alvo.getWidth(), passo.alvo.getHeight());
            passo.alvo.requestRectangleOnScreen(r, true);
            post(this::posicionar);
            postDelayed(this::posicionar, 250);
        }

        private void posicionar() {
            Passo passo = passos.get(atual);
            View alvo = passo.alvo;
            int[] eu = new int[2], ele = new int[2];
            getLocationOnScreen(eu);
            alvo.getLocationOnScreen(ele);
            float folga = dp(8);
            janela.set(ele[0] - eu[0] - folga, ele[1] - eu[1] - folga,
                    ele[0] - eu[0] + alvo.getWidth() + folga, ele[1] - eu[1] + alvo.getHeight() + folga);
            if (passo.cabecalho != null && passo.cabecalho.isShown()) {
                passo.cabecalho.getLocationOnScreen(ele);
                janela.union(ele[0] - eu[0] - folga, ele[1] - eu[1] - folga,
                        ele[0] - eu[0] + passo.cabecalho.getWidth() + folga, ele[1] - eu[1] + passo.cabecalho.getHeight() + folga);
            }
            furo.reset();
            furo.setFillType(Path.FillType.EVEN_ODD);
            furo.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
            furo.addRoundRect(janela, dp(16), dp(16), Path.Direction.CW);

            // the panel goes below the window when it fits, otherwise above
            painel.measure(MeasureSpec.makeMeasureSpec(getWidth() - dp(32), MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
            int altura = painel.getMeasuredHeight();
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) painel.getLayoutParams();
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.leftMargin = lp.rightMargin = dp(16);
            float abaixo = janela.bottom + dp(14), acima = janela.top - dp(14) - altura;
            boolean naEsquerda = janela.left > getWidth() - janela.right;
            int doLado = Math.round(naEsquerda ? janela.left : getWidth() - janela.right) - dp(30);
            if (abaixo + altura < getHeight() - dp(24)) {
                lp.topMargin = Math.round(abaixo);
            } else if (acima >= dp(24) || doLado < dp(220)) {
                lp.topMargin = Math.max(dp(24), Math.round(acima));
            } else {
                // (22/12) the phone lying down: there is no room above or below, the panel goes beside the window
                painel.measure(MeasureSpec.makeMeasureSpec(doLado, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
                lp.width = doLado;
                lp.leftMargin = naEsquerda ? dp(16) : Math.round(janela.right) + dp(14);
                lp.rightMargin = 0;
                lp.topMargin = Math.max(dp(12), Math.min(getHeight() - painel.getMeasuredHeight() - dp(12),
                        Math.round(janela.centerY() - painel.getMeasuredHeight() / 2f)));
            }
            painel.setLayoutParams(lp);
            invalidate();
        }

        private void terminar() {
            if (voltar != null) voltar.remove();
            aoTerminar.run();
            ViewGroup pai = (ViewGroup) getParent();
            if (pai != null) pai.removeView(this);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawPath(furo, escuro);
            canvas.drawRoundRect(janela, dp(16), dp(16), borda);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return true;   // nothing below reacts while the guide is up
        }
    }
}
