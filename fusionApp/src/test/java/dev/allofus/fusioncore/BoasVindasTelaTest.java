package dev.allofus.fusioncore;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.*;

/**
 * (06/12/2026, Play Store) As boas-vindas como uma pessoa usaria: abre o app pela 1ª vez → aparecem as boas-vindas por cima da tela
 * inicial → Próximo, Próximo → "Seus dados" com a política e o aviso da Innersloth → Concordo → não aparece de novo. E: "Voltar" no 1º
 * passo sai sem concordar. Fotos de cada passo em fusionApp/build/telas/boas-vindas-*.png (por canal).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-port-xhdpi")
public class BoasVindasTelaTest {
    private static final File TELAS = new File("build/telas");
    private Context ctx;

    @Before
    public void limpar() {
        ctx = ApplicationProvider.getApplicationContext();
        ctx.getSharedPreferences(BoasVindasActivity.PREFS, Context.MODE_PRIVATE).edit().clear().commit();
        //noinspection ResultOfMethodCallIgnored
        TELAS.mkdirs();
    }

    @Test
    public void primeiraAberturaMostraBoasVindasPorCimaDaTelaInicial() {
        assertTrue(BoasVindasActivity.precisa(ctx));
        SelectorActivity inicio = Robolectric.buildActivity(SelectorActivity.class).create().get();
        Intent aberta = ((org.robolectric.shadows.ShadowActivity) org.robolectric.shadow.api.Shadow.extract(inicio)).getNextStartedActivity();
        assertNotNull("a tela inicial não abriu as boas-vindas", aberta);
        assertEquals(BoasVindasActivity.class.getName(), aberta.getComponent().getClassName());
    }

    @Test
    public void passaPelosTresPassosEConcordaUmaVezSo() {
        ActivityController<BoasVindasActivity> c = Robolectric.buildActivity(BoasVindasActivity.class).setup();
        BoasVindasActivity a = c.get();
        String canal = BuildConfig.CANAL;

        assertEquals(0, a.passoAtual());
        assertEquals(a.getString(R.string.bv1_titulo), texto(a, R.id.bv_titulo));
        assertEquals(View.VISIBLE, a.findViewById(R.id.bv_aviso).getVisibility());
        // o selo do canal: nenhum na loja; BETA no APK do site (08/12, CriCri Mods BETA) e no beta; TESTE no dev
        assertEquals("stable".equals(canal) ? View.GONE : View.VISIBLE, a.findViewById(R.id.bv_canal).getVisibility());
        foto(a, "boas-vindas-" + canal + "-1");

        a.findViewById(R.id.bv_proximo).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, a.passoAtual());
        assertEquals(a.getString(R.string.bv2_titulo), texto(a, R.id.bv_titulo));
        // o passo 2 diz a verdade do canal: loja = mods dentro do app; Beta/Teste = baixa do site
        String item = ((TextView) ((LinearLayout) ((LinearLayout) a.findViewById(R.id.bv_itens)).getChildAt(0)).getChildAt(1)).getText().toString();
        if ("stable".equals(canal)) assertTrue(item, item.contains("não baixa código"));
        else assertTrue(item, item.contains("site"));
        foto(a, "boas-vindas-" + canal + "-2");

        a.findViewById(R.id.bv_proximo).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(2, a.passoAtual());
        assertEquals(a.getString(R.string.bv3_titulo), texto(a, R.id.bv_titulo));
        assertEquals(View.VISIBLE, a.findViewById(R.id.bv_politica).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.bv_aviso).getVisibility());
        assertEquals(a.getString(R.string.bv_comecar), texto(a, R.id.bv_proximo));
        foto(a, "boas-vindas-" + canal + "-3");

        // "Voltar" volta um passo, sem perder nada
        a.findViewById(R.id.bv_voltar).performClick();
        assertEquals(1, a.passoAtual());
        a.findViewById(R.id.bv_proximo).performClick();
        assertEquals(2, a.passoAtual());

        assertTrue(BoasVindasActivity.precisa(ctx));
        a.findViewById(R.id.bv_proximo).performClick();
        assertTrue(a.isFinishing());
        assertFalse("concordou e mesmo assim pediria de novo", BoasVindasActivity.precisa(ctx));

        // a tela inicial não abre as boas-vindas de novo
        SelectorActivity inicio = Robolectric.buildActivity(SelectorActivity.class).create().get();
        Intent aberta = ((org.robolectric.shadows.ShadowActivity) org.robolectric.shadow.api.Shadow.extract(inicio)).getNextStartedActivity();
        assertTrue(aberta == null || !BoasVindasActivity.class.getName().equals(aberta.getComponent().getClassName()));
    }

    @Test
    public void politicaAbreDentroDoApp() {
        BoasVindasActivity a = Robolectric.buildActivity(BoasVindasActivity.class).setup().get();
        a.findViewById(R.id.bv_proximo).performClick();
        a.findViewById(R.id.bv_proximo).performClick();
        a.findViewById(R.id.bv_politica).performClick();
        ShadowLooper.idleMainLooper();
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull("a política não abriu", d);
        assertTrue(d.isShowing());
        TextView mensagem = d.findViewById(android.R.id.message);
        assertNotNull(mensagem);
        assertTrue(mensagem.getText().toString().contains("O QUE SAI DO SEU CELULAR"));
        // (21/12) a live: o que os Termos do CRICRI BR dizem está também aqui, e sem falar de dinheiro
        String politica = mensagem.getText().toString();
        for (String item : new String[]{ "Canal do YouTube pelo chat da live", "Fila da live (opcional)", "Chat da live no YouTube", "Ideias com /ia", "Anthropic", "30 dias", "14 dias", "Mandar junto o erro do app" })
            assertTrue("falta na política: " + item, politica.contains(item));
        assertFalse(politica.toLowerCase().contains("pagamento"));
    }

    /** A política promete: "Se esta política mudar, o app mostra o texto novo antes de você continuar." */
    @Test
    public void quemAceitouOTextoAnteriorVeONovoUmaVez() {
        ctx.getSharedPreferences(BoasVindasActivity.PREFS, Context.MODE_PRIVATE).edit().putInt("aceitou_versao", BoasVindasActivity.VERSAO - 1).commit();
        assertTrue(BoasVindasActivity.precisa(ctx));
        BoasVindasActivity a = Robolectric.buildActivity(BoasVindasActivity.class).setup().get();
        // uma página só, com o que mudou, a política inteira no botão e a saída sem concordar
        assertEquals(a.getString(R.string.bv5_titulo), texto(a, R.id.bv_titulo));
        assertEquals(2, ((LinearLayout) a.findViewById(R.id.bv_itens)).getChildCount());
        assertEquals(View.VISIBLE, a.findViewById(R.id.bv_politica).getVisibility());
        assertEquals("Sair", texto(a, R.id.bv_voltar));
        assertEquals(a.getString(R.string.bv_comecar), texto(a, R.id.bv_proximo));
        foto(a, "boas-vindas-" + BuildConfig.CANAL + "-mudou");
        View botao = a.findViewById(R.id.bv_proximo), barra = a.findViewById(R.id.bv_barra);
        assertTrue("o botão cabe inteiro na barra", botao.getRight() <= barra.getWidth() - barra.getPaddingRight());
        assertEquals("em uma linha só", 1, ((TextView) botao).getLineCount());
        a.findViewById(R.id.bv_proximo).performClick();
        assertTrue(a.isFinishing());
        assertFalse(BoasVindasActivity.precisa(ctx));
    }

    /** Quem nunca aceitou, ou aceitou um texto bem mais velho, vê os 3 passos. */
    @Test
    public void quemAceitouUmTextoMaisVelhoVeOsTresPassos() {
        ctx.getSharedPreferences(BoasVindasActivity.PREFS, Context.MODE_PRIVATE).edit().putInt("aceitou_versao", 2).commit();
        BoasVindasActivity a = Robolectric.buildActivity(BoasVindasActivity.class).setup().get();
        assertEquals(a.getString(R.string.bv1_titulo), texto(a, R.id.bv_titulo));
    }

    /** Sair da página "O que mudou" sem concordar fecha o app e não conta como aceito. */
    @Test
    public void sairDaPaginaDoQueMudouNaoConcorda() {
        ctx.getSharedPreferences(BoasVindasActivity.PREFS, Context.MODE_PRIVATE).edit().putInt("aceitou_versao", BoasVindasActivity.VERSAO - 1).commit();
        BoasVindasActivity a = Robolectric.buildActivity(BoasVindasActivity.class).setup().get();
        a.findViewById(R.id.bv_voltar).performClick();
        assertTrue(a.isFinishing());
        assertTrue(BoasVindasActivity.precisa(ctx));
    }

    @Test
    public void cadaPaginaTemSuaImagem() {
        BoasVindasActivity a = Robolectric.buildActivity(BoasVindasActivity.class).setup().get();
        java.util.Set<Integer> vistas = new java.util.HashSet<>();
        for (int i = 0; i < 3; i++) {
            android.widget.ImageView img = a.findViewById(R.id.bv_imagem);
            vistas.add(((org.robolectric.shadows.ShadowDrawable) org.robolectric.shadow.api.Shadow.extract(img.getDrawable())).getCreatedFromResId());
            if (i < 2) a.findViewById(R.id.bv_proximo).performClick();
        }
        assertEquals("3 páginas, 3 imagens", 3, vistas.size());
    }

    @Test
    public void voltarNoPrimeiroPassoSaiSemConcordar() {
        BoasVindasActivity a = Robolectric.buildActivity(BoasVindasActivity.class).setup().get();
        assertEquals("no 1º passo o botão sai do app", "Sair", ((TextView) a.findViewById(R.id.bv_voltar)).getText().toString());
        a.findViewById(R.id.bv_proximo).performClick();
        assertEquals("Voltar", ((TextView) a.findViewById(R.id.bv_voltar)).getText().toString());
        a.findViewById(R.id.bv_voltar).performClick();
        assertEquals("Sair", ((TextView) a.findViewById(R.id.bv_voltar)).getText().toString());
        a.findViewById(R.id.bv_voltar).performClick();
        assertTrue(a.isFinishing());
        assertTrue("saiu sem concordar: tem de mostrar de novo", BoasVindasActivity.precisa(ctx));
    }

    @Test
    public void giraATelaENaoPerdeOPasso() {
        ActivityController<BoasVindasActivity> c = Robolectric.buildActivity(BoasVindasActivity.class).setup();
        c.get().findViewById(R.id.bv_proximo).performClick();
        assertEquals(1, c.get().passoAtual());
        c.recreate();
        assertEquals(1, c.get().passoAtual());
        assertEquals(c.get().getString(R.string.bv2_titulo), texto(c.get(), R.id.bv_titulo));
    }

    private static String texto(BoasVindasActivity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    private static void foto(BoasVindasActivity a, String nome) {
        View raiz = a.findViewById(R.id.bv_raiz);
        int largura = a.getResources().getDisplayMetrics().widthPixels;
        int altura = a.getResources().getDisplayMetrics().heightPixels;
        raiz.measure(View.MeasureSpec.makeMeasureSpec(largura, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(altura, View.MeasureSpec.EXACTLY));
        raiz.layout(0, 0, largura, altura);
        Bitmap b = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888);
        raiz.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream(new File(TELAS, nome + ".png"))) {
            assertTrue(b.compress(Bitmap.CompressFormat.PNG, 100, out));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        b.recycle();
    }
}
