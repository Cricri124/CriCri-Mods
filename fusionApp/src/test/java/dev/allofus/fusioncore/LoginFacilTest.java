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
    }

    // ---------- a folha ----------

    /** Voltou do navegador sem o ✓: a folha explica, com tudo na tela de uma vez. */
    @Test
    public void folha_osTresPassosOBotaoEOConvidado() throws Exception {
        SelectorActivity tela = comAFolha("");
        Dialog folha = FolhaDoLogin.ultima;
        assertEquals("Entrar de novo com o Google", texto(folha, R.id.login_folha_titulo));
        assertEquals("O jogo abre sozinho, com o seu nome", texto(folha, R.id.login_folha_passo3));
        assertEquals("ENTRAR COM O GOOGLE", texto(folha, R.id.login_folha_entrar));
        assertEquals(BuildConfig.LOGIN_PELA_INNERSLOTH ? "Toque em \"Merge Google Play\" e escolha a sua conta"
                : "Escolha a sua conta do Google", texto(folha, R.id.login_folha_passo1));
        assertTudoNaTela(folha);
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
        assertEquals("Entrar com o Google", texto(folha, R.id.login_folha_titulo));
        assertEquals("Pronto: você volta para o app", texto(folha, R.id.login_folha_passo3));
        assertEquals(View.GONE, folha.findViewById(R.id.login_folha_convidado).getVisibility());
        assertEquals(View.GONE, folha.findViewById(R.id.login_folha_dica).getVisibility());
        foto(folha.getWindow().getDecorView(), "folha-primeira-vez");
    }

    @Test @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    public void folha_celularPequeno() throws Exception {
        comAFolha("-320dp");
        assertTudoNaTela(FolhaDoLogin.ultima);
    }

    /** Letra grande no celular pequeno: a folha rola e o botão existe inteiro. */
    @Test @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    public void folha_celularPequenoLetraGrande_rola() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        comAFolha("-320dp-letra-150");
        Dialog folha = FolhaDoLogin.ultima;
        View convidado = folha.findViewById(R.id.login_folha_convidado);
        View rolagem = (View) convidado.getParent().getParent();
        rolagem.scrollTo(0, 100_000);
        esperar(50);
        foto(folha.getWindow().getDecorView(), "folha-320dp-letra-150-fim");
        android.graphics.Rect visivel = new android.graphics.Rect();
        assertTrue("o link do convidado aparece rolando", convidado.getGlobalVisibleRect(visivel));
        assertEquals(convidado.getHeight(), visivel.height());
    }

    // ---------- "Entrou ✓" ----------

    @Test
    public void entrou_mostraONomeEABarraAnda() throws Exception {
        Conta.abrirLogin(abrirApp());
        EntradaRapidaActivity.marcarJogarDepoisDoLogin(ctx, true);
        ActivityController<ContaActivity> c = Robolectric.buildActivity(ContaActivity.class, usarLogin("Jogador"));
        c.setup();
        ContaActivity tela = c.get();
        ProgressBar barra = tela.findViewById(R.id.entrou_barra);
        ShadowLooper.idleMainLooper(ContaActivity.LER_MS * 6 / 10, TimeUnit.MILLISECONDS);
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
        Conta.abrirLogin(abrirApp());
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
        Conta.abrirLogin(abrirApp());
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

    /** Login vencido: o navegador liga antes do toque e busca SÓ a página pública da Innersloth (nunca o link do Google). */
    @Test
    public void aquece_soAPaginaDaInnersloth_eSoComOLoginVencido() throws Exception {
        comNavegador();
        loginVencido();
        ActivityController<SelectorActivity> c = Robolectric.buildActivity(SelectorActivity.class).setup();
        esperar(600);
        assertEquals("[warmup, newSession, mayLaunchUrl " + Conta.PAGINA_DA_INNERSLOTH + "]", pedidos.toString());
        c.pause().resume();
        esperar(50);
        assertEquals("voltar para a tela não liga de novo", 3, pedidos.size());

        // o toque usa a sessão aquecida e vai para o navegador que está ligado
        c.get().findViewById(R.id.play_button).performClick();
        esperar(100);
        Intent aba = ultimoIntent(c.get());
        assertNotNull("a aba leva a sessão", aba.getExtras().getBinder("android.support.customtabs.extra.SESSION"));
        assertEquals(NAVEGADOR, aba.getPackage());
        c.pause().stop();
        assertTrue("com a aba na frente o navegador continua", soltos().isEmpty());

        // o ✓ chegou: solta
        Robolectric.buildActivity(ContaActivity.class, usarLogin("Fulano")).setup();
        assertEquals(1, soltos().size());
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
        assertNull("o link não abre login nem site", ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity());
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

    /** O botão e o link do convidado aparecem inteiros, sem rolar. */
    private static void assertTudoNaTela(Dialog folha) {
        android.graphics.Rect r = new android.graphics.Rect();
        for (int id : new int[]{R.id.login_folha_titulo, R.id.login_folha_desenho, R.id.login_folha_entrar, R.id.login_folha_convidado}) {
            View v = folha.findViewById(id);
            String nome = v.getResources().getResourceEntryName(id);
            assertTrue(nome + " fora da tela", v.getGlobalVisibleRect(r));
            assertEquals(nome + " cortado", v.getHeight(), r.height());
        }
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
        Intent ultimo = null;
        for (Intent i; (i = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity()) != null; ) ultimo = i;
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
        try {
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
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            throw new AssertionError(e);
        }
        Binder binder = new Binder();
        ICustomTabsService servico = (ICustomTabsService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ICustomTabsService.class}, (p, metodo, args) -> {
                    if (metodo.getName().equals("asBinder")) return binder;
                    if (metodo.getDeclaringClass() == Object.class) return metodo.getName().equals("hashCode") ? (Object) 1 : metodo.getName().equals("equals") ? (Object) (p == args[0]) : "servico";
                    String nome = metodo.getName().startsWith("newSession") ? "newSession" : metodo.getName();
                    pedidos.add(nome.equals("mayLaunchUrl") ? nome + " " + args[1] : nome);
                    return metodo.getReturnType() == boolean.class ? (Object) true : null;
                });
        binder.attachInterface(servico, "android.support.customtabs.ICustomTabsService");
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
        JSONObject corpo = new JSONObject().put("iss", "https://accounts.google.com").put("aud", Conta.CLIENTE_GOOGLE)
                .put("sub", "123").put("name", nome).put("exp", System.currentTimeMillis() / 1000 + 3600);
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
}
