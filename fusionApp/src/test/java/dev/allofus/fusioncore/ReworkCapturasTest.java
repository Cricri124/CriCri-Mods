package dev.allofus.fusioncore;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPackageManager;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;
import dev.allofus.fusioncore.tools.Atalho;
import dev.allofus.fusioncore.tools.Guia;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio.Estado;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio.Resultado;
import static org.junit.Assert.*;

/** Capturas reais do layout Android. Os dados de nível são fixtures locais, sem consulta ao servidor. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ReworkCapturasTest {
    @Before public void preparar() {
        Context c = ApplicationProvider.getApplicationContext();
        Guia.marcarVisto(c);
        Atalho.marcarOferecido(c);
        c.getSharedPreferences("cricri_mods_remotos", Context.MODE_PRIVATE).edit()
                .putLong("ultima_verificacao", System.currentTimeMillis()).commit();
        PackageInfo jogo = new PackageInfo();
        jogo.packageName = "com.innersloth.spacemafia";
        jogo.versionName = "2026.11.3";
        jogo.applicationInfo = new ApplicationInfo();
        jogo.applicationInfo.packageName = jogo.packageName;
        jogo.applicationInfo.sourceDir = "/nao/existe.apk";
        // Evita as sobrecargas de Shadows.shadowOf que exigem APIs ausentes no SDK de compilação.
        ((ShadowPackageManager) Shadow.extract(c.getPackageManager())).installPackage(jogo);
    }

    @Test public void telasEm360dp() throws Exception { capturar("360dp"); }

    @Test @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    public void telasEm320dp() throws Exception { capturar("320dp"); }

    @Test @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    public void telasEm320dpComFonteGrande() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        capturar("320dp-fonte-150");
    }

    private void capturar(String tamanho) throws Exception {
        try (ActivityController<SelectorActivity> app = Robolectric.buildActivity(SelectorActivity.class).setup()) {
            SelectorActivity a = app.get();
            esperar();
            pagina(a, "inicio-" + tamanho);
            tutorial(a, tamanho);
            ligando(a, tamanho);
            a.findViewById(R.id.nav_conta).performClick();
            esperar();
            pagina(a, "conta-" + tamanho);
            a.findViewById(R.id.conta_entrar).performClick();
            esperar();
            android.app.Dialog dialogo = ShadowDialog.getLatestDialog();
            assertNotNull(dialogo);
            foto(dialogo.getWindow().getDecorView(), "dialogo-login-" + tamanho);
            legivel(dialogo.getWindow().getDecorView());
            dialogo.dismiss();
            a.findViewById(R.id.inicio_op_live).performClick();
            esperar();
            dialogo = ShadowDialog.getLatestDialog();
            foto(dialogo.getWindow().getDecorView(), "dialogo-live-" + tamanho);
            legivel(dialogo.getWindow().getDecorView());
            dialogo.dismiss();
            a.findViewById(R.id.nav_mods).performClick();
            esperarFotos(a.findViewById(R.id.mods_list));
            pagina(a, "mods-" + tamanho);
            LinearLayout lista = a.findViewById(R.id.mods_list);
            lista.getChildAt(0).performClick();
            esperarFotos(a.ultimaFolha.getWindow().getDecorView());
            View folha = a.ultimaFolha.getWindow().getDecorView();
            foto(folha, "folha-mod-" + tamanho);
            androidx.core.widget.NestedScrollView rolagem = (androidx.core.widget.NestedScrollView)
                    a.ultimaFolha.findViewById(R.id.sheet_nome).getParent().getParent().getParent().getParent();
            foto(rolagem.getChildAt(0), "folha-mod-conteudo-" + tamanho);
            legivel(folha);
            a.ultimaFolha.dismiss();
            ((TextView)a.findViewById(R.id.mods_busca)).setText("sem resultado 123");
            esperar();
            foto(a.getWindow().getDecorView(), "mods-vazio-" + tamanho);
            assertEquals(a.getString(R.string.mods_sem_resultado),
                    ((TextView)a.findViewById(R.id.mods_resultado)).getText().toString());
        }
        capturarNivel(tamanho);
    }

    private void capturarNivel(String tamanho) throws Exception {
        // Não passa por onResume: os dois resultados entram no ViewModel sem rede ou conta real.
        try (ActivityController<NivelContaActivity> app = Robolectric.buildActivity(NivelContaActivity.class).create().start()) {
            NivelContaActivity a = app.get();
            NivelContaActivity.Modelo modelo = new ViewModelProvider(a,
                    new ViewModelProvider.AndroidViewModelFactory(a.getApplication())).get(NivelContaActivity.Modelo.class);
            modelo.conta.setValue(new Resultado(Estado.PRONTO,
                    "{\"nick\":\"Conta de teste\",\"nivel\":4,\"xp\":1250,\"xpDoNivel\":1000,\"xpDoProximo\":1500,"
                    + "\"ranking\":{\"deSempre\":9,\"daSemana\":3},\"numeros\":{\"partidas\":20,\"vitorias\":8,\"taxa\":\"40%\"},"
                    + "\"raros\":null,\"sorteio\":null,\"nomeNoRanking\":true}"));
            modelo.fila.setValue(new Resultado(Estado.INDISPONIVEL, null));
            View raiz = a.findViewById(R.id.nivel_root);
            medir(raiz);
            foto(raiz, "nivel-conta-" + tamanho);
            ScrollView scroll = (ScrollView)((ViewGroup)raiz).getChildAt(1);
            foto(scroll.getChildAt(0), "nivel-conta-conteudo-" + tamanho);
            legivel(raiz);
            assertEquals(View.VISIBLE, a.findViewById(R.id.nivel_dados).getVisibility());
            modelo.conta.setValue(new Resultado(Estado.PRONTO, "{\"nick\":\"Conta de teste\",\"nivel\":4}"));
            medir(raiz);
            foto(raiz, "nivel-dados-ausentes-" + tamanho);
            assertEquals(View.GONE, a.findViewById(R.id.nivel_progresso).getVisibility());
            modelo.conta.setValue(new Resultado(Estado.SEM_CONTA, null));
            modelo.fila.setValue(new Resultado(Estado.SEM_CONTA, null));
            medir(raiz);
            foto(raiz, "nivel-sem-conta-" + tamanho);
            legivel(raiz);
        }
    }

    /** O tutorial (o "?" da primeira tela): cada passo com a janela sobre o bloco de verdade e o painel inteiro na tela, sem cobrir o bloco. */
    private static void tutorial(SelectorActivity a, String tamanho) throws Exception {
        a.findViewById(R.id.inicio_ajuda).performClick();
        int[] alvos = {R.id.inicio_jogar, R.id.inicio_conta, R.id.inicio_janela};
        for (int i = 0; i < alvos.length; i++) {
            ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS);
            assertTrue(Guia.aberto(a));
            View decor = a.getWindow().getDecorView();
            foto(decor, "tutorial-" + (i + 1) + "-" + tamanho);
            ViewGroup guia = decor.findViewWithTag("cricri_guia");
            legivel(guia);
            View painel = guia.getChildAt(0);
            assertTrue("painel do tutorial sai da tela", painel.getTop() >= 0 && painel.getBottom() <= guia.getHeight());
            View alvo = a.findViewById(alvos[i]);
            // janela alta demais (celular pequeno com letra grande): a ajuda aponta para o título dela
            if (i == 2 && alvo.getHeight() > a.findViewById(R.id.painel_inicio).getHeight() * 0.45f) alvo = a.findViewById(R.id.inicio_titulo);
            int[] doAlvo = new int[2], doPainel = new int[2];
            alvo.getLocationOnScreen(doAlvo);
            painel.getLocationOnScreen(doPainel);
            assertTrue("o bloco apontado tem tamanho", alvo.getHeight() > 0);
            assertTrue("o bloco apontado está na tela", doAlvo[1] >= 0 && doAlvo[1] + alvo.getHeight() <= decor.getHeight());
            assertTrue("o painel cobre o bloco apontado",
                    doPainel[1] >= doAlvo[1] + alvo.getHeight() || doPainel[1] + painel.getHeight() <= doAlvo[1]);
            android.widget.Button botao = (android.widget.Button)((ViewGroup)((ViewGroup)painel).getChildAt(3)).getChildAt(1);
            assertEquals(a.getString(i < alvos.length - 1 ? R.string.guia_proximo : R.string.guia_entendi), botao.getText().toString());
            botao.performClick();
        }
        esperar();
        assertFalse(Guia.aberto(a));
    }

    /** A tela "Ligando sua conta…" e o fim "Conta ligada", sem rede: as duas faces entram direto, como o ConectarBr as chama. */
    private static void ligando(SelectorActivity a, String tamanho) throws Exception {
        a.mostrarLigando();
        esperar();
        assertNotNull(a.telaLigando);
        assertSame(a.getWindow().getDecorView(), a.telaLigando.getParent());
        assertEquals(a.getWindow().getDecorView().getHeight(), a.telaLigando.getHeight());
        assertEquals(a.getString(R.string.ligando_titulo), ((TextView)a.telaLigando.findViewById(R.id.ligando_titulo)).getText().toString());
        assertEquals(View.VISIBLE, a.telaLigando.findViewById(R.id.ligando_progresso).getVisibility());
        foto(a.getWindow().getDecorView(), "ligando-" + tamanho);
        legivel(a.telaLigando);
        // Voltar cancela a espera e fecha só esta tela
        a.getOnBackPressedDispatcher().onBackPressed();
        assertNull(a.telaLigando);
        assertFalse(a.isFinishing());
        a.mostrarLigando();
        a.ligandoPronto();
        esperar();
        assertEquals(a.getString(R.string.ligando_pronto), ((TextView)a.telaLigando.findViewById(R.id.ligando_titulo)).getText().toString());
        assertEquals(View.GONE, a.telaLigando.findViewById(R.id.ligando_progresso).getVisibility());
        foto(a.getWindow().getDecorView(), "ligando-pronto-" + tamanho);
        legivel(a.telaLigando);
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);
        assertNull("a tela de Conta ligada fecha sozinha", a.telaLigando);
    }

    private static void pagina(SelectorActivity a, String nome) throws Exception {
        foto(a.getWindow().getDecorView(), nome);
        if (a.findViewById(R.id.painel_inicio).getVisibility() == View.VISIBLE) {   // a primeira tela não tem barra: ver TelaInicialTest
            foto(a.findViewById(R.id.inicio_conteudo), nome + "-conteudo");
            return;
        }
        ScrollView scroll = a.findViewById(R.id.scroll);
        foto(scroll.getChildAt(0), nome + "-conteudo");
        legivel(a.getWindow().getDecorView());
        View barra = a.findViewById(R.id.barra_jogar);
        assertTrue("conteúdo invade a barra JOGAR", scroll.getBottom() <= barra.getTop());
    }

    private static void medir(View raiz) {
        android.util.DisplayMetrics m = raiz.getResources().getDisplayMetrics();
        raiz.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(m.heightPixels, View.MeasureSpec.EXACTLY));
        raiz.layout(0, 0, raiz.getMeasuredWidth(), raiz.getMeasuredHeight());
    }

    private static void esperar() { ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS); }

    private static void esperarFotos(View raiz) throws Exception {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        do { Thread.sleep(20); esperar(); } while (!fotosProntas(raiz) && System.nanoTime() < limite);
        assertTrue("foto original não terminou de carregar", fotosProntas(raiz));
    }

    private static boolean fotosProntas(View v) {
        if (v.getVisibility() != View.VISIBLE) return true;
        if (v instanceof ImageView && (v.getId() == R.id.mod_foto || v.getId() == R.id.sheet_foto))
            return ((ImageView)v).getDrawable() instanceof android.graphics.drawable.BitmapDrawable;
        if (v instanceof ViewGroup) {
            ViewGroup grupo = (ViewGroup)v;
            for (int i = 0; i < grupo.getChildCount(); i++) if (!fotosProntas(grupo.getChildAt(i))) return false;
        }
        return true;
    }

    private static void legivel(View v) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            TextView t = (TextView)v;
            android.text.Layout l = t.getLayout();
            if (t.getText().length() > 0 && l != null) {
                String nome = t.getText().toString();
                for (int i = 0; i < l.getLineCount(); i++) {
                    assertEquals("texto cortado: " + nome, 0, l.getEllipsisCount(i));
                    assertTrue("texto sai pela lateral: " + nome, l.getLineMax(i) <= l.getWidth() + 1);
                }
                // LetraDoMenu apara a linha da fonte de propósito (1,2 para 1,0): a folga dela não é texto
                float aparada = v instanceof dev.allofus.fusioncore.inicio.LetraDoMenu ? t.getTextSize() * 0.4f : 0;
                assertTrue("texto sai pela altura: " + nome,
                        l.getHeight() - aparada <= t.getHeight() - t.getCompoundPaddingTop() - t.getCompoundPaddingBottom() + 1);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup grupo = (ViewGroup)v;
            for (int i = 0; i < grupo.getChildCount(); i++) legivel(grupo.getChildAt(i));
        }
    }

    private static void foto(View raiz, String nome) throws Exception {
        assertTrue("tela sem medida: " + nome, raiz.getWidth() > 0 && raiz.getHeight() > 0);
        File destino = new File("build/telas/rework-" + nome + ".png");
        destino.getParentFile().mkdirs();
        Bitmap b = Bitmap.createBitmap(raiz.getWidth(), raiz.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        canvas.drawColor(raiz.getContext().getColor(R.color.cricri_fundo));
        raiz.draw(canvas);
        try (FileOutputStream out = new FileOutputStream(destino)) {
            assertTrue(b.compress(Bitmap.CompressFormat.PNG, 100, out));
        } finally { b.recycle(); }
    }
}
