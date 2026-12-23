package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.support.customtabs.ICustomTabsService;
import android.util.Base64;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowActivityManager;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPackageManager;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.tools.AbaDoLogin;
import dev.allofus.fusioncore.tools.Atalho;
import dev.allofus.fusioncore.tools.Conta;
import dev.allofus.fusioncore.tools.Guia;

/**
 * (21/12, login fácil; protótipo aprovado 14/12, folha 02) A folha dos 3 passos, a tela "Entrou ✓", a aba do login igual ao desenho, o
 * navegador aquecido e o link cricrimods://conta. As fotos (1080 x 2400, como o protótipo) vão para build/telas/login-facil.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LoginFacilTest {
    private static final String JOGO = "com.innersloth.spacemafia";
    private static final String NAVEGADOR = "navegador.de.teste";
    private static final File TELAS = new File("build/telas/login-facil-" + BuildConfig.CANAL);

    private Context ctx;
    private final List<String> pedidos = new ArrayList<>();

    @Before
    public void preparar() {
        ctx = ApplicationProvider.getApplicationContext();
        TELAS.mkdirs();
        Atalho.marcarOferecido(ctx);
        Guia.marcarVisto(ctx);
        ctx.getSharedPreferences("cricri_mods_remotos", Context.MODE_PRIVATE).edit()
                .putLong("ultima_verificacao", System.currentTimeMillis()).commit();
        instalarJogo();
    }

    @After
    public void soltarNavegador() {
        AbaDoLogin.soltar();
        dev.allofus.fusioncore.tools.VoltaSozinha.paraTeste = null;
    }

    // ---------- a folha ----------

    /** Voltou do navegador sem o ✓: a folha explica, com tudo na tela de uma vez. */
    @Test
    public void folha_osTresPassosOBotaoEOConvidado() throws Exception {
        SelectorActivity tela = comAFolha("");
        Dialog folha = FolhaDoLogin.ultima;
        assertEquals("Renovar o login do jogo", texto(folha, R.id.login_folha_titulo));
        assertEquals("O jogo abre sozinho, com o seu nome", texto(folha, R.id.login_folha_passo3));
        assertEquals("ENTRAR COM O GOOGLE", texto(folha, R.id.login_folha_entrar));
        assertEquals(BuildConfig.LOGIN_PELA_INNERSLOTH ? "Toque no botão \"Merge Google Play\" e escolha a sua conta"
                : "Escolha a sua conta do Google", texto(folha, R.id.login_folha_passo1));
        assertTudoNaTela(folha);
        assertNadaCortado(folha.getWindow().getDecorView());
        float dp = tela.getResources().getDisplayMetrics().density;
        assertTrue(folha.findViewById(R.id.login_folha_convidado).getHeight() >= 48 * dp - 1);

        // ENTRAR: fecha a folha, abre a aba e o jogo abre depois do ✓
        folha.findViewById(R.id.login_folha_entrar).performClick();
        esperar(50);
        assertFalse(folha.isShowing());
        Intent aba = ultimoIntent(tela);
        assertNotNull(aba);
        assertEquals(Intent.ACTION_VIEW, aba.getAction());
        assertTrue("o jogo abre sozinho depois do ✓", EntradaRapidaActivity.consumirJogarDepoisDoLogin(ctx));
    }

    /** O convidado joga na hora: o link pequeno não pergunta mais nada. */
    @Test
    public void folha_convidadoAbreOJogo() throws Exception {
        SelectorActivity tela = comAFolha(null);
        while (((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity() != null) { /* o que abriu antes */ }
        FolhaDoLogin.ultima.findViewById(R.id.login_folha_convidado).performClick();
        esperar(100);
        assertFalse(FolhaDoLogin.ultima.isShowing());
        assertFalse("não fica um login esperando para abrir o jogo", EntradaRapidaActivity.consumirJogarDepoisDoLogin(ctx));
        Intent proximo = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        Dialog outro = ShadowDialog.getLatestDialog();
        assertTrue("vai para o jogo (ou pede o arquivo de metadados do FusionCore)",
                (proximo != null && proximo.getComponent() != null && BootstrapActivity.class.getName().equals(proximo.getComponent().getClassName()))
                        || (outro != FolhaDoLogin.ultima && outro != null && outro.isShowing()));
    }

    /** Pela aba Conta: diz que volta para o app e não oferece convidado (não há jogo para abrir). */
    @Test
    public void folha_pelaConta_primeiraVez() {
        Activity tela = abrirApp();
        tela.findViewById(R.id.nav_conta).performClick();
        esperar(100);
        tela.findViewById(R.id.conta_entrar).performClick();
        esperar(300);
        Dialog folha = FolhaDoLogin.ultima;
        assertTrue(folha.isShowing());
        assertEquals("Entrar no jogo", texto(folha, R.id.login_folha_titulo));
        assertEquals("Pronto: você volta para o app", texto(folha, R.id.login_folha_passo3));
        assertEquals(View.GONE, folha.findViewById(R.id.login_folha_convidado).getVisibility());
        assertEquals(View.GONE, folha.findViewById(R.id.login_folha_dica).getVisibility());
        foto(folha.getWindow().getDecorView(), "folha-primeira-vez");
    }

    /** Nunca entrou: o botão grande é o login e a folha oferece o convidado; quem escolheu convidado não é perguntado de novo. */
    @Test
    public void nuncaEntrou_oBotaoGrandeEOLogin_eOConvidadoSoEscolheUmaVez() {
        SelectorActivity tela = (SelectorActivity) abrirApp();
        assertEquals("ENTRAR COM O GOOGLE", ((TextView) tela.findViewById(R.id.play_button)).getText().toString());
        tela.findViewById(R.id.play_button).performClick();
        esperar(300);
        Dialog folha = FolhaDoLogin.ultima;
        assertTrue(folha.isShowing());
        assertEquals("Entrar no jogo", texto(folha, R.id.login_folha_titulo));
        assertEquals("O jogo abre sozinho, com o seu nome", texto(folha, R.id.login_folha_passo3));
        folha.findViewById(R.id.login_folha_convidado).performClick();
        esperar(100);
        assertEquals("JOGAR", ((TextView) tela.findViewById(R.id.play_button)).getText().toString());
        FolhaDoLogin.ultima = null;
        tela.findViewById(R.id.play_button).performClick();
        esperar(100);
        assertNull("não pergunta de novo", FolhaDoLogin.ultima);
    }

    // ---------- (23/12) o login automático ----------

    private static final String EXTRA_VOLTAR = "android.support.customtabs.extra.SEND_TO_EXTERNAL_HANDLER";

    /** Desligado: tudo como antes, com a oferta no JOGAR (duas vezes, no máximo) e o botão na aba Conta. */
    @Test
    public void automatico_desligado_ofereceESegueComoAntes() throws Exception {
        comNavegador();
        loginVencido();
        dev.allofus.fusioncore.tools.VoltaSozinha.paraTeste = false;
        SelectorActivity tela = (SelectorActivity) abrirApp();
        for (int i = 0; i < 2; i++) {
            FolhaDoLoginAutomatico.ultima = null;
            Conta.esquecerPedidoDeLogin(ctx);
            tela.findViewById(R.id.play_button).performClick();
            esperar(300);
            Dialog folha = FolhaDoLoginAutomatico.ultima;
            assertNotNull(folha);
            if (i == 0) {
                foto(folha.getWindow().getDecorView(), "auto-folha");
                assertEquals("Toque em \"Adicionar link\"", texto(folha, R.id.login_auto_passo1));
                assertTudoNaTela(folha, R.id.login_auto_titulo, R.id.login_auto_desenho, R.id.login_auto_entrar, R.id.login_auto_depois);
                assertNadaCortado(folha.getWindow().getDecorView());
            }
            folha.findViewById(R.id.login_auto_depois).performClick();
            esperar(100);
            Intent aba = ultimoIntent(tela);
            assertEquals(Conta.linkLogin(ctx), aba.getDataString());
            assertFalse("sem a volta ligada, o navegador não recebe a opção", aba.getBooleanExtra(EXTRA_VOLTAR, false));
        }
        FolhaDoLoginAutomatico.ultima = null;
        Conta.esquecerPedidoDeLogin(ctx);
        tela.findViewById(R.id.play_button).performClick();
        esperar(200);
        assertNull("não insiste pela terceira vez", FolhaDoLoginAutomatico.ultima);

        Activity conta = naConta();
        assertEquals(View.VISIBLE, conta.findViewById(R.id.conta_auto).getVisibility());
        foto(conta.getWindow().getDecorView(), "auto-conta-desligado");
    }

    /** Ligado: o login vencido não falta mais em lugar nenhum e o JOGAR renova a mesma conta pelo link direto. */
    @Test
    public void automatico_ligado_oJogarRenovaSemToque() throws Exception {
        comNavegador();
        loginVencido();
        dev.allofus.fusioncore.tools.VoltaSozinha.paraTeste = true;
        Activity conta = naConta();
        assertEquals("Entrou com o Google.\nO login se renova sozinho.", texto(conta, R.id.conta_status));
        assertEquals(View.GONE, conta.findViewById(R.id.conta_auto).getVisibility());
        assertEquals(View.GONE, conta.findViewById(R.id.conta_entrar).getVisibility());
        assertTrue(texto(conta, R.id.jogar_resumo), texto(conta, R.id.jogar_resumo).startsWith("Jogador · "));
        foto(conta.getWindow().getDecorView(), "auto-conta-ligado");
        SelectorActivity tela = (SelectorActivity) abrirApp();
        foto(tela.getWindow().getDecorView(), "auto-inicio");
        tela.findViewById(R.id.play_button).performClick();
        esperar(200);
        Intent aba = ultimoIntent(tela);
        assertTrue(aba.getDataString(), aba.getDataString().startsWith("https://accounts.google.com/") && aba.getDataString().endsWith("&login_hint=123"));
        assertTrue(aba.getBooleanExtra(EXTRA_VOLTAR, false));
        assertTrue("o jogo abre depois", EntradaRapidaActivity.consumirJogarDepoisDoLogin(ctx));
        // o Google perguntou algo e a pessoa voltou sem o login: a tentativa seguinte é a página de sempre, sem a opção (senão ela volta na hora)
        if (BuildConfig.LOGIN_PELA_INNERSLOTH) {
            assertTrue(Conta.abrirLogin(tela));
            Intent segunda = ultimoIntent(tela);
            assertEquals(Conta.PAGINA_DA_INNERSLOTH, segunda.getDataString());
            assertEquals(dev.allofus.fusioncore.tools.VoltaSozinha.soComLogin(ctx), segunda.getBooleanExtra(EXTRA_VOLTAR, false));
        }
    }

    /** A página que volta sozinha: salva o login pedido; sem pedido ou sem login nela, segue no navegador e não mexe em nada. */
    @Test
    public void automatico_aVolta() throws Exception {
        comNavegador();
        Uri pagina = Uri.parse("https://accounts.innersloth.com/?store=google&token=" + token("Jogador"));
        Activity semPedido = Robolectric.buildActivity(ContaActivity.class, new Intent(Intent.ACTION_VIEW, pagina)).setup().get();
        assertNull(Conta.carregar(ctx));
        assertTrue(semPedido.isFinishing());
        assertEquals(NAVEGADOR, ultimoIntent(semPedido).getPackage());

        assertTrue(Conta.abrirLogin(abrirApp()));
        Activity semLogin = Robolectric.buildActivity(ContaActivity.class, new Intent(Intent.ACTION_VIEW, Uri.parse(Conta.PAGINA_DA_INNERSLOTH))).setup().get();
        assertNull(Conta.carregar(ctx));
        assertTrue(semLogin.isFinishing());

        Activity volta = Robolectric.buildActivity(ContaActivity.class, new Intent(Intent.ACTION_VIEW, pagina)).setup().get();
        assertEquals("Jogador", Conta.carregar(ctx).nome);
        assertTrue(texto(volta, R.id.entrou_titulo), texto(volta, R.id.entrou_titulo).contains("Jogador"));
    }

    // ---------- a aba Conta em passos (folha 01) ----------

    @Test
    public void conta_umDeDoisPronto() throws Exception {
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token("Jogador")));
        Activity tela = naConta();
        foto(tela.getWindow().getDecorView(), "conta-1-de-2");
        assertEquals("1 de 2 pronto", texto(tela, R.id.passos_selo));
        assertEquals("Feito", tela.findViewById(R.id.passo1_marca).getContentDescription().toString());
        assertEquals("Passo 2", tela.findViewById(R.id.passo2_marca).getContentDescription().toString());
        assertEquals(View.GONE, tela.findViewById(R.id.conta_entrar).getVisibility());
        assertFalse("a live é no YouTube", tudoEscritoNaTela(tela).contains("twitch"));
        assertEquals("JOGAR\na conta CRICRI BR liga sozinha", texto(tela, R.id.play_button));
        assertTrue(texto(tela, R.id.jogar_resumo).startsWith("Jogador · "));
        tela.findViewById(R.id.chave_br_ajuda_link).performClick();
        esperar(100);
        androidx.appcompat.app.AlertDialog como = (androidx.appcompat.app.AlertDialog) ShadowDialog.getLatestDialog();
        assertEquals("ligar pelo site continua existindo", "Ligar pelo site",
                como.getButton(android.content.DialogInterface.BUTTON_POSITIVE).getText().toString());
    }

    @Test
    public void conta_convidadoEVencido() throws Exception {
        Activity convidado = naConta();
        foto(convidado.getWindow().getDecorView(), "conta-convidado");
        assertEquals("0 de 2 pronto", texto(convidado, R.id.passos_selo));
        assertEquals("Entre com o Google para jogar com o seu nome.", texto(convidado, R.id.conta_status));
        assertEquals("os passos do CRICRI BR esperam o Google", View.GONE, convidado.findViewById(R.id.chave_br_passos).getVisibility());
        loginVencido();
        Activity vencido = naConta();
        foto(vencido.getWindow().getDecorView(), "conta-vencido");
        assertEquals("Venceu. O jogo pede a cada 1 hora.", texto(vencido, R.id.conta_status));
        assertEquals("JOGAR\ne renovar o login do jogo", texto(vencido, R.id.play_button));
    }

    /** Faltam poucos minutos: avisa antes, com o botão de renovar, e o JOGAR continua entrando no jogo. */
    @Test
    public void conta_vencendo_avisaAntes() throws Exception {
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token("Jogador", 7 * 60 + 30)));
        Activity tela = naConta();
        foto(tela.getWindow().getDecorView(), "conta-vencendo");
        assertEquals("O login vence em 7 minutos", texto(tela, R.id.conta_status));
        assertEquals(View.VISIBLE, tela.findViewById(R.id.conta_entrar).getVisibility());
        assertEquals("Renovar agora", texto(tela, R.id.conta_entrar));
        assertEquals("ainda vale", "Feito", tela.findViewById(R.id.passo1_marca).getContentDescription().toString());
        // renovou pela aba Conta: volta para a aba Conta
        tela.findViewById(R.id.conta_entrar).performClick();
        esperar(50);
        assertEquals(Intent.ACTION_VIEW, ultimoIntent(tela).getAction());
        ContaActivity volta = Robolectric.buildActivity(ContaActivity.class, usarLogin("Jogador")).setup().get();
        esperar(ContaActivity.LER_MS + 100);
        Intent inicio = ultimoIntent(volta);
        assertTrue("volta para onde estava", inicio.getBooleanExtra(SelectorActivity.EXTRA_ABA_CONTA, false));
        assertFalse(inicio.getBooleanExtra(SelectorActivity.EXTRA_JOGAR_AGORA, false));
    }

    /** O jogo recusou: a linha diz o motivo que o jogo deu. */
    @Test
    public void conta_recusada_dizOMotivo() throws Exception {
        try (FileOutputStream f = new FileOutputStream(new File(ctx.getNoBackupFilesDir(), "cricri-conta.recusado"))) {
            f.write(new JSONObject().put("nome", "Jogador").put("motivo", "InvalidAuth").toString().getBytes(StandardCharsets.UTF_8));
        }
        assertEquals("O jogo não aceitou a sua entrada (InvalidAuth). Entre de novo com o Google.", texto(naConta(), R.id.conta_status));
    }

    @Test @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    public void conta_celularPequenoLetraGrande() throws Exception {
        RuntimeEnvironment.setFontScale(1.3f);
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token("Jogador")));
        Activity tela = naConta();
        foto(tela.getWindow().getDecorView(), "conta-320dp-letra-130");
        assertNadaCortado(tela.findViewById(R.id.secao_conta));
        android.widget.TextView jogar = tela.findViewById(R.id.play_button);
        for (int i = 0; i < jogar.getLayout().getLineCount(); i++) assertEquals(0, jogar.getLayout().getEllipsisCount(i));
        assertTrue("o texto do JOGAR cabe no botão", jogar.getLayout().getHeight() <= jogar.getHeight());
    }

    private Activity naConta() {
        Activity tela = abrirApp();
        tela.findViewById(R.id.nav_conta).performClick();
        esperar(200);
        return tela;
    }

    private static String texto(Activity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    @Test @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    public void folha_celularPequeno() throws Exception {
        comAFolha("-320dp");
        assertTudoNaTela(FolhaDoLogin.ultima);
        assertNadaCortado(FolhaDoLogin.ultima.getWindow().getDecorView());
    }

    /** Letra grande no celular pequeno: a folha rola e o botão existe inteiro. */
    @Test @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    public void folha_celularPequenoLetraGrande_rola() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        comAFolha("-320dp-letra-150");
        Dialog folha = FolhaDoLogin.ultima;
        assertNadaCortado(folha.getWindow().getDecorView());
        View convidado = folha.findViewById(R.id.login_folha_convidado);
        View rolagem = (View) convidado.getParent().getParent();
        rolagem.scrollTo(0, 100_000);
        esperar(50);
        foto(folha.getWindow().getDecorView(), "folha-320dp-letra-150-fim");
        android.graphics.Rect visivel = new android.graphics.Rect();
        assertTrue("o link do convidado aparece rolando", convidado.getGlobalVisibleRect(visivel));
        assertEquals(convidado.getHeight(), visivel.height());
    }

    /** (22/12, 40208) Celular deitado (o Redmi da prova: 820x360 dp, menos as barras): o botão e "Jogar como convidado" aparecem
     *  inteiros sem rolar. Em pé eles ficavam abaixo da dobra; a folha deitada (layout-land) põe os dois do lado dos passos. */
    @Test @Config(qualifiers = "w800dp-h320dp-land-xhdpi")
    public void folha_deitado_botaoEConvidadoSemRolar() throws Exception {
        comAFolha("-deitado");
        assertTudoNaTela(FolhaDoLogin.ultima);
        assertEquals("deitado, ENTRAR COM O GOOGLE numa linha só", 1, ((TextView) FolhaDoLogin.ultima.findViewById(R.id.login_folha_entrar)).getLineCount());
        assertNadaCortado(FolhaDoLogin.ultima.getWindow().getDecorView());
    }

    // ---------- "Entrou ✓" ----------

    @Test
    public void entrou_mostraONomeEABarraAnda() throws Exception {
        Activity antes = abrirApp();
        Conta.abrirLogin(antes);
        while (((ShadowActivity) Shadow.extract(antes)).getNextStartedActivity() != null) { }   // a página do login já foi: só conta o que vier depois
        ShadowChoreographer.setPaused(true);   // senão a animação da barra adianta o relógio do teste sozinha
        EntradaRapidaActivity.marcarJogarDepoisDoLogin(ctx, true);
        ActivityController<ContaActivity> c = Robolectric.buildActivity(ContaActivity.class, usarLogin("Jogador"));
        c.setup();
        ContaActivity tela = c.get();
        ProgressBar barra = tela.findViewById(R.id.entrou_barra);
        for (int i = 0; i < 36; i++) ShadowLooper.idleMainLooper(15, TimeUnit.MILLISECONDS);   // 540 ms, quadro a quadro
        assertTrue("no meio do caminho: " + barra.getProgress(), barra.getProgress() > 200 && barra.getProgress() < barra.getMax());
        foto(tela.getWindow().getDecorView(), "entrou");
        assertEquals("Entrou como Jogador", ((TextView) tela.findViewById(R.id.entrou_titulo)).getText().toString());
        assertFalse(tela.isFinishing());
        esperar(ContaActivity.LER_MS);
        assertTrue(tela.isFinishing());
        Intent depois = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertTrue(depois.getBooleanExtra(SelectorActivity.EXTRA_JOGAR_AGORA, false));
        assertNull("abre uma vez só", ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity());
    }

    /** Voltar durante o "Entrou" não perde o jogo: só anda mais rápido. */
    @Test
    public void entrou_voltarSoAdianta() throws Exception {
        Activity inicio = abrirApp();
        Conta.abrirLogin(inicio);
        ultimoIntent(inicio);
        ShadowChoreographer.setPaused(true);   // senão a animação da barra adianta o relógio do teste sozinha
        ContaActivity tela = Robolectric.buildActivity(ContaActivity.class, usarLogin("Jogador")).setup().get();
        tela.getOnBackPressedDispatcher().onBackPressed();
        assertTrue(tela.isFinishing());
        assertNotNull(((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity());
        esperar(ContaActivity.LER_MS);
        assertNull("o relógio não abre de novo", ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity());
    }

    /** Saiu para a tela do celular no meio: o login fica salvo e nada abre por cima do que a pessoa está fazendo. */
    @Test
    public void entrou_saiuDoAppNoMeio_naoAbreNada() throws Exception {
        Activity inicio = abrirApp();
        Conta.abrirLogin(inicio);
        ultimoIntent(inicio);
        ShadowChoreographer.setPaused(true);   // senão a animação da barra adianta o relógio do teste sozinha
        ActivityController<ContaActivity> c = Robolectric.buildActivity(ContaActivity.class, usarLogin("Jogador")).setup();
        c.pause().stop();
        esperar(ContaActivity.LER_MS + 100);
        assertTrue(c.get().isFinishing());
        assertNull(((ShadowActivity) Shadow.extract(c.get())).getNextStartedActivity());
        assertTrue(Conta.carregar(ctx).valido());
    }

    // ---------- a aba do navegador ----------

    /** A barra da aba é a do desenho: clara, com o ✓ na bola azul sem pintura, e o outro jeito no menu. */
    @Test
    public void aba_igualAoDesenho() {
        Activity tela = abrirApp();
        while (((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity() != null) { /* nada */ }
        assertTrue(Conta.abrirLogin(tela));
        Intent aba = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertEquals(ctx.getColor(R.color.cricri_navegador), aba.getIntExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0));
        assertFalse("a bola azul fica azul", aba.getBooleanExtra("android.support.customtabs.extra.TINT_ACTION_BUTTON", true));
        assertFalse("a barra não some ao rolar", aba.getBooleanExtra("android.support.customtabs.extra.ENABLE_URLBAR_HIDING", true));
        Bundle botao = aba.getBundleExtra("android.support.customtabs.extra.ACTION_BUTTON_BUNDLE");
        Bitmap icone = botao.getParcelable("android.support.customtabs.customaction.ICON");
        assertEquals("azul do Google na bola", ctx.getColor(R.color.cricri_google_azul), icone.getPixel(icone.getWidth() / 2, 4));
        assertFalse("tem um ✓ no menu também", aba.getParcelableArrayListExtra("android.support.customtabs.extra.MENU_ITEMS").isEmpty());
        assertTrue("sem navegador aquecido, abre igual", aba.getExtras().containsKey("android.support.customtabs.extra.SESSION"));
    }

    /** Login vencido: o navegador liga antes do toque, sem buscar nenhuma página (a política promete: só sai o que a pessoa usar). */
    @Test
    public void aquece_semBuscarNenhumaPagina_eSoComOLoginVencido() throws Exception {
        comNavegador();
        loginVencido();
        ActivityController<SelectorActivity> c = Robolectric.buildActivity(SelectorActivity.class).setup();
        esperar(600);
        assertEquals("[warmup, newSession]", pedidos.toString());
        c.pause().resume();
        esperar(50);
        assertEquals("voltar para a tela não liga de novo", 2, pedidos.size());

        // o toque usa a sessão aquecida e vai para o navegador que está ligado
        c.get().findViewById(R.id.play_button).performClick();
        esperar(100);
        Intent aba = ultimoIntent(c.get());
        assertNotNull("a aba leva a sessão", aba.getExtras().getBinder("android.support.customtabs.extra.SESSION"));
        assertEquals(NAVEGADOR, aba.getPackage());
        c.pause().stop();
        assertTrue("com a aba na frente o navegador continua", soltos().isEmpty());

        // voltou sem o ✓ e saiu do app: solta
        c.restart().resume();
        esperar(50);
        c.pause().stop();
        assertEquals(1, soltos().size());

        // voltou de novo (o navegador liga outra vez) e agora o ✓ chegou: solta
        c.restart().resume();
        esperar(50);
        assertEquals("[warmup, newSession, warmup, newSession]", pedidos.toString());
        Robolectric.buildActivity(ContaActivity.class, usarLogin("Fulano")).setup();
        assertEquals(2, soltos().size());
    }

    @Test
    public void naoAquece_semPrecisar() throws Exception {
        comNavegador();
        Activity convidado = abrirApp();   // nunca entrou: a primeira vez passa pela folha
        assertNotNull(convidado);
        assertEquals("[]", pedidos.toString());
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token("Fulano")));
        abrirApp();                        // login valendo: o JOGAR não abre o navegador
        assertEquals("[]", pedidos.toString());
    }

    @Test
    public void naoAquece_emCelularComPoucaMemoria() throws Exception {
        comNavegador();
        loginVencido();
        ((ShadowActivityManager) Shadow.extract(ctx.getSystemService(Context.ACTIVITY_SERVICE))).setIsLowRamDevice(true);
        SelectorActivity tela = (SelectorActivity) abrirApp();
        assertEquals("[]", pedidos.toString());
        tela.findViewById(R.id.play_button).performClick();
        esperar(100);
        assertNotNull("o login abre do mesmo jeito", ultimoIntent(tela));
    }

    /** Saiu do app sem pedir o login: o navegador não fica ligado por nossa causa. */
    @Test
    public void saiuDoApp_soltaONavegador() throws Exception {
        comNavegador();
        loginVencido();
        ActivityController<SelectorActivity> c = Robolectric.buildActivity(SelectorActivity.class).setup();
        esperar(600);
        c.pause().stop();
        assertEquals(1, soltos().size());
    }

    // ---------- cricrimods://conta ----------

    @Test
    public void linkDaConta_abreAAbaConta() {
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("cricrimods://conta")).addCategory(Intent.CATEGORY_BROWSABLE)
                .setPackage(ctx.getPackageName());
        ActivityInfo quem = ctx.getPackageManager().resolveActivity(link, 0).activityInfo;
        assertEquals(LinkDaContaActivity.class.getName(), quem.name);
        LinkDaContaActivity porta = Robolectric.buildActivity(LinkDaContaActivity.class, link).setup().get();
        assertTrue(porta.isFinishing());
        Intent inicio = ((ShadowActivity) Shadow.extract(porta)).getNextStartedActivity();
        assertEquals(SelectorActivity.class.getName(), inicio.getComponent().getClassName());
        SelectorActivity tela = Robolectric.buildActivity(SelectorActivity.class, inicio).setup().get();
        esperar(300);
        assertEquals(View.VISIBLE, tela.findViewById(R.id.secao_conta).getVisibility());
        for (Intent i; (i = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity()) != null; ) {
            assertFalse("o link não abre login nem site", Intent.ACTION_VIEW.equals(i.getAction()));
        }
    }

    /** (23/12) "ENTRAR PELO APP" do site: sem a conta neste celular, o app diz o que fazer e não abre nada. */
    @Test
    public void linkDoSiteLogado_semConta_dizOQueFazer() {
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("cricrimods://conta?site=1")).addCategory(Intent.CATEGORY_BROWSABLE)
                .setPackage(ctx.getPackageName());
        assertEquals(LinkDaContaActivity.class.getName(), ctx.getPackageManager().resolveActivity(link, 0).activityInfo.name);
        LinkDaContaActivity porta = Robolectric.buildActivity(LinkDaContaActivity.class, link).setup().get();
        Intent inicio = ((ShadowActivity) Shadow.extract(porta)).getNextStartedActivity();
        assertTrue(inicio.getBooleanExtra(SelectorActivity.EXTRA_SITE_LOGADO, false));
        SelectorActivity tela = Robolectric.buildActivity(SelectorActivity.class, inicio).setup().get();
        esperar(300);
        assertEquals(View.VISIBLE, tela.findViewById(R.id.secao_conta).getVisibility());
        assertEquals("sem conta, sem o botão do site", View.GONE, tela.findViewById(R.id.chave_br_site).getVisibility());
        assertEquals(ctx.getString(R.string.chave_br_site_sem_conta), org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        for (Intent i; (i = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity()) != null; ) {
            assertFalse("sem conta não abre o site", Intent.ACTION_VIEW.equals(i.getAction()));
        }
    }

    // ---------- helpers ----------

    /** Login vencido, aba largada sem o ✓, JOGAR de novo: a folha aberta (com foto se {@code sufixo} não for null). */
    private SelectorActivity comAFolha(String sufixo) throws Exception {
        loginVencido();
        SelectorActivity tela = (SelectorActivity) abrirApp();
        ctx.getSharedPreferences("cricri_login_pedido", Context.MODE_PRIVATE).edit().putLong("em", System.currentTimeMillis()).commit();
        if (sufixo != null) foto(tela.getWindow().getDecorView(), "fundo" + sufixo);
        tela.findViewById(R.id.play_button).performClick();
        esperar(400);
        assertTrue(FolhaDoLogin.ultima.isShowing());
        if (sufixo != null) foto(FolhaDoLogin.ultima.getWindow().getDecorView(), "folha" + sufixo);
        return tela;
    }

    /** (23/12, ele: "faz os dois juntos") Nunca entrou: os 3 toques e, na volta, a conta do Google abre sozinha e o jogo vem depois. */
    @Test
    public void automatico_primeiraVez_ligaEEntraJunto() throws Exception {
        comNavegador();
        dev.allofus.fusioncore.tools.VoltaSozinha.paraTeste = false;
        SelectorActivity tela = (SelectorActivity) abrirApp();
        FolhaDoLogin.ultima = null;
        tela.findViewById(R.id.play_button).performClick();
        esperar(300);
        Dialog folha = FolhaDoLoginAutomatico.ultima;
        assertEquals("Entrar com o Google", texto(folha, R.id.login_auto_titulo));
        assertNull("uma folha só", FolhaDoLogin.ultima);
        foto(folha.getWindow().getDecorView(), "junto-folha");
        assertTudoNaTela(folha, R.id.login_auto_titulo, R.id.login_auto_desenho, R.id.login_auto_entrar, R.id.login_auto_depois);
        assertNadaCortado(folha.getWindow().getDecorView());
        folha.findViewById(R.id.login_auto_entrar).performClick();
        assertEquals(android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, ultimoIntent(tela).getAction());
        // voltou sem marcar: a folha diz o que faltou
        tela.onResume();
        esperar(300);
        folha = FolhaDoLoginAutomatico.ultima;
        assertEquals("Faltou marcar o endereço", texto(folha, R.id.login_auto_titulo));
        foto(folha.getWindow().getDecorView(), "junto-faltou");
        folha.findViewById(R.id.login_auto_entrar).performClick();
        dev.allofus.fusioncore.tools.VoltaSozinha.paraTeste = true;
        tela.onResume();
        esperar(300);
        Intent aba = ultimoIntent(tela);
        assertEquals(NAVEGADOR, aba.getPackage());
        assertNotNull("o ✓ continua lá", aba.getBundleExtra(androidx.browser.customtabs.CustomTabsIntent.EXTRA_ACTION_BUTTON_BUNDLE));
        assertTrue("o jogo abre depois", EntradaRapidaActivity.consumirJogarDepoisDoLogin(ctx));
    }

    /** Quem não quer os 3 toques entra pelo jeito de sempre, com o ✓ e o convidado. */
    @Test
    public void automatico_primeiraVez_outroJeito() throws Exception {
        comNavegador();
        dev.allofus.fusioncore.tools.VoltaSozinha.paraTeste = false;
        SelectorActivity tela = (SelectorActivity) abrirApp();
        FolhaDoLogin.ultima = null;
        tela.findViewById(R.id.play_button).performClick();
        esperar(300);
        FolhaDoLoginAutomatico.ultima.findViewById(R.id.login_auto_depois).performClick();
        esperar(300);
        assertEquals("Entrar no jogo", texto(FolhaDoLogin.ultima, R.id.login_folha_titulo));
        assertEquals(View.VISIBLE, FolhaDoLogin.ultima.findViewById(R.id.login_folha_convidado).getVisibility());
    }

    /** (23/12, ele: "sair da conta e entrar dnv e nao apareceu o V") Com a volta ligada, entrar do zero abre no navegador, com o ✓. */
    @Test
    public void automatico_sairEEntrarDeNovoTemOV() throws Exception {
        comNavegador();
        loginVencido();
        dev.allofus.fusioncore.tools.VoltaSozinha.paraTeste = true;
        Conta.sair(ctx);
        EntradaRapidaActivity.preferirConvidado(ctx);
        Activity conta = naConta();
        FolhaDoLogin.ultima = null;
        conta.findViewById(R.id.conta_entrar).performClick();
        esperar(300);
        if (FolhaDoLogin.ultima != null) FolhaDoLogin.ultima.findViewById(R.id.login_folha_entrar).performClick();   // até o Android 14
        esperar(300);
        Intent aba = ultimoIntent(conta);
        assertEquals("no navegador, nunca no próprio app", NAVEGADOR, aba.getPackage());
        assertNotNull("o ✓", aba.getBundleExtra(androidx.browser.customtabs.CustomTabsIntent.EXTRA_ACTION_BUTTON_BUNDLE));
        assertFalse("o JOGAR pergunta de novo", EntradaRapidaActivity.prefereConvidado(ctx));
        // e se a página voltar ao app sem o login, a aba abre de novo com o ✓
        Activity volta = Robolectric.buildActivity(ContaActivity.class, new Intent(Intent.ACTION_VIEW, Uri.parse(Conta.PAGINA_DA_INNERSLOTH))).setup().get();
        Intent deNovo = ultimoIntent(volta);
        assertEquals(NAVEGADOR, deNovo.getPackage());
        assertNotNull(deNovo.getBundleExtra(androidx.browser.customtabs.CustomTabsIntent.EXTRA_ACTION_BUTTON_BUNDLE));
        assertTrue(volta.isFinishing());
    }

    /** O botão e o link do convidado aparecem inteiros, sem rolar. */
    private static void assertTudoNaTela(Dialog folha) {
        assertTudoNaTela(folha, R.id.login_folha_titulo, R.id.login_folha_desenho, R.id.login_folha_entrar, R.id.login_folha_convidado);
    }

    private static void assertTudoNaTela(Dialog folha, int... ids) {
        android.graphics.Rect r = new android.graphics.Rect();
        for (int id : ids) {
            View v = folha.findViewById(id);
            String nome = v.getResources().getResourceEntryName(id);
            assertTrue(nome + " fora da tela", v.getGlobalVisibleRect(r));
            assertEquals(nome + " cortado", v.getHeight(), r.height());
        }
    }

    /** Nenhum texto à mostra sai do próprio espaço nem vira "...". */
    // getLineMax, não getLineWidth: o segundo conta o espaço que sobra no fim de uma linha quebrada
    private static void assertNadaCortado(View v) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && ((TextView) v).getLayout() != null && ((TextView) v).length() > 0) {
            TextView t = (TextView) v;
            int espaco = t.getHeight() - t.getCompoundPaddingTop() - t.getCompoundPaddingBottom();
            assertTrue("cortado na altura: " + t.getText(), t.getLayout().getHeight() <= espaco + 1);
            if (t.getParent() instanceof View) assertTrue("cortado pelo de fora: " + t.getText(), t.getBottom() <= ((View) t.getParent()).getHeight());
            int largura = t.getWidth() - t.getCompoundPaddingLeft() - t.getCompoundPaddingRight();
            for (int i = 0; i < t.getLayout().getLineCount(); i++) {
                assertEquals("com ...: " + t.getText(), 0, t.getLayout().getEllipsisCount(i));
                assertTrue("cortado na largura: " + t.getText(), t.getLayout().getLineMax(i) <= largura + 1);
            }
        }
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) assertNadaCortado(((android.view.ViewGroup) v).getChildAt(i));
    }

    private void loginVencido() throws Exception {
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token("Jogador")));
        Conta.esquecerPedidoDeLogin(ctx);
        assertTrue(Conta.arquivo(ctx).delete());
    }

    private Intent usarLogin(String nome) throws Exception {
        return new Intent(Conta.ACAO_USAR).setData(Uri.parse("https://accounts.innersloth.com/?store=google&token=" + token(nome)));
    }

    private static Intent ultimoIntent(Activity tela) {
        ShadowActivity s = Shadow.extract(tela);
        Intent ultimo = s.getNextStartedActivity();   // a mais nova sai primeiro
        while (s.getNextStartedActivity() != null) { /* o que abriu antes */ }
        return ultimo;
    }

    private Activity abrirApp() {
        Activity a = Robolectric.buildActivity(SelectorActivity.class).setup().get();
        esperar(600);
        return a;
    }

    private List<android.content.ServiceConnection> soltos() {
        return ((ShadowApplication) Shadow.extract(ctx)).getUnboundServiceConnections();
    }

    /** Um navegador de mentira com Custom Tabs, que anota o que o app pede. */
    private void comNavegador() {
        ShadowPackageManager pm = Shadow.extract(ctx.getPackageManager());
        ActivityInfo pagina = new ActivityInfo();
        pagina.packageName = NAVEGADOR;
        pagina.name = NAVEGADOR + ".Pagina";
        pm.addOrUpdateActivity(pagina);
        IntentFilter web = new IntentFilter(Intent.ACTION_VIEW);
        web.addCategory(Intent.CATEGORY_DEFAULT);
        web.addCategory(Intent.CATEGORY_BROWSABLE);
        web.addDataScheme("http");
        web.addDataScheme("https");
        pm.addIntentFilterForActivity(new ComponentName(NAVEGADOR, pagina.name), web);
        ServiceInfo servico = new ServiceInfo();
        servico.packageName = NAVEGADOR;
        servico.name = NAVEGADOR + ".Servico";
        pm.addOrUpdateService(servico);
        pm.addIntentFilterForService(new ComponentName(NAVEGADOR, servico.name),
                new IntentFilter("android.support.customtabs.action.CustomTabsService"));
        Binder binder = new Binder();
        ICustomTabsService navegador = (ICustomTabsService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ICustomTabsService.class}, (p, metodo, args) -> {
                    if (metodo.getName().equals("asBinder")) return binder;
                    if (metodo.getDeclaringClass() == Object.class) return metodo.getName().equals("hashCode") ? (Object) 1 : metodo.getName().equals("equals") ? (Object) (p == args[0]) : "servico";
                    String nome = metodo.getName().startsWith("newSession") ? "newSession" : metodo.getName();
                    pedidos.add(nome.equals("mayLaunchUrl") ? nome + " " + args[1] : nome);
                    return metodo.getReturnType() == boolean.class ? (Object) true : null;
                });
        binder.attachInterface(navegador, "android.support.customtabs.ICustomTabsService");
        ((ShadowApplication) Shadow.extract(ctx)).setComponentNameAndServiceForBindService(new ComponentName(NAVEGADOR, NAVEGADOR + ".Servico"), binder);
    }

    private void instalarJogo() {
        PackageInfo pi = new PackageInfo();
        pi.packageName = JOGO;
        pi.versionName = "2026.11.3";
        pi.applicationInfo = new ApplicationInfo();
        pi.applicationInfo.packageName = JOGO;
        pi.applicationInfo.sourceDir = "/nao/existe.apk";
        ((ShadowPackageManager) Shadow.extract(ctx.getPackageManager())).installPackage(pi);
    }

    private static String token(String nome) throws Exception {
        return token(nome, 3600);
    }

    private static String token(String nome, long segundos) throws Exception {
        JSONObject corpo = new JSONObject().put("iss", "https://accounts.google.com").put("aud", Conta.CLIENTE_GOOGLE)
                .put("sub", "123").put("name", nome).put("exp", System.currentTimeMillis() / 1000 + segundos);
        int f = Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP;
        return "eyJhbGciOiJSUzI1NiJ9." + Base64.encodeToString(corpo.toString().getBytes(StandardCharsets.UTF_8), f) + ".assinaturafalsa";
    }

    private static String texto(Dialog d, int id) {
        return ((TextView) d.findViewById(id)).getText().toString();
    }

    private static void esperar(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    private static void foto(View raiz, String nome) {
        try {
            Bitmap b = Bitmap.createBitmap(raiz.getWidth(), raiz.getHeight(), Bitmap.Config.ARGB_8888);
            raiz.draw(new Canvas(b));
            try (FileOutputStream out = new FileOutputStream(new File(TELAS, nome + ".png"))) {
                b.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        } catch (Exception e) {
            throw new AssertionError("foto " + nome, e);
        }
    }

    private static String tudoEscritoNaTela(Activity tela) {
        StringBuilder t = new StringBuilder();
        java.util.ArrayDeque<View> fila = new java.util.ArrayDeque<>();
        fila.add(tela.getWindow().getDecorView());
        while (!fila.isEmpty()) {
            View v = fila.poll();
            if (v instanceof TextView) t.append(((TextView) v).getText()).append('\n');
            if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) fila.add(((android.view.ViewGroup) v).getChildAt(i));
        }
        return t.toString().toLowerCase(java.util.Locale.ROOT);
    }
}
