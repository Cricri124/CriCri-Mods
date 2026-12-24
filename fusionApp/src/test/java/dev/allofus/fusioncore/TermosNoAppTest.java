package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.tools.Conta;
import dev.allofus.fusioncore.tools.TermosBr;
import dev.allofus.fusioncore.tools.TermosBrTeste;

/**
 * (24/12) Os Termos do CRICRI BR antes do JOGAR: a idade e um botão, o texto que veio do servidor (test/resources/termos-app.json sai do teste do
 * servidor, OAppRecebeOTextoDeAgoraEAMarcaEDosBytesQueChegaram), um aceite por conta e nada guardado de menor de 13. Fotos em build/telas/termos-*.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TermosNoAppTest {
    private static final File TELAS = new File("build/telas/termos-" + BuildConfig.CANAL);
    private static final String CONTA_A = "a".repeat(64);

    private Context ctx;

    @Before
    public void preparar() throws Exception {
        ctx = ApplicationProvider.getApplicationContext();
        TELAS.mkdirs();
        TermosBrTeste.limpar(ctx);
        entrar("Jogador", "123");
    }

    // ---------- a tela ----------

    @Test
    public void aIdadeEUmBotao_oJogoRecebeOAceite() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        assertTrue(TermosBr.precisa(ctx));
        Activity tela = abrir(false);
        assertEquals("ACEITO TUDO E QUERO JOGAR", texto(tela, R.id.termos_aceitar).toUpperCase(java.util.Locale.ROOT));
        assertTrue(texto(tela, R.id.termos_texto).contains("Jogador"));
        assertEquals(3, ((ViewGroup) tela.findViewById(R.id.termos_partes)).getChildCount());
        assertEquals(TermosBr.documento(ctx).frase, texto(tela, R.id.termos_frase));
        assertFalse("o opcional não entra neste aceite", tudo(tela).toLowerCase(java.util.Locale.ROOT).contains("ranking"));
        foto(tela, "1-abriu");
        tudoNaTelaSemRolar(tela);
        nadaCortado(tela.getWindow().getDecorView());

        // sem a idade o botão mostra o que falta, e nada fica guardado
        tela.findViewById(R.id.termos_aceitar).performClick();
        esperar(400);
        assertFalse(tela.isFinishing());
        assertNull(TermosBr.aceite(ctx));

        idade(tela, "18+").performClick();
        esperar(50);
        foto(tela, "2-idade");
        long antes = System.currentTimeMillis();
        tela.findViewById(R.id.termos_aceitar).performClick();
        esperar(50);
        assertTrue(tela.isFinishing());
        Intent volta = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertEquals(SelectorActivity.class.getName(), volta.getComponent().getClassName());
        assertTrue("o jogo abre em seguida", volta.getBooleanExtra(SelectorActivity.EXTRA_JOGAR_AGORA, false));

        JSONObject jogo = new JSONObject(TermosBrTeste.paraOJogo(ctx));
        assertTrue(jogo.getString("id").matches("[0-9a-f]{32}"));
        assertEquals(TermosBr.documento(ctx).marca, jogo.getString("marca"));
        assertEquals(TermosBr.documento(ctx).versao, jogo.getString("versao"));
        assertEquals("[\"regras\",\"innersloth\",\"privacidade\"]", jogo.getJSONArray("aceitos").toString());
        assertEquals("18+", jogo.getString("idade"));
        assertTrue(jogo.getLong("em") >= antes);
        assertFalse("o login do Google não vai para o jogo", jogo.has("dono"));
        assertFalse(TermosBr.precisa(ctx));
    }

    @Test
    public void menorDe13_nadaFicaGuardado() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        Activity tela = abrir(false);
        idade(tela, "0-12").performClick();
        esperar(50);
        assertEquals(TermosBr.documento(ctx).menorTexto, texto(tela, R.id.termos_idade_aviso));
        assertEquals(View.GONE, tela.findViewById(R.id.termos_frase).getVisibility());
        assertEquals(ctx.getString(R.string.termos_jogar_sem), texto(tela, R.id.termos_aceitar));
        foto(tela, "3-menor");
        nadaCortado(tela.getWindow().getDecorView());
        tela.findViewById(R.id.termos_aceitar).performClick();
        esperar(50);
        assertTrue(tela.isFinishing());
        assertNull(TermosBr.aceite(ctx));
        assertNull(TermosBrTeste.paraOJogo(ctx));
        assertFalse("não pergunta de novo a cada JOGAR", TermosBr.precisa(ctx));
    }

    @Test
    public void oTextoCompletoAbreComOToque() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        Activity tela = abrir(false);
        ((ViewGroup) tela.findViewById(R.id.termos_partes)).getChildAt(0).performClick();
        esperar(400);
        assertNotNull(TermosActivity.ultimaFolha);
        TermosBr.Parte p = TermosBr.documento(ctx).partes.get(0);
        TextView completo = TermosActivity.ultimaFolha.findViewById(R.id.termos_folha_texto);
        assertEquals(p.titulo, ((TextView) TermosActivity.ultimaFolha.findViewById(R.id.termos_folha_titulo)).getText().toString());
        // o nome de cada parte na frase do botão também abre
        android.text.Spanned frase = (android.text.Spanned) ((TextView) tela.findViewById(R.id.termos_frase)).getText();
        android.text.style.ClickableSpan[] nomes = frase.getSpans(0, frase.length(), android.text.style.ClickableSpan.class);
        assertEquals(3, nomes.length);
        TermosActivity.ultimaFolha.dismiss();
        nomes[0].onClick(tela.findViewById(R.id.termos_frase));
        esperar(400);
        completo = TermosActivity.ultimaFolha.findViewById(R.id.termos_folha_texto);
        assertTrue(TermosActivity.ultimaFolha.isShowing());
        // o texto inteiro, sem as marcas do HTML
        String cru = p.html.replaceAll("<[^>]+>", " ").replace("&amp;", "&").replaceAll("\\s+", "");
        assertTrue(completo.getText().toString().replaceAll("[\\s\\u2022]+", "").contains(cru.substring(0, 200)));
        assertTrue(completo.getText().toString().replaceAll("[\\s\\u2022]+", "").contains(cru.substring(cru.length() - 60)));
        View folha = TermosActivity.ultimaFolha.getWindow().getDecorView();
        foto(folha, "4-texto-completo");
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-port-xhdpi")
    public void celularPequenoComLetraGrande() throws Exception {
        ctx.getResources().getConfiguration().fontScale = 1.3f;
        TermosBrTeste.receber(ctx, termos());
        Activity tela = abrir(false);
        foto(tela, "5-pequeno");
        nadaCortado(tela.getWindow().getDecorView());
        android.graphics.Rect r = new android.graphics.Rect();
        for (int id : new int[] { R.id.termos_aceitar, R.id.termos_frase, R.id.termos_outro }) {
            assertTrue(tela.findViewById(id).getGlobalVisibleRect(r));
            assertEquals("sempre na tela", tela.findViewById(id).getHeight(), r.height());
        }
    }

    // ---------- quando pergunta ----------

    @Test
    public void semOTextoDoServidorOuSemLoginNadaMuda() throws Exception {
        assertFalse("servidor de antes, ou desligado", TermosBr.precisa(ctx));
        assertFalse(TermosBr.temOQueMostrar(ctx));
        TermosBrTeste.receber(ctx, termos());
        assertTrue(TermosBr.precisa(ctx));
        Conta.sair(ctx);
        assertFalse("o convidado não joga no CRICRI BR", TermosBr.precisa(ctx));
        entrar("Jogador", "123");
        TermosBrTeste.esquecer(ctx);   // o dono desligou
        assertFalse(TermosBr.precisa(ctx));
        assertNull(TermosBrTeste.paraOJogo(ctx));
    }

    @Test
    public void umAceitePorConta() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        TermosBr.aceitar(ctx, TermosBr.documento(ctx), "16-17");
        String primeiro = new JSONObject(TermosBrTeste.paraOJogo(ctx)).getString("id");
        TermosBrTeste.usado(ctx, CONTA_A);
        assertTrue(TermosBr.aceite(ctx).usado());
        assertFalse(TermosBr.precisa(ctx));

        // o irmão entrou com o Google dele no mesmo celular
        entrar("Irmao", "456");
        assertTrue(TermosBr.precisa(ctx));
        assertNull("o jogo não recebe o aceite do outro", TermosBrTeste.paraOJogo(ctx));
        assertTrue(texto(abrir(false), R.id.termos_texto).contains("Irmao"));
        TermosBr.aceitar(ctx, TermosBr.documento(ctx), "13-15");
        assertNotEquals(primeiro, new JSONObject(TermosBrTeste.paraOJogo(ctx)).getString("id"));
    }

    @Test
    public void osTermosMudaram_perguntaDeNovo() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        TermosBr.aceitar(ctx, TermosBr.documento(ctx), "18+");
        JSONObject novo = new JSONObject(new String(termos(), StandardCharsets.UTF_8));
        String antiga = novo.getString("versao");

        // só uma vírgula diferente e o aceite ainda não entregue: o servidor não aceitaria a marca velha
        TermosBrTeste.receber(ctx, novo.put("rodape", "x").toString().getBytes(StandardCharsets.UTF_8));
        assertTrue(TermosBr.precisa(ctx));
        assertNull(TermosBrTeste.paraOJogo(ctx));
        // já entregue: a mesma versão continua valendo
        TermosBrTeste.usado(ctx, CONTA_A);
        assertFalse(TermosBr.precisa(ctx));
        // versão nova que mantém a antiga valendo, e versão nova que não mantém
        TermosBrTeste.receber(ctx, novo.put("versao", "2027-01-01-x").put("aindaValem", new org.json.JSONArray().put(antiga)).toString().getBytes(StandardCharsets.UTF_8));
        assertFalse(TermosBr.precisa(ctx));
        TermosBrTeste.receber(ctx, novo.put("aindaValem", new org.json.JSONArray()).toString().getBytes(StandardCharsets.UTF_8));
        assertTrue(TermosBr.precisa(ctx));
    }

    @Test
    public void quemJaTemContaSoVeQuandoOsTermosMudam_umToque() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        TermosBrTeste.comChave(ctx);
        assertFalse("tem a chave e o servidor ainda não respondeu", TermosBr.precisa(ctx));
        TermosBrTeste.conta(ctx, true, false);
        assertFalse(TermosBr.precisa(ctx));
        TermosBrTeste.conta(ctx, false, false);
        assertTrue(TermosBr.precisa(ctx));

        Activity tela = abrir(false);
        assertEquals(ctx.getString(R.string.termos_titulo_mudou), texto(tela, R.id.termos_titulo));
        assertEquals("a idade fica a da conta", View.GONE, tela.findViewById(R.id.termos_idade).getVisibility());
        foto(tela, "6-mudaram");
        tela.findViewById(R.id.termos_aceitar).performClick();
        esperar(50);
        assertTrue(tela.isFinishing());
        assertEquals("", new JSONObject(TermosBrTeste.paraOJogo(ctx)).getString("idade"));
        assertFalse(TermosBr.precisa(ctx));

        // outro login: a chave guardada é de outra pessoa
        entrar("Irmao", "456");
        assertTrue(TermosBr.precisa(ctx));
        assertFalse("conta nova: pergunta a idade", TermosBr.soOAceite(ctx));
    }

    @Test
    public void agoraNao_oJogoAbreENaoPerguntaDeNovo() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        Activity tela = abrir(false);
        tela.findViewById(R.id.termos_outro).performClick();
        esperar(50);
        assertTrue(((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity().getBooleanExtra(SelectorActivity.EXTRA_JOGAR_AGORA, false));
        assertFalse(TermosBr.precisa(ctx));
        assertNull(TermosBr.aceite(ctx));
        assertTrue("em Conta continua dando para aceitar", TermosBr.temOQueMostrar(ctx) && !TermosBr.emDia(ctx));
    }

    /** (24/12, Note 13 do CriCri) A tela ficou aberta mais de uma hora e o login do Google venceu: o toque dizia "Não deu para guardar". */
    @Test
    public void oLoginVenceuComATelaAberta_oAceiteFicaEOJogarRenova() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        Activity tela = abrir(false);
        idade(tela, "18+").performClick();
        entrar("Jogador", "123", -60);
        tela.findViewById(R.id.termos_aceitar).performClick();
        esperar(50);
        assertTrue("o aceite foi guardado e a tela fechou", tela.isFinishing());
        assertEquals("18+", TermosBrTeste.idadeGuardada(ctx));
        Intent volta = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertTrue(volta.getBooleanExtra(SelectorActivity.EXTRA_JOGAR_AGORA, false));
        assertTrue("o JOGAR renova o login antes de abrir o jogo", volta.getBooleanExtra(SelectorActivity.EXTRA_DOS_TERMOS, false));
        assertNull("com o login vencido o jogo não recebe nada", TermosBrTeste.paraOJogo(ctx));

        // renovou com a mesma conta: não pergunta de novo, e o jogo recebe
        entrar("Jogador", "123");
        assertFalse(TermosBr.precisa(ctx));
        assertNotNull(TermosBrTeste.paraOJogo(ctx));
        // entrou com outra: o aceite não é dela
        entrar("Irmao", "456");
        assertTrue(TermosBr.precisa(ctx));
        assertNull(TermosBrTeste.paraOJogo(ctx));
    }

    @Test
    public void oLoginVenceuComATelaAberta_agoraNaoTambemVale() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        Activity tela = abrir(false);
        entrar("Jogador", "123", -60);
        tela.findViewById(R.id.termos_outro).performClick();
        esperar(50);
        entrar("Jogador", "123");
        assertFalse(TermosBr.precisa(ctx));
        assertNull(TermosBr.aceite(ctx));
    }

    /** O JOGAR de verdade, na tela inicial: primeiro os Termos; aceitos, o caminho de sempre, sem perguntar de novo. */
    @Test
    public void oJogarPassaPelosTermosUmaVezSo() throws Exception {
        android.content.pm.PackageInfo jogo = new android.content.pm.PackageInfo();
        jogo.packageName = BuildConfig.TARGET_PACKAGE;
        jogo.versionName = "2026.11.3";
        jogo.applicationInfo = new android.content.pm.ApplicationInfo();
        jogo.applicationInfo.packageName = jogo.packageName;
        jogo.applicationInfo.sourceDir = "/nao/existe.apk";
        ((org.robolectric.shadows.ShadowPackageManager) Shadow.extract(ctx.getPackageManager())).installPackage(jogo);
        dev.allofus.fusioncore.tools.Atalho.marcarOferecido(ctx);
        dev.allofus.fusioncore.tools.Guia.marcarVisto(ctx);
        ctx.getSharedPreferences("cricri_mods_remotos", Context.MODE_PRIVATE).edit().putLong("ultima_verificacao", System.currentTimeMillis()).commit();

        assertFalse("sem o texto do servidor, o JOGAR de sempre", abriuOsTermos());
        TermosBrTeste.receber(ctx, termos());
        assertTrue(abriuOsTermos());
        TermosBr.aceitar(ctx, TermosBr.documento(ctx), "18+");
        assertFalse(abriuOsTermos());
    }

    private boolean abriuOsTermos() {
        Activity inicio = Robolectric.buildActivity(SelectorActivity.class, new Intent(ctx, SelectorActivity.class).putExtra(SelectorActivity.EXTRA_JOGAR_AGORA, true)).setup().get();
        esperar(600);
        boolean abriu = false;
        for (Intent i; (i = ((ShadowActivity) Shadow.extract(inicio)).getNextStartedActivity()) != null; )
            abriu |= i.getComponent() != null && TermosActivity.class.getName().equals(i.getComponent().getClassName());
        inicio.finish();
        return abriu;
    }

    // ---------- em Conta ----------

    @Test
    public void emConta_reverERetirar() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        TermosBr.aceitar(ctx, TermosBr.documento(ctx), "18+");
        assertTrue(TermosActivity.estado(ctx).contains("aceitos em"));
        Activity tela = abrir(true);
        assertEquals(ctx.getString(R.string.termos_titulo_aceito), texto(tela, R.id.termos_titulo));
        assertEquals(View.GONE, tela.findViewById(R.id.termos_aceitar).getVisibility());
        assertEquals(ctx.getString(R.string.termos_retirar), texto(tela, R.id.termos_outro));
        foto(tela, "7-em-conta");
        nadaCortado(tela.getWindow().getDecorView());

        // retirar pergunta antes, dizendo o que acontece; o "Agora não" não muda nada
        tela.findViewById(R.id.termos_outro).performClick();
        esperar(300);
        android.app.Dialog pergunta = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        String diz = ((TextView) pergunta.findViewById(android.R.id.message)).getText().toString();
        assertTrue(diz, diz.contains("para de entrar nas salas") && diz.contains("até você pedir para apagar"));
        foto(pergunta.getWindow().getDecorView(), "8-retirar");
        pergunta.findViewById(android.R.id.button2).performClick();
        esperar(100);
        assertNotNull(TermosBr.aceite(ctx));

        // ainda não virou conta: some daqui e a pergunta volta
        int[] disse = { 0 };
        TermosBr.retirar(ctx, t -> disse[0] = t);
        assertEquals(R.string.termos_retirado, disse[0]);
        assertNull(TermosBr.aceite(ctx));
        assertTrue(TermosBr.precisa(ctx));

        // já virou conta e o app não está ligado a ela: diz como fazer, e o aceite daqui continua escrito
        TermosBr.aceitar(ctx, TermosBr.documento(ctx), "18+");
        TermosBrTeste.usado(ctx, CONTA_A);
        TermosBr.retirar(ctx, t -> disse[0] = t);
        assertEquals(R.string.termos_retirar_sem_conta, disse[0]);
        assertNotNull(TermosBr.aceite(ctx));
    }

    @Test
    public void retirouNoSite_oAceiteDaquiAcabaEOFeitoDepoisFica() throws Exception {
        TermosBrTeste.receber(ctx, termos());
        TermosBrTeste.comChave(ctx);
        TermosBrTeste.conta(ctx, false, false);
        TermosBr.aceitar(ctx, TermosBr.documento(ctx), null);
        TermosBrTeste.usado(ctx, CONTA_A);
        assertFalse(TermosBr.precisa(ctx));

        // o servidor conta que a pessoa retirou no site depois disso: o app pede de novo e não entrega o aceite velho ao jogo
        TermosBrTeste.retirouEm(ctx, System.currentTimeMillis() + 1);
        assertNull(TermosBr.aceite(ctx));
        assertNull(TermosBrTeste.paraOJogo(ctx));
        assertTrue(TermosBr.precisa(ctx));
        assertTrue(TermosBr.retirado(ctx));
        assertEquals(ctx.getString(R.string.termos_titulo_retirado), texto(abrir(false), R.id.termos_titulo));

        // aceitou de novo aqui: vale, mesmo com o servidor ainda dizendo "retirado" até a próxima sala
        Thread.sleep(5);
        TermosBr.aceitar(ctx, TermosBr.documento(ctx), null);
        TermosBrTeste.retirouEm(ctx, System.currentTimeMillis() - 5000);
        assertNotNull(TermosBrTeste.paraOJogo(ctx));
        assertFalse(TermosBr.precisa(ctx));
    }

    @Test
    public void copiaEstragadaNaoTravaOJogar() throws Exception {
        try {
            TermosBrTeste.receber(ctx, "{}".getBytes(StandardCharsets.UTF_8));
        } catch (Exception esperado) { /* não troca a cópia por uma quebrada */ }
        assertNull(TermosBr.documento(ctx));
        try (FileOutputStream out = new FileOutputStream(new File(ctx.getNoBackupFilesDir(), "cricri-br-termos.json"))) { out.write('{'); }
        assertNull(TermosBr.documento(ctx));
        assertFalse(TermosBr.precisa(ctx));
    }

    // ---------- miudezas ----------

    private Activity abrir(boolean emConta) {
        Activity a = Robolectric.buildActivity(TermosActivity.class, new Intent(ctx, TermosActivity.class).putExtra("rever", emConta)).setup().get();
        esperar(100);
        return a;
    }

    private static View idade(Activity tela, String id) {
        return tela.findViewById(R.id.termos_faixas).findViewWithTag(id);
    }

    private static String texto(Activity a, int id) { return ((TextView) a.findViewById(id)).getText().toString(); }

    private static void tudoNaTelaSemRolar(Activity tela) {
        android.graphics.Rect r = new android.graphics.Rect();
        for (int id : new int[] { R.id.termos_titulo, R.id.termos_idade, R.id.termos_partes, R.id.termos_frase, R.id.termos_aceitar, R.id.termos_outro }) {
            View v = tela.findViewById(id);
            assertTrue(v.getGlobalVisibleRect(r));
            assertEquals(tela.getResources().getResourceEntryName(id) + " sem rolar", v.getHeight(), r.height());
        }
        float dp = tela.getResources().getDisplayMetrics().density;
        ViewGroup linhas = tela.findViewById(R.id.termos_faixas);
        for (int i = 0; i < linhas.getChildCount(); i++) assertTrue("toque de 48 dp", ((ViewGroup) linhas.getChildAt(i)).getChildAt(0).getHeight() >= 48 * dp - 1);
    }

    private static void nadaCortado(View v) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && ((TextView) v).getLayout() != null && ((TextView) v).length() > 0) {
            TextView t = (TextView) v;
            assertTrue("cortado na altura: " + t.getText(), t.getLayout().getHeight() <= t.getHeight() - t.getCompoundPaddingTop() - t.getCompoundPaddingBottom() + 1);
            for (int i = 0; i < t.getLayout().getLineCount(); i++) assertEquals("com ...: " + t.getText(), 0, t.getLayout().getEllipsisCount(i));
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) nadaCortado(((ViewGroup) v).getChildAt(i));
    }

    private static String tudo(Activity a) {
        StringBuilder s = new StringBuilder();
        java.util.ArrayDeque<View> fila = new java.util.ArrayDeque<>();
        fila.add(a.getWindow().getDecorView());
        while (!fila.isEmpty()) {
            View v = fila.poll();
            if (v instanceof TextView) s.append(((TextView) v).getText()).append('\n');
            if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) fila.add(((ViewGroup) v).getChildAt(i));
        }
        return s.toString();
    }

    private static void foto(Activity a, String nome) throws Exception { foto(a.findViewById(R.id.termos_root), nome); }

    private static void foto(View raiz, String nome) throws Exception {
        Bitmap b = Bitmap.createBitmap(raiz.getWidth(), raiz.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        canvas.drawColor(raiz.getContext().getColor(R.color.cricri_fundo));
        raiz.draw(canvas);
        try (FileOutputStream out = new FileOutputStream(new File(TELAS, nome + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
        b.recycle();
    }

    private byte[] termos() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/termos-app.json")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            return b.toByteArray();
        }
    }

    private void entrar(String nome, String sub) throws Exception { entrar(nome, sub, 3600); }

    private void entrar(String nome, String sub, long segundos) throws Exception {
        JSONObject corpo = new JSONObject().put("iss", "https://accounts.google.com").put("aud", Conta.CLIENTE_GOOGLE)
                .put("sub", sub).put("name", nome).put("exp", System.currentTimeMillis() / 1000 + segundos);
        String token = "eyJhbGciOiJSUzI1NiJ9." + Base64.encodeToString(corpo.toString().getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP) + ".assinaturafalsa";
        if (segundos <= 0) TermosBrTeste.salvarVencido(ctx, token, nome, sub);   // o app nunca aceita um vencido: ele vence guardado
        else Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token));
    }

    private static void esperar(long ms) { ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS); }
}
