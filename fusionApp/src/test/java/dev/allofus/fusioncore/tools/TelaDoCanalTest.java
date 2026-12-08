package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.R;
import dev.allofus.fusioncore.SelectorActivity;

/**
 * (06/12/2026) A pessoa troca de canal na aba Mods: o bloco diz onde ela está, o botão pede confirmação explicando o que muda, e depois
 * de confirmar o bloco mostra o Beta (e o caminho de volta). Fotos em fusionApp/build/telas/canal-*.png.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-port-xhdpi",
        shadows = {ContaVisualDeTeste.FilaSemRede.class, ContaVisualDeTeste.TwitchSemRede.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TelaDoCanalTest {
    private static final File TELAS = new File("build/telas");
    private Context ctx;

    @Before
    public void preparar() {
        ctx = ApplicationProvider.getApplicationContext();
        org.junit.Assume.assumeTrue("só no APK do site do pacote principal (sabor site)", "app".equals(ModsRemotos.CAMPO_APP));   // (06/12, sabores)
        TELAS.mkdirs();
        ModsRemotos.semRedeParaTeste = true;
        // (08/12) o APK do site (BETA) começa no beta; esta tela é provada a partir do Estável, como quem voltou para ele
        CanalDoApp.trocar(ctx, CanalDoApp.ESTAVEL);
        Atalho.marcarOferecido(ctx);
        Guia.marcarVisto(ctx);
    }

    @After
    public void limpar() {
        ModsRemotos.semRedeParaTeste = false;
        ContaVisualDeTeste.limpar();
    }

    @Test
    public void entrarNoBeta_comConfirmacao_eVoltar() {
        Activity tela = Robolectric.buildActivity(SelectorActivity.class).setup().get();
        esperar(600);
        tela.findViewById(R.id.nav_mods).performClick();
        esperar(100);

        View bloco = tela.findViewById(R.id.mods_canal_bloco);
        assertEquals(View.VISIBLE, bloco.getVisibility());
        assertEquals(ctx.getString(R.string.canal_estavel_texto), texto(tela, R.id.mods_canal_texto));
        assertEquals(ctx.getString(R.string.canal_ir_beta), texto(tela, R.id.mods_canal_botao));
        rolarAte(tela, bloco);
        foto(tela.getWindow().getDecorView(), "canal-1-estavel");

        // tocar só pergunta: nada muda antes de confirmar
        tela.findViewById(R.id.mods_canal_botao).performClick();
        esperar(100);
        AlertDialog pergunta = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(pergunta);
        assertEquals(CanalDoApp.ESTAVEL, CanalDoApp.atual(ctx));
        foto(pergunta.getWindow().getDecorView(), "canal-2-confirmar-beta");
        Button entrar = pergunta.getButton(DialogInterface.BUTTON_POSITIVE);
        assertEquals(ctx.getString(R.string.canal_ir_beta), entrar.getText().toString());
        entrar.performClick();
        esperar(100);

        assertTrue(CanalDoApp.beta(ctx));
        assertEquals(ctx.getString(R.string.canal_beta_texto), texto(tela, R.id.mods_canal_texto));
        assertEquals(ctx.getString(R.string.canal_voltar), texto(tela, R.id.mods_canal_botao));
        rolarAte(tela, bloco);
        foto(tela.getWindow().getDecorView(), "canal-3-beta");

        // e volta
        tela.findViewById(R.id.mods_canal_botao).performClick();
        esperar(100);
        AlertDialog volta = (AlertDialog) ShadowDialog.getLatestDialog();
        foto(volta.getWindow().getDecorView(), "canal-4-confirmar-volta");
        volta.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        esperar(100);
        assertEquals(CanalDoApp.ESTAVEL, CanalDoApp.atual(ctx));
        assertEquals(ctx.getString(R.string.canal_estavel_texto), texto(tela, R.id.mods_canal_texto));
    }

    // ---------- ajudantes (os mesmos do TelasFotoTest) ----------

    private static void rolarAte(Activity tela, View alvo) {
        View v = alvo;
        while (v.getParent() instanceof View && !(v instanceof ScrollView)) v = (View) v.getParent();
        if (v instanceof ScrollView) {
            int y = 0;
            for (View p = alvo; p != v; p = (View) p.getParent()) y += p.getTop();
            ((ScrollView) v).scrollTo(0, Math.max(0, y - 200));
        }
        esperar(50);
    }

    private static String texto(Activity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    private static void esperar(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    private static void foto(View raiz, String nome) {
        try {
            if (raiz.getWidth() == 0 || raiz.getHeight() == 0) {
                int largura = raiz.getResources().getDisplayMetrics().widthPixels;
                raiz.measure(View.MeasureSpec.makeMeasureSpec(largura, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                raiz.layout(0, 0, raiz.getMeasuredWidth(), raiz.getMeasuredHeight());
            }
            Bitmap b = Bitmap.createBitmap(raiz.getWidth(), raiz.getHeight(), Bitmap.Config.ARGB_8888);
            raiz.draw(new Canvas(b));
            try (FileOutputStream out = new FileOutputStream(new File(TELAS, nome + ".png"))) {
                assertTrue("não gravou a tela " + nome, b.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
            b.recycle();
        } catch (Exception e) {
            throw new AssertionError("foto " + nome, e);
        }
    }
}
