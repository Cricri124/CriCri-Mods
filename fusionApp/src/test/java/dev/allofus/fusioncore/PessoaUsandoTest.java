package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.materialswitch.MaterialSwitch;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowPopupMenu;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadow.api.Shadow;
import java.util.concurrent.TimeUnit;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import dev.allofus.fusioncore.tools.Conta;
import dev.allofus.fusioncore.tools.Guia;

/**
 * CriCri Mods: people using the home screen, step by step, the way they would on the phone. Each test is one
 * person with one goal (first time, no game installed, signing in, signing out, a mod off, the quick icon).
 * Screens are saved as PNG in fusionApp/build/telas to look at the result without a phone.
 * Phone size like the CriCri's Xiaomi (720x1600 px, xhdpi).
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PessoaUsandoTest {
    private static final String JOGO = "com.innersloth.spacemafia";
    private static final File TELAS = new File("build/telas");

    private Context ctx;

    @Before
    public void preparar() {
        ctx = ApplicationProvider.getApplicationContext();
        TELAS.mkdirs();
        // the one-time shortcut tip has its own test; elsewhere it would sit over the screen being tested
        dev.allofus.fusioncore.tools.Atalho.marcarOferecido(ctx);
        // no network from the tests: the site check (ModsRemotos) waits 10 minutes after the "last" one
        ctx.getSharedPreferences("cricri_mods_remotos", Context.MODE_PRIVATE).edit()
                .putLong("ultima_verificacao", System.currentTimeMillis()).commit();
    }

    // ---------- people ----------

    /** First time: the guide walks through the four parts and never shows up again. */
    @Test
    public void primeiraVez_oGuiaExplicaATelaEDepoisSome() {
        instalarJogo("2026.11.3");
        ActivityController<SelectorActivity> app = abrirApp();
        Activity tela = app.get();
        assertTrue("o guia aparece na primeira vez", Guia.aberto(tela));

        // (22/12) três passos sobre a tela nova: o botão grande, CONTA e a janela. A Twitch saiu: a live é no YouTube
        String[] passos = {"guia-1-google", "guia-2-conta", "guia-3-fila"};
        String[] titulos = {"Entre com o Google", "Ligue a conta do CRICRI BR", "Jogue com o CriCri"};
        for (int i = 0; i < passos.length; i++) {
            esperar(400);
            foto(tela.getWindow().getDecorView(), passos[i]);
            assertTrue("o passo " + (i + 1) + " diz o que fazer", temTexto(tela.getWindow().getDecorView(), titulos[i]));
            assertFalse("convidado e sem o CRICRI BR: nada feito ainda", temTexto(tela.getWindow().getDecorView(), "Feito"));
            assertTrue("o guia diz em que passo está", temTexto(tela.getWindow().getDecorView(), (i + 1) + " de " + passos.length));
            Button botao = acharBotao(tela.getWindow().getDecorView(), i < passos.length - 1 ? "Próximo" : "Entendi");
            assertNotNull("o botão do passo " + (i + 1) + " existe", botao);
            botao.performClick();
        }
        esperar(100);
        assertFalse("o guia fecha no fim", Guia.aberto(tela));
        assertTrue(Guia.jaVisto(ctx));

        app.pause().stop().destroy();
        ActivityController<SelectorActivity> deNovo = abrirApp();
        assertFalse("na segunda vez o guia não volta", Guia.aberto(deNovo.get()));
    }

    /** Already logged in with Google: step 1 of the guide says "Feito"; the others do not. The "?" of the first screen opens it again. */
    @Test
    public void guiaDeNovo_oPassoJaFeitoApareceComoFeito() throws Exception {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + tokenFalso("Fulano", 3600)));
        Activity tela = abrirApp().get();
        assertFalse(Guia.aberto(tela));
        View ajuda = tela.findViewById(R.id.inicio_ajuda);
        assertEquals("Ajuda: como usar o app", ajuda.getContentDescription().toString());
        ajuda.performClick();
        esperar(400);
        assertTrue(Guia.aberto(tela));
        foto(tela.getWindow().getDecorView(), "guia-1-google-feito");
        assertTrue(temTexto(tela.getWindow().getDecorView(), "1 de 3 · Feito"));
        acharBotao(tela.getWindow().getDecorView(), "Próximo").performClick();
        esperar(400);
        assertTrue(temTexto(tela.getWindow().getDecorView(), "2 de 3"));
        assertFalse(temTexto(tela.getWindow().getDecorView(), "Feito"));
        acharBotao(tela.getWindow().getDecorView(), "Pular").performClick();
        esperar(100);
        assertFalse(Guia.aberto(tela));
    }

    /** Someone in a hurry skips the guide and plays right away. */
    @Test
    public void apressado_pulaOGuiaEJoga() {
        instalarJogo("2026.11.3");
        Activity tela = abrirApp().get();
        acharBotao(tela.getWindow().getDecorView(), "Pular").performClick();
        esperar(100);
        assertFalse(Guia.aberto(tela));
        tela.findViewById(R.id.inicio_jogar).performClick();
        esperar(100);
        Intent proxima = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        Dialog dialogo = ShadowDialog.getLatestDialog();
        assertTrue("JOGAR abre o jogo (ou pede o arquivo de metadados do FusionCore)",
                (proxima != null && proxima.getComponent() != null
                        && proxima.getComponent().getClassName().equals(BootstrapActivity.class.getName()))
                        || (dialogo != null && dialogo.isShowing()));
    }

    /** Without Among Us, the one action is installing it, and the screen says why. */
    @Test
    public void semAmongUs_oBotaoViraInstalar() {
        Guia.marcarVisto(ctx);
        Activity tela = abrirApp().get();
        foto(tela.getWindow().getDecorView(), "sem-jogo");
        assertEquals(View.GONE, tela.findViewById(R.id.play_button).getVisibility());
        assertEquals(View.VISIBLE, tela.findViewById(R.id.install_game_button).getVisibility());
        assertEquals("INSTALAR O AMONG US", texto(tela, R.id.inicio_jogar_outra));
        assertEquals("Instale o Among Us pela Play Store e volte aqui.", texto(tela, R.id.inicio_texto));
        assertEquals(ctx.getString(R.string.resumo_sem_jogo), texto(tela, R.id.jogar_resumo));
    }

    /** A guest signs in: the app explains the steps, opens Google, receives the shared page and shows the name. */
    @Test
    public void convidado_entraComOGoogle_ePassaAJogarComOSeuNome() throws Exception {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        ActivityController<SelectorActivity> app = abrirApp();
        Activity tela = app.get();
        tela.findViewById(R.id.nav_conta).performClick();
        esperar(100);
        foto(tela.getWindow().getDecorView(), "home-convidado");
        assertEquals("Entrar", ((Button) tela.findViewById(R.id.conta_entrar)).getText().toString());
        assertTrue(texto(tela, R.id.jogar_resumo).startsWith("Convidado · "));
        assertEquals("o botão grande diz o próximo passo", "ENTRAR COM O GOOGLE", texto(tela, R.id.play_button));
        assertEquals("JOGO: certo", tela.findViewById(R.id.inicio_luz_jogo).getContentDescription().toString());

        // (21/12) first "Entrar": the sheet with the 3 steps (the step people miss is the ✓)
        tela.findViewById(R.id.conta_entrar).performClick();
        esperar(100);
        Dialog como = ShadowDialog.getLatestDialog();
        assertNotNull(como);
        assertTrue(como.isShowing());
        assertEquals("Entrar no jogo", ((TextView) como.findViewById(R.id.login_folha_titulo)).getText().toString());
        assertEquals("pela conta não há jogo para abrir como convidado", View.GONE, como.findViewById(R.id.login_folha_convidado).getVisibility());
        foto(como.getWindow().getDecorView(), "dialogo-como-entrar");
        como.findViewById(R.id.login_folha_entrar).performClick();
        esperar(100);
        Intent google = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertNotNull("abre o navegador", google);
        assertEquals(Intent.ACTION_VIEW, google.getAction());
        if (Conta.pelaPaginaDaInnersloth()) {
            // (07/12) Stable (Play): a página oficial da Innersloth, sem link do Google montado pelo app
            assertEquals(Conta.PAGINA_DA_INNERSLOTH, google.getDataString());
        } else {
            assertTrue(google.getDataString().startsWith("https://accounts.google.com/o/oauth2/v2/auth?client_id=229679017402-kjalm"));
            assertTrue("a primeira vez mostra a lista de contas", google.getDataString().contains("prompt=select_account"));
        }

        // the browser shares Innersloth's page to the app
        Intent compartilhado = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Among Us Account Management https://accounts.innersloth.com/?store=google&token="
                        + tokenFalso("Jogador Teste", 3600));
        ActivityController<ContaActivity> conta = Robolectric.buildActivity(ContaActivity.class, compartilhado).setup();
        assertEquals("Entrou como Jogador Teste", ((TextView) conta.get().findViewById(R.id.entrou_titulo)).getText().toString());
        assertEquals("veio da conta: volta para o app", "Voltando para o app…", ((TextView) conta.get().findViewById(R.id.entrou_texto)).getText().toString());
        esperar(ContaActivity.LER_MS + 100);
        assertTrue("a tela Entrou fecha sozinha", conta.get().isFinishing());
        Conta.Login login = Conta.carregar(ctx);
        assertNotNull(login);
        assertEquals("Jogador Teste", login.nome);

        // back on the home screen
        app.pause().resume();
        esperar(100);
        foto(tela.getWindow().getDecorView(), "home-logado");
        assertTrue(texto(tela, R.id.conta_status).startsWith("Entrou com o Google · vale até"));
        assertTrue(texto(tela, R.id.jogar_resumo).startsWith("Jogador Teste · "));
        assertTrue(texto(tela, R.id.jogar_resumo).endsWith("falta ligar o CRICRI BR"));
        assertEquals("JOGAR\na conta CRICRI BR liga sozinha", texto(tela, R.id.play_button));
        tela.findViewById(R.id.nav_inicio).performClick();
        // (22/12, 40208) entrou com o Google: nada falta antes de jogar (a conta do CRICRI BR liga sozinha na sala)
        assertEquals("a primeira tela diz que pode jogar", "PODE JOGAR!", texto(tela, R.id.inicio_titulo));
        assertEquals("Jogador Teste", texto(tela, R.id.inicio_conta_sub));

        // the next "Entrar de novo" goes straight to the same account (no list)
        if (Conta.pelaPaginaDaInnersloth()) {
            assertEquals("Stable: sempre a página da Innersloth", Conta.PAGINA_DA_INNERSLOTH, Conta.linkLogin(ctx));
        } else {
            assertTrue(Conta.linkLogin(ctx).contains("login_hint=123"));
            assertFalse(Conta.linkLogin(ctx).contains("prompt=select_account"));
        }
    }

    /** Login expired, JOGAR: no question, the login tab with the ✓ button opens by itself; one tap on it and the game starts. */
    @Test
    public void loginVencido_jogar_renovaComUmToqueEEntraNoJogo() throws Exception {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + tokenFalso("Fulano", 3600)));
        Conta.esquecerPedidoDeLogin(ctx);
        Conta.arquivo(ctx).delete();   // expired: the account is remembered, the token is gone
        SelectorActivity tela = abrirApp().get();
        Dialog antes = ShadowDialog.getLatestDialog();

        tela.findViewById(R.id.play_button).performClick();
        esperar(100);
        Dialog depoisDoJogar = ShadowDialog.getLatestDialog();
        assertTrue("sem pergunta: vai direto pra aba",
                depoisDoJogar == antes || depoisDoJogar == null || !depoisDoJogar.isShowing());

        // the login tab: the same account, with the ✓ button that comes back to ContaActivity
        Intent aba = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertNotNull("abre o login", aba);
        assertEquals(Intent.ACTION_VIEW, aba.getAction());
        assertTrue(aba.getDataString(), Conta.pelaPaginaDaInnersloth()
                ? Conta.PAGINA_DA_INNERSLOTH.equals(aba.getDataString()) : aba.getDataString().contains("login_hint=123"));
        assertTrue("é uma aba do navegador (Custom Tab)", aba.getExtras().containsKey("android.support.customtabs.extra.SESSION"));
        android.os.Bundle botao = aba.getBundleExtra("android.support.customtabs.extra.ACTION_BUTTON_BUNDLE");
        assertNotNull("tem o botão ✓", botao);
        assertEquals("Usar este login", botao.getString("android.support.customtabs.customaction.DESCRIPTION"));
        assertNotNull(botao.getParcelable("android.support.customtabs.customaction.PENDING_INTENT"));

        // the ✓: the browser sends the page's address to ContaActivity
        Intent usar = new Intent(Conta.ACAO_USAR).setData(android.net.Uri.parse(
                "https://accounts.innersloth.com/?store=google&token=" + tokenFalso("Fulano", 3600)));
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);   // senão a animação da barra adianta o relógio do teste sozinha
        ActivityController<ContaActivity> conta = Robolectric.buildActivity(ContaActivity.class, usar).setup();
        assertEquals("Entrou como Fulano", ((TextView) conta.get().findViewById(R.id.entrou_titulo)).getText().toString());
        assertEquals("Abrindo o Among Us…", ((TextView) conta.get().findViewById(R.id.entrou_texto)).getText().toString());
        assertFalse("dá tempo de ler", conta.get().isFinishing());
        esperar(ContaActivity.LER_MS + 100);
        assertTrue(conta.get().isFinishing());
        assertTrue(Conta.carregar(ctx).valido());
        Intent depois = ((ShadowActivity) Shadow.extract(conta.get())).getNextStartedActivity();
        assertEquals(SelectorActivity.class.getName(), depois.getComponent().getClassName());
        assertTrue("fecha a aba (tarefa limpa)", (depois.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0);
        assertTrue("e já entra no jogo", depois.getBooleanExtra(SelectorActivity.EXTRA_JOGAR_AGORA, false));
    }

    /** He closed the login tab without the ✓: the next JOGAR asks (with "Jogar como convidado") instead of reopening it. */
    @Test
    public void loginVencido_abaLargada_jogarPerguntaEDeixaJogarComoConvidado() throws Exception {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + tokenFalso("Fulano", 3600)));
        Conta.arquivo(ctx).delete();
        SelectorActivity tela = abrirApp().get();

        tela.findViewById(R.id.play_button).performClick();   // 1st: the tab opens by itself
        esperar(100);
        Intent aba = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertNotNull(aba);
        assertEquals(Intent.ACTION_VIEW, aba.getAction());
        while (((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity() != null) { /* forget what started before */ }

        tela.findViewById(R.id.play_button).performClick();   // back without the ✓: now it asks
        esperar(100);
        Dialog pergunta = ShadowDialog.getLatestDialog();
        assertNotNull(pergunta);
        assertTrue(pergunta.isShowing());
        assertEquals("Renovar o login do jogo", ((TextView) pergunta.findViewById(R.id.login_folha_titulo)).getText().toString());
        assertEquals(View.VISIBLE, pergunta.findViewById(R.id.login_folha_convidado).getVisibility());
        assertTrue(temTexto(pergunta.getWindow().getDecorView(), "Jogar como convidado"));
        assertTrue("diz o que o convidado perde", temTexto(pergunta.getWindow().getDecorView(), "não entra nas salas do CriCri"));
        assertEquals("voltou sem o ✓: mostra o outro jeito", View.VISIBLE, pergunta.findViewById(R.id.login_folha_dica).getVisibility());
        assertNull("não reabre a aba sozinha", ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity());
    }

    /** (06/12) After 3 long game sessions, back on the home screen: one plain question (no stars, no reward); "Avaliar" opens the
     *  app's Play page; the next return does not ask again. "Avaliar na Play Store" is always in "Sobre o app". */
    @Test
    public void tresPartidasLongas_pedeAvaliacaoUmaVez() {
        org.junit.Assume.assumeTrue(dev.allofus.fusioncore.tools.PedidoDeAvaliacao.daPlay());
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        ctx.getSharedPreferences("cricri_avaliacao", Context.MODE_PRIVATE).edit().putInt("sessoes_boas", 3).commit();
        ActivityController<SelectorActivity> c = abrirApp();
        SelectorActivity tela = c.get();
        Dialog pergunta = ShadowDialog.getLatestDialog();
        assertNotNull(pergunta);
        assertTrue(pergunta.isShowing());
        View d = pergunta.getWindow().getDecorView();
        assertTrue(temTexto(d, "Avaliar o CriCri Mods?"));
        assertFalse("sem pedir 5 estrelas", temTexto(d, "estrela"));
        assertFalse("sem recompensa", temTexto(d, "ganhe") || temTexto(d, "grátis"));
        foto(d, "pedido-de-avaliacao");
        ((androidx.appcompat.app.AlertDialog) pergunta).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        esperar(100);
        Intent loja = ((ShadowActivity) Shadow.extract(tela)).getNextStartedActivity();
        assertNotNull(loja);
        assertEquals("market://details?id=" + ctx.getPackageName(), loja.getDataString());

        // back again: no second ask (30 days)
        c.pause().resume();
        esperar(800);
        assertTrue("não pergunta de novo", ShadowDialog.getLatestDialog() == pergunta);

        tela.findViewById(R.id.inicio_op_sobre).performClick();
        esperar(100);
        assertEquals(View.VISIBLE, ShadowDialog.getLatestDialog().findViewById(R.id.avaliar_link).getVisibility());
    }

    /** (23/12) Quem começa do zero: o atalho não aparece antes da primeira partida por aqui, nem por cima do login. */
    @Test
    public void doZero_oAtalhoEsperaAPrimeiraPartida() {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        ctx.getSharedPreferences("cricri_atalho", Context.MODE_PRIVATE).edit().clear().commit();
        ShadowDialog.reset();
        org.robolectric.android.controller.ActivityController<SelectorActivity> c = abrirApp();
        esperar(800);
        c.pause().resume();
        esperar(800);
        assertNull("um pedido por vez", ShadowDialog.getLatestDialog());
        assertFalse(dev.allofus.fusioncore.tools.Atalho.jaOferecido(ctx));

        dev.allofus.fusioncore.tools.Atalho.marcarJogou(ctx);
        c.pause().resume();
        esperar(800);
        Dialog dica = ShadowDialog.getLatestDialog();
        assertNotNull("jogou: agora serve", dica);
        assertTrue(temTexto(dica.getWindow().getDecorView(), "selo MOD"));
    }

    /** Opens the plain game by habit: after the first game through the app, it offers the "Among Us mods" shortcut once; it opens the
     *  game with the mods and carries the MOD badge on the game's own icon. */
    @Test
    public void costume_ofereceOAtalhoComSeloMod() {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        ctx.getSharedPreferences("cricri_atalho", Context.MODE_PRIVATE).edit().clear().commit();
        dev.allofus.fusioncore.tools.Atalho.marcarJogou(ctx);
        SelectorActivity tela = abrirApp().get();
        esperar(800);
        Dialog dica = ShadowDialog.getLatestDialog();
        assertNotNull(dica);
        assertTrue(temTexto(dica.getWindow().getDecorView(), "selo MOD"));
        foto(dica.getWindow().getDecorView(), "dica-atalho");
        ((androidx.appcompat.app.AlertDialog) dica).getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        esperar(100);

        android.content.pm.ShortcutManager sm = ctx.getSystemService(android.content.pm.ShortcutManager.class);
        android.content.pm.ShortcutInfo atalho = null;
        for (android.content.pm.ShortcutInfo s : sm.getPinnedShortcuts()) if (s.getId().equals("among_us_mods")) atalho = s;
        assertNotNull("pediu o atalho na tela inicial", atalho);
        // (08/12) no APK do site (CriCri Mods BETA) o atalho diz BETA, para não ficar igual ao do app da Play instalado junto
        assertEquals("site".equals(BuildConfig.CANAL) ? "Among Us BETA" : "Among Us (mod)", atalho.getShortLabel().toString());
        assertEquals(EntradaRapidaActivity.class.getName(), atalho.getIntent().getComponent().getClassName());
        // only once
        assertTrue(dev.allofus.fusioncore.tools.Atalho.jaOferecido(ctx));
        tela.findViewById(R.id.inicio_mais).performClick();
        assertEquals("o Robolectric prende na hora: a linha só some quando o app volta para a tela", View.VISIBLE,
                tela.findViewById(R.id.inicio_op_atalho).getVisibility());
    }

    /** Sharing the error page (Google account that never played) explains what is missing. */
    @Test
    public void loginQueNinguemPediu_eRecusado() {
        Intent compartilhado = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "https://accounts.innersloth.com/?store=google&token=a.b.c");
        Robolectric.buildActivity(ContaActivity.class, compartilhado).setup();
        esperar(100);
        Dialog erro = ShadowDialog.getLatestDialog();
        assertNotNull(erro);
        assertTrue(temTexto(erro.getWindow().getDecorView(), "toque em Entrar"));
        assertNull(Conta.carregar(ctx));
    }

    @Test
    public void paginaDeErro_explicaQueAContaNaoTemAmongUs() {
        ctx.getSharedPreferences("cricri_login_pedido", android.content.Context.MODE_PRIVATE).edit().putLong("em", System.currentTimeMillis()).commit();
        Intent compartilhado = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "https://accounts.innersloth.com/merge-error");
        Robolectric.buildActivity(ContaActivity.class, compartilhado).setup();
        esperar(100);
        Dialog erro = ShadowDialog.getLatestDialog();
        assertNotNull(erro);
        assertTrue(temTexto(erro.getWindow().getDecorView(), "ainda não tem conta do Among Us"));
        foto(erro.getWindow().getDecorView(), "dialogo-erro-sem-among-us");
        assertNull(Conta.carregar(ctx));
    }

    /** Signing out from the account menu goes back to guest and forgets the account. */
    @Test
    public void sairPeloMenu_voltaAConvidado() throws Exception {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + tokenFalso("Fulano", 3600)));
        Activity tela = abrirApp().get();
        tela.findViewById(R.id.nav_conta).performClick();
        esperar(100);
        assertTrue(texto(tela, R.id.jogar_resumo).startsWith("Fulano · "));

        tela.findViewById(R.id.conta_trocar).performClick();
        PopupMenu menu = ShadowPopupMenu.getLatestPopupMenu();
        assertNotNull(menu);
        ((ShadowPopupMenu) Shadow.extract(menu)).getOnMenuItemClickListener().onMenuItemClick(menu.getMenu().findItem(3));
        esperar(100);
        assertTrue(texto(tela, R.id.jogar_resumo).startsWith("Convidado · "));
        assertEquals("a primeira tela também", "sem conta", texto(tela, R.id.inicio_conta_sub));
        assertNull(Conta.nomeLembrado(ctx));
        // fora da Play: a lista de contas de novo; na Play (07/12): sempre a página da Innersloth
        assertTrue(Conta.linkLogin(ctx), Conta.pelaPaginaDaInnersloth()
                ? Conta.PAGINA_DA_INNERSLOTH.equals(Conta.linkLogin(ctx)) : Conta.linkLogin(ctx).contains("prompt=select_account"));
    }

    /** Turning mods off shows up in the line above JOGAR. (06/12) The "Sempre ligado" ones on the list count too: they run. */
    @Test
    public void desligarOMod_aparecaNoResumo() {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        Activity tela = abrirApp().get();
        tela.findViewById(R.id.nav_mods).performClick();
        esperar(100);
        LinearLayout lista = tela.findViewById(R.id.mods_list);
        java.util.List<MaterialSwitch> chaves = new java.util.ArrayList<>();
        int sempre = 0;
        for (int i = 0; i < lista.getChildCount(); i++) {
            View linha = lista.getChildAt(i);
            MaterialSwitch s = linha.findViewById(R.id.mod_switch);
            if (s != null && s.getVisibility() == View.VISIBLE) chaves.add(s);
            TextView fixo = linha.findViewById(R.id.mod_sempre);
            // "Sempre ligado" runs; the Oficina's "Em breve" uses the same label and does not
            if (fixo != null && fixo.getVisibility() == View.VISIBLE && "Sempre ligado".contentEquals(fixo.getText())) sempre++;
        }
        assertTrue("Replay e Servidor têm chave", chaves.size() >= 2);
        assertTrue("Otimização e Login: Sempre ligado", sempre >= 2);
        assertEquals(resumo(chaves.size() + sempre), texto(tela, R.id.jogar_resumo).replaceFirst("^.* · ", ""));
        chaves.get(0).performClick();
        esperar(50);
        assertEquals(resumo(chaves.size() - 1 + sempre), texto(tela, R.id.jogar_resumo).replaceFirst("^.* · ", ""));
        for (MaterialSwitch s : chaves) if (s.isChecked()) s.performClick();
        esperar(50);
        assertEquals("só os que não desligam", resumo(sempre), texto(tela, R.id.jogar_resumo).replaceFirst("^.* · ", ""));
        foto(tela.getWindow().getDecorView(), "home-sem-mods");
    }

    private static String resumo(int ligados) {
        return ligados == 0 ? "sem mods" : ligados == 1 ? "1 mod ligado" : ligados + " mods ligados";
    }

    // the version of the mod that ships in the app (assets/mods/mods.json)
    private String versaoNoApp(String id) throws Exception {
        try (java.io.InputStream in = ctx.getAssets().open("mods/mods.json")) {
            org.json.JSONArray mods = new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getJSONArray("mods");
            for (int i = 0; i < mods.length(); i++) {
                if (id.equals(mods.getJSONObject(i).getString("id"))) return mods.getJSONObject(i).getString("version");
            }
        }
        throw new AssertionError("sem o mod " + id);
    }

    private static View linha(LinearLayout lista, String nome) {
        for (int i = 0; i < lista.getChildCount(); i++) {
            View v = lista.getChildAt(i);
            if (nome.equals(((TextView) v.findViewById(R.id.mod_name)).getText().toString())) return v;
        }
        throw new AssertionError("sem a linha " + nome);
    }

    /** Curious: taps a mod to see what it does, who made it and the version; turns it off right there. */
    @Test
    public void tocarNoMod_mostraOQueEleFaz() throws Exception {
        String versao = versaoNoApp("com.cricri.replay");
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        SelectorActivity tela = abrirApp().get();
        tela.findViewById(R.id.nav_mods).performClick();
        esperar(100);
        LinearLayout lista = tela.findViewById(R.id.mods_list);
        assertTrue(lista.getChildCount() >= 4);
        View replay = lista.getChildAt(0);
        assertEquals("CriCri Replay", ((TextView) replay.findViewById(R.id.mod_name)).getText().toString());
        assertEquals("CriCri · v" + versao, ((TextView) replay.findViewById(R.id.mod_autor)).getText().toString());
        linha(lista, "Servidor CRICRI BR");
        // the ones that are part of the app: no switch, "Sempre ligado"
        View otimizacao = linha(lista, "Otimização");
        assertEquals(View.GONE, otimizacao.findViewById(R.id.mod_switch).getVisibility());
        assertEquals(View.VISIBLE, otimizacao.findViewById(R.id.mod_sempre).getVisibility());
        foto(tela.getWindow().getDecorView(), "home-mods");

        replay.performClick();
        esperar(300);
        Dialog folha = tela.ultimaFolha;
        assertNotNull(folha);
        assertTrue(folha.isShowing());
        assertEquals("por CriCri · versão " + versao, ((TextView) folha.findViewById(R.id.sheet_autor)).getText().toString());
        assertTrue(((LinearLayout) folha.findViewById(R.id.sheet_itens)).getChildCount() >= 3);
        assertTrue(temTexto(folha.getWindow().getDecorView(), "Replays"));
        assertTrue(temTexto(folha.getWindow().getDecorView(), "Conferido no Among Us 2026.12.1"));
        foto(folha.findViewById(R.id.sheet_nome).getRootView(), "detalhes-replay");

        // the sheet's switch is the row's: off here = off in the list and in the line above JOGAR
        MaterialSwitch chave = folha.findViewById(R.id.sheet_chave);
        assertTrue(chave.isChecked());
        String antes = texto(tela, R.id.jogar_resumo);
        chave.performClick();
        esperar(50);
        assertFalse(((MaterialSwitch) replay.findViewById(R.id.mod_switch)).isChecked());
        assertFalse("o resumo acompanha", antes.equals(texto(tela, R.id.jogar_resumo)));
        folha.dismiss();

        otimizacao.performClick();
        esperar(300);
        Dialog outra = tela.ultimaFolha;
        assertTrue(temTexto(outra.getWindow().getDecorView(), "Faz parte do app"));
        assertEquals(View.GONE, outra.findViewById(R.id.sheet_chave).getVisibility());
        foto(outra.findViewById(R.id.sheet_nome).getRootView(), "detalhes-otimizacao");
    }

    /** A game update the mod wasn't checked on: the MODS light turns yellow. */
    @Test
    public void jogoAtualizado_avisaQueOModNaoFoiConferido() {
        instalarJogo("2027.1.1");
        Guia.marcarVisto(ctx);
        EntradaRapidaActivity.preferirConvidado(ctx);   // com um passo faltando, a tela fala do passo; o aviso do mod vem depois
        Activity tela = abrirApp().get();
        assertEquals("MODS: falta", tela.findViewById(R.id.inicio_luz_mods).getContentDescription().toString());
        foto(tela.getWindow().getDecorView(), "home-jogo-atualizado");
    }

    /** "Jogar com mods" icon, nothing to ask: straight into the launch. */
    @Test
    public void iconeRapido_semNadaPraPerguntar_vaiDiretoProJogo() {
        instalarJogo("2026.11.3");
        Activity rapida = Robolectric.buildActivity(EntradaRapidaActivity.class).setup().get();
        Intent proxima = ((ShadowActivity) Shadow.extract(rapida)).getNextStartedActivity();
        assertNotNull(proxima);
        assertEquals(SelectorActivity.class.getName(), proxima.getComponent().getClassName());
        assertTrue(proxima.getBooleanExtra(SelectorActivity.EXTRA_JOGAR_AGORA, false));
    }

    /** "Jogar com mods" icon with an expired login of an account the person uses: the login tab opens by itself;
     *  after a tab left without the ✓, it asks first (with "Jogar como convidado"). */
    @Test
    public void iconeRapido_loginVencido_abreALoginSozinhoEDepoisPergunta() throws Exception {
        instalarJogo("2026.11.3");
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + tokenFalso("Fulano", 3600)));
        Conta.arquivo(ctx).delete();   // the token is gone (expired), the account is remembered
        Activity primeira = Robolectric.buildActivity(EntradaRapidaActivity.class).setup().get();
        esperar(100);
        Intent aba = ((ShadowActivity) Shadow.extract(primeira)).getNextStartedActivity();
        assertNotNull("abre a aba do login sozinho", aba);
        assertEquals(Intent.ACTION_VIEW, aba.getAction());
        assertTrue(aba.getDataString(), Conta.pelaPaginaDaInnersloth()
                ? Conta.PAGINA_DA_INNERSLOTH.equals(aba.getDataString()) : aba.getDataString().contains("login_hint=123"));
        assertTrue(primeira.isFinishing());

        Robolectric.buildActivity(EntradaRapidaActivity.class).setup();   // came back without the ✓
        esperar(100);
        Dialog pergunta = ShadowDialog.getLatestDialog();
        assertNotNull(pergunta);
        assertEquals("Renovar o login do jogo", ((TextView) pergunta.findViewById(R.id.login_folha_titulo)).getText().toString());
        assertEquals(View.VISIBLE, pergunta.findViewById(R.id.login_folha_convidado).getVisibility());
        foto(pergunta.getWindow().getDecorView(), "folha-icone-login-vencido");
    }

    /** Small phone: the main labels fit (no "..." on JOGAR or on the account button). */
    @Test
    @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    public void celularPequeno_osTextosCabem() throws Exception {
        instalarJogo("2026.11.3");
        Guia.marcarVisto(ctx);
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + tokenFalso("Nome Bem Comprido Da Silva", 3600)));
        Conta.arquivo(ctx).delete();
        Activity tela = abrirApp().get();
        esperar(50);
        foto(tela.getWindow().getDecorView(), "celular-pequeno");
        tela.findViewById(R.id.nav_conta).performClick();
        esperar(100);
        assertCabe(tela.findViewById(R.id.play_button));
        assertCabe(tela.findViewById(R.id.conta_entrar));
        // the name/status column must keep a readable width (it was squeezed to one word per line by the button)
        float dp = tela.getResources().getDisplayMetrics().density;
        assertTrue("status da conta espremido", tela.findViewById(R.id.conta_status).getWidth() >= 160 * dp);
        assertTrue("status da conta em linhas demais", ((TextView) tela.findViewById(R.id.conta_status)).getLineCount() <= 3);
    }

    // ---------- helpers ----------

    private ActivityController<SelectorActivity> abrirApp() {
        ActivityController<SelectorActivity> c = Robolectric.buildActivity(SelectorActivity.class).setup();
        esperar(600);   // the guide waits ~450 ms for the layout
        return c;
    }

    private void instalarJogo(String versao) {
        PackageInfo pi = new PackageInfo();
        pi.packageName = JOGO;
        pi.versionName = versao;
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = JOGO;
        ai.sourceDir = "/nao/existe.apk";
        pi.applicationInfo = ai;
        ((ShadowPackageManager) Shadow.extract(ctx.getPackageManager())).installPackage(pi);
    }

    // A JWT with Google's claims for Among Us's client (signature is fake: only Epic checks it, not the app).
    private static String tokenFalso(String nome, long segundos) throws Exception {
        JSONObject cab = new JSONObject().put("alg", "RS256").put("typ", "JWT");
        JSONObject corpo = new JSONObject().put("iss", "https://accounts.google.com").put("aud", Conta.CLIENTE_GOOGLE)
                .put("sub", "123").put("name", nome).put("exp", System.currentTimeMillis() / 1000 + segundos);
        int f = Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP;
        return Base64.encodeToString(cab.toString().getBytes(StandardCharsets.UTF_8), f) + "."
                + Base64.encodeToString(corpo.toString().getBytes(StandardCharsets.UTF_8), f) + ".assinaturafalsa";
    }

    private static void esperar(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    private static String texto(Activity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    private static boolean temTexto(View v, String parte) {
        if (v instanceof TextView && ((TextView) v).getText().toString().contains(parte)) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (temTexto(g.getChildAt(i), parte)) return true;
        }
        return false;
    }

    private static Button acharBotao(View v, String texto) {
        if (v instanceof Button && ((Button) v).getText().toString().equals(texto) && v.isShown()) return (Button) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                Button b = acharBotao(g.getChildAt(i), texto);
                if (b != null) return b;
            }
        }
        return null;
    }

    private static void assertCabe(Button b) {
        assertNotNull(b.getLayout());
        for (int i = 0; i < b.getLayout().getLineCount(); i++) {
            assertEquals("\"" + b.getText() + "\" cortado com ...", 0, b.getLayout().getEllipsisCount(i));
        }
        // (21/12) o JOGAR pode ter a linha pequena de baixo ("e ligar a conta do CRICRI BR"); quebra fora dela é defeito
        assertEquals("\"" + b.getText() + "\" quebrou de linha", b.getText().toString().split("\n").length, b.getLayout().getLineCount());
    }

    // The view as the phone would draw it, saved as PNG.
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
                b.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        } catch (Exception e) {
            System.out.println("foto " + nome + ": " + e);
        }
    }
}
