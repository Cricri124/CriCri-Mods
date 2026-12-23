package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.text.Layout;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ScrollView;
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
import org.robolectric.shadows.ShadowConnectivityManager;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPackageManager;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.inicio.DesenhoDoMenu;
import dev.allofus.fusioncore.inicio.EstadoDoInicio;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Situacao;
import dev.allofus.fusioncore.inicio.TelaInicial;
import dev.allofus.fusioncore.tools.Atalho;
import dev.allofus.fusioncore.tools.CentralDeAvisos;
import dev.allofus.fusioncore.tools.CentralDeAvisosTest;
import dev.allofus.fusioncore.tools.Conta;
import dev.allofus.fusioncore.tools.ContaVisualDeTeste;
import dev.allofus.fusioncore.tools.FilaDeTeste;
import dev.allofus.fusioncore.tools.Guia;
import dev.allofus.fusioncore.tools.ModsManager;

/**
 * (22/12, folha 1 aprovada pelo CriCri) A primeira tela nova: cada situação, cada toque, celular pequeno, letra a 150%, deitado, claro e
 * escuro, leitor de tela. As fotos vão para build/telas/inicio-CANAL; as "igual-*" têm o tamanho do desenho aprovado (360 dp de largura,
 * 3 pontos por dp, sem as barras do Android: 77 px em cima e 54 embaixo), para a folha lado a lado.
 *
 * O ícone do Among Us não mora aqui: no celular ele vem do jogo instalado. Nos testes é um quadrado de cor; com CRICRI_ICONE_DO_JOGO
 * apontando para um PNG de fora do projeto, as fotos usam esse PNG.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35, qualifiers = "w360dp-h756dp-port-xxhdpi",
        shadows = {FilaDeTeste.SemRede.class, CentralDeAvisosTest.ServidorDeTeste.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TelaInicialTest {
    private static final String JOGO = "com.innersloth.spacemafia";
    private static final String DEITADO = "w800dp-h342dp-land-xxhdpi", PEQUENO = "w320dp-h568dp-port-xhdpi",
            PEQUENO_DEITADO = "w568dp-h320dp-land-xhdpi",
            /** O Redmi da prova deitado: 1640 x 720 a 320 dpi, menos as barras do Android = 820 x 310 dp. */
            REDMI_DEITADO = "w820dp-h310dp-land-xhdpi", REDMI_EM_PE = "w360dp-h770dp-port-xhdpi";
    private static final String ABERTA = "[{\"id\":\"7\",\"nick\":\"CriCri\",\"aoVivo\":true,\"filaAberta\":true,\"pausada\":false,\"naFila\":20,"
            + "\"url\":\"https://www.youtube.com/watch?v=abc\"}]";
    private static final String EM_PAUSA = "[{\"id\":\"7\",\"nick\":\"CriCri\",\"aoVivo\":true,\"filaAberta\":false,\"pausada\":true,\"naFila\":20}]";
    private static final String ESTOU = "[{\"id\":\"7\",\"nick\":\"CriCri\",\"aoVivo\":true,\"filaAberta\":true,\"pausada\":false,\"naFila\":20,"
            + "\"euNaFila\":true}]";
    private static final File TELAS = new File("build/telas/inicio-" + BuildConfig.CANAL);

    private Context ctx;

    @Before
    public void preparar() {
        ctx = ApplicationProvider.getApplicationContext();
        TELAS.mkdirs();
        BoasVindasActivity.marcarAceito(ctx);
        FilaDeTeste.semRede(ctx, true);
        Atalho.marcarOferecido(ctx);
        Guia.marcarVisto(ctx);
        FilaDeTeste.limpar();
        FolhaDoLogin.ultima = null;
    }

    @After
    public void limpar() {
        FilaDeTeste.semRede(ctx, false);
        ContaVisualDeTeste.limpar();
        FilaDeTeste.limpar();
    }

    // ------------------------------------------------------------------ as nove situações

    /** (23/12) NÃO SEI O QUE FAZER abre o vídeo na parte do passo em que a pessoa está; depois de aberto uma vez, vira uma linha fina. */
    @Test
    public void tutorial() throws Exception {
        instalarJogo();
        SelectorActivity tela = abrir();
        assertEquals("NÃO SEI O QUE FAZER", texto(tela, R.id.inicio_tutorial_titulo));
        assertEquals("O vídeo abre na parte de entrar com o Google.", texto(tela, R.id.inicio_tutorial_sub));
        assertEquals("MAIS OPÇÕES não repete em pé", View.GONE, tela.findViewById(R.id.inicio_op_tutorial).getVisibility());
        conferir(tela, "tutorial-novo");
        tela.findViewById(R.id.inicio_tutorial).performClick();
        esperar();
        assertEquals(BuildConfig.SITE_URL + "/tutorial?parte=login", sombra(tela).getNextStartedActivity().getDataString());
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_tutorial_sub).getVisibility());
        conferir(tela, "tutorial-visto");
        tela.finish();
        assertEquals("continua fino", View.GONE, abrir().findViewById(R.id.inicio_tutorial_sub).getVisibility());
    }

    /** (23/12) Cada mod abre a parte dele no vídeo. */
    @Test
    public void tutorial_cadaModTemASuaParte() throws Exception {
        assertEquals("mod-replay", Tutorial.doMod("com.cricri.replay"));
        SelectorActivity tela = abrirPronto();
        tela.findViewById(R.id.inicio_mods).performClick();
        esperar();
        android.widget.LinearLayout lista = tela.findViewById(R.id.mods_list);
        lista.getChildAt(0).performClick();
        esperar();
        View folha = tela.ultimaFolha.findViewById(R.id.sheet_video);
        folha.performClick();
        assertTrue(sombra(tela).getNextStartedActivity().getDataString().startsWith(BuildConfig.SITE_URL + "/tutorial?parte=mod-"));
    }

    @Test
    public void tutorial_cadaPassoTemASuaParte() {
        java.util.Set<String> partes = new java.util.HashSet<>(java.util.Arrays.asList("instalar", "login", "link", "conta", "mods", "jogar", "fila"));
        for (Situacao s : Situacao.values()) assertTrue(s.name(), partes.contains(Tutorial.parte(s)));
        assertEquals("instalar", Tutorial.parte(Situacao.SEM_JOGO));
        assertEquals("conta", Tutorial.parte(Situacao.FALTA_CONTA_BR));
        assertEquals("jogar", Tutorial.parte(Situacao.PRONTO));
        assertEquals("fila", Tutorial.parte(Situacao.FILA_ABERTA));
    }

    @Test @Config(qualifiers = DEITADO)
    public void tutorialDeitado() throws Exception {
        instalarJogo();
        SelectorActivity tela = abrir();
        tela.findViewById(R.id.inicio_mais).performClick();
        esperar();
        assertEquals(View.VISIBLE, tela.findViewById(R.id.inicio_op_tutorial).getVisibility());
        tela.findViewById(R.id.inicio_op_tutorial).performClick();
        assertEquals(BuildConfig.SITE_URL + "/tutorial?parte=login", sombra(tela).getNextStartedActivity().getDataString());
    }

    @Test
    public void primeiraVez() throws Exception {
        instalarJogo();
        SelectorActivity tela = abrir();
        assertEquals(Situacao.PRIMEIRA_VEZ, tela.inicio.estado().situacao);
        assertEquals("FALTA 1 PASSO", texto(tela, R.id.inicio_titulo));
        assertEquals("Entre com a sua conta do Google. Depois é só jogar.", texto(tela, R.id.inicio_texto));
        assertEquals("ENTRAR COM O GOOGLE", texto(tela, R.id.inicio_jogar_outra));
        assertEquals("Jogar sem conta", texto(tela, R.id.inicio_legenda));
        assertEquals("JOGO: certo", rotulo(tela, R.id.inicio_luz_jogo));
        assertEquals("CONTA: falta", rotulo(tela, R.id.inicio_luz_conta));
        assertEquals("falta entrar", texto(tela, R.id.inicio_conta_sub));
        conferir(tela, "igual-a1");
        // o botão grande abre a folha do login de sempre
        tela.findViewById(R.id.inicio_jogar).performClick();
        esperar();
        assertTrue(FolhaDoLogin.ultima != null && FolhaDoLogin.ultima.isShowing());
    }

    @Test
    public void primeiraVez_semConta_jogaENaoECobrado() {
        instalarJogo();
        SelectorActivity tela = abrir();
        esquecerIntents(tela);
        tela.findViewById(R.id.inicio_legenda).performClick();
        esperar();
        assertTrue("o jogo abre (ou pede o arquivo que falta)", abriuOJogo(tela));
        assertTrue(EntradaRapidaActivity.prefereConvidado(ctx));
        assertEquals(Situacao.SEM_CONTA, tela.inicio.estado().situacao);
        assertEquals("PODE JOGAR!", texto(tela, R.id.inicio_titulo));
        assertEquals("JOGAR", texto(tela, R.id.inicio_jogar_letra));
        assertEquals("Entrar com o Google", texto(tela, R.id.inicio_legenda));
        conferir(tela, "sem-conta");
    }

    @Test
    public void pronto() throws Exception {
        SelectorActivity tela = abrirPronto();
        assertEquals(Situacao.PRONTO, tela.inicio.estado().situacao);
        assertEquals("TUDO PRONTO!", texto(tela, R.id.inicio_titulo));
        assertEquals("Oi, Teste 1. Toque em JOGAR.", texto(tela, R.id.inicio_texto));
        assertEquals("7 ligados", texto(tela, R.id.inicio_mods_sub));
        assertEquals("Teste 1", texto(tela, R.id.inicio_conta_sub));
        assertEquals("Abre o Among Us com os mods", texto(tela, R.id.inicio_legenda));
        assertEquals("2", texto(tela, R.id.inicio_avisos_numero));
        assertEquals("o ícone é o do jogo instalado", View.VISIBLE, tela.findViewById(R.id.inicio_jogar_icone).getVisibility());
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_selos).getVisibility());
        conferir(tela, "igual-a2");
        esquecerIntents(tela);
        tela.findViewById(R.id.inicio_jogar).performClick();
        esperar();
        assertTrue(abriuOJogo(tela));
    }

    @Test
    public void faltaAContaDoCricriBr() throws Exception {
        instalarJogo();
        entrou(3600);
        SelectorActivity tela = abrir();
        assertEquals(Situacao.FALTA_CONTA_BR, tela.inicio.estado().situacao);
        // (22/12, 40208) entrou com o Google: CONTA verde com o nome, PODE JOGAR! e o caminho em uma frase (a conta liga na sala)
        assertEquals("PODE JOGAR!", texto(tela, R.id.inicio_titulo));
        assertEquals("Toque em JOGAR e entre numa sala do CRICRI BR.", texto(tela, R.id.inicio_texto));
        assertEquals("Teste 1", texto(tela, R.id.inicio_conta_sub));
        assertEquals("CONTA: certo", rotulo(tela, R.id.inicio_luz_conta));
        assertEquals("sem a conta, não pergunta da fila", 0, FilaDeTeste.perguntas);
        conferir(tela, "falta-conta-br");
    }

    @Test
    public void loginVencido_oJogarEntraDeNovo() throws Exception {
        instalarJogo();
        entrou(3600);
        Conta.esquecerPedidoDeLogin(ctx);
        assertTrue(Conta.arquivo(ctx).delete());
        ContaVisualDeTeste.guardar(ctx);
        SelectorActivity tela = abrir();
        assertEquals(Situacao.LOGIN_VENCIDO, tela.inicio.estado().situacao);
        assertEquals("login venceu", texto(tela, R.id.inicio_conta_sub));
        assertEquals("Entra com o Google e abre o Among Us", texto(tela, R.id.inicio_legenda));
        conferir(tela, "login-vencido");
        esquecerIntents(tela);
        tela.findViewById(R.id.inicio_jogar).performClick();
        esperar();
        Intent aba = sombra(tela).getNextStartedActivity();
        assertNotNull(aba);
        assertEquals("a página do login, como antes", Intent.ACTION_VIEW, aba.getAction());
    }

    @Test
    public void loginRecusado() throws Exception {
        instalarJogo();
        try (FileOutputStream f = new FileOutputStream(new File(ctx.getNoBackupFilesDir(), "cricri-conta.recusado"))) {
            f.write(new JSONObject().put("nome", "Teste 1").put("motivo", "InvalidAuth").toString().getBytes(StandardCharsets.UTF_8));
        }
        SelectorActivity tela = abrir();
        assertEquals(Situacao.LOGIN_RECUSADO, tela.inicio.estado().situacao);
        assertEquals("O jogo não aceitou o login. Entre de novo com o Google.", texto(tela, R.id.inicio_texto));
        conferir(tela, "login-recusado");
    }

    @Test
    public void loginVencendo_avisaAntes() throws Exception {
        instalarJogo();
        entrou(7 * 60 + 30);
        ContaVisualDeTeste.guardar(ctx);
        SelectorActivity tela = abrir();
        assertEquals(Situacao.PRONTO, tela.inicio.estado().situacao);
        assertEquals("Oi, Teste 1. Seu login vence em 7 minutos.", texto(tela, R.id.inicio_texto));
    }

    @Test
    public void semOJogo() {
        SelectorActivity tela = abrir();
        assertEquals(Situacao.SEM_JOGO, tela.inicio.estado().situacao);
        assertEquals("FALTAM 2 PASSOS", texto(tela, R.id.inicio_titulo));
        assertEquals("INSTALAR O AMONG US", texto(tela, R.id.inicio_jogar_outra));
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_op_atalho).getVisibility());
        conferir(tela, "sem-jogo");
        tela.findViewById(R.id.inicio_ajuda).performClick();
        esperar();
        assertTrue(tudoEscrito(ShadowDialog.getLatestDialog().getWindow().getDecorView()).contains("Primeiro, instale o Among Us"));
        ShadowDialog.getLatestDialog().dismiss();
        assertFalse("o passo a passo fica para quando tiver o jogo", Guia.aberto(tela));
        esquecerIntents(tela);
        tela.findViewById(R.id.inicio_jogar).performClick();
        esperar();
        Intent loja = sombra(tela).getNextStartedActivity();
        assertNotNull(loja);
        assertTrue(String.valueOf(loja.getData()), String.valueOf(loja.getData()).contains(JOGO));
    }

    @Test
    public void filaAberta_entrar() throws Exception {
        FilaDeTeste.lives = ABERTA;
        FilaDeTeste.eu = "{\"filaVip\":{\"vip\":true}}";
        SelectorActivity tela = abrirPronto();
        assertEquals(Situacao.FILA_ABERTA, tela.inicio.estado().situacao);
        assertEquals("A FILA ABRIU!", texto(tela, R.id.inicio_titulo));
        assertEquals("20 pessoas esperando. Entre para jogar comigo.", texto(tela, R.id.inicio_texto));
        assertEquals("AO VIVO", texto(tela, R.id.inicio_selo_live));
        assertEquals(View.VISIBLE, tela.findViewById(R.id.inicio_selo_vip).getVisibility());
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_luzes).getVisibility());
        assertEquals("Jogar numa sala normal, sem a fila", texto(tela, R.id.inicio_legenda));
        assertEquals("Assistir à live entra na lista", View.VISIBLE, tela.findViewById(R.id.inicio_op_assistir).getVisibility());
        conferir(tela, "igual-a3");
        tela.findViewById(R.id.inicio_acao).performClick();
        esperar();
        assertEquals(1, FilaDeTeste.entradas);
        assertEquals("ENTRANDO…", texto(tela, R.id.inicio_acao_letra));
        tela.findViewById(R.id.inicio_acao).performClick();
        esperar();
        assertEquals("dois toques, um pedido", 1, FilaDeTeste.entradas);
        esquecerIntents(tela);
        tela.findViewById(R.id.inicio_op_assistir).performClick();
        assertTrue(String.valueOf(sombra(tela).getNextStartedActivity().getData()).startsWith("https://www.youtube.com/"));
    }

    @Test
    public void filaAberta_quemNaoEVip_naoVeOSelo() throws Exception {
        FilaDeTeste.lives = ABERTA.replace("CriCri", "Fulana").replace("\"naFila\":20", "\"naFila\":1");
        SelectorActivity tela = abrirPronto();
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_selo_vip).getVisibility());
        assertEquals("1 pessoa esperando. Entre para jogar com Fulana.", texto(tela, R.id.inicio_texto));
        conferir(tela, "fila-sem-vip");
    }

    @Test
    public void filaEmPausa_verSeAbriu() throws Exception {
        FilaDeTeste.lives = EM_PAUSA;
        SelectorActivity tela = abrirPronto();
        assertEquals(Situacao.FILA_PAUSADA, tela.inicio.estado().situacao);
        assertEquals("VER SE ABRIU", texto(tela, R.id.inicio_acao_letra));
        conferir(tela, "fila-em-pausa");
        tela.findViewById(R.id.inicio_acao).performClick();
        esperar();
        assertEquals("o toque sempre responde", "A fila ainda está em pausa.", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        FilaDeTeste.lives = ABERTA;
        tela.findViewById(R.id.inicio_acao).performClick();
        esperar();
        assertEquals(Situacao.FILA_ABERTA, tela.inicio.estado().situacao);
        assertEquals("ver não é entrar", 0, FilaDeTeste.entradas);
    }

    @Test
    public void jaNaFila() throws Exception {
        FilaDeTeste.lives = ESTOU;
        FilaDeTeste.eu = "{\"fila\":{\"posicao\":3},\"filaVip\":{\"vip\":false}}";
        SelectorActivity tela = abrirPronto();
        assertEquals(Situacao.NA_FILA, tela.inicio.estado().situacao);
        assertEquals("Você é o 3º. Deixe o jogo aberto. Na sua vez, toque em ESTOU AQUI.", texto(tela, R.id.inicio_texto));
        assertEquals("não oferece entrar outra vez", View.GONE, tela.findViewById(R.id.inicio_acao).getVisibility());
        assertEquals("Abre o jogo e espera a sua vez", texto(tela, R.id.inicio_legenda));
        conferir(tela, "ja-na-fila");
    }

    @Test
    public void semInternet_eVoltou() throws Exception {
        semRede();
        SelectorActivity tela = abrirPronto();
        assertEquals(Situacao.SEM_INTERNET, tela.inicio.estado().situacao);
        assertEquals("TENTAR DE NOVO", texto(tela, R.id.inicio_acao_letra));
        assertEquals("sem rede, não pergunta", 0, FilaDeTeste.perguntas);
        conferir(tela, "sem-internet");
        tela.findViewById(R.id.inicio_acao).performClick();
        assertEquals("Ainda sem internet.", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        redeVolta();
        assertEquals("a internet voltou: a tela muda sozinha", Situacao.PRONTO, tela.inicio.estado().situacao);
    }

    @Test
    public void oServidorNaoRespondeu_umaLinhaPequena() throws Exception {
        FilaDeTeste.status = 500;
        SelectorActivity tela = abrirPronto();
        assertEquals("continua pronto para jogar", Situacao.PRONTO, tela.inicio.estado().situacao);
        assertEquals("Não deu para ver a fila da live. Toque para tentar de novo.", texto(tela, R.id.inicio_aviso_fila));
        conferir(tela, "fila-sem-resposta");
        FilaDeTeste.status = 200;
        tela.findViewById(R.id.inicio_aviso_fila).performClick();
        esperar();
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_aviso_fila).getVisibility());
    }

    // ------------------------------------------------------------------ MAIS OPÇÕES e os outros toques

    @Test
    public void maisOpcoes_abreFechaECadaLinhaFunciona() throws Exception {
        SelectorActivity tela = abrirPronto();
        View mais = tela.findViewById(R.id.inicio_mais);
        assertEquals("fechado", String.valueOf(androidx.core.view.ViewCompat.getStateDescription(mais)));
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_mais_lista).getVisibility());
        mais.performClick();
        esperar();
        assertEquals("aberto", String.valueOf(androidx.core.view.ViewCompat.getStateDescription(mais)));
        assertEquals(View.VISIBLE, tela.findViewById(R.id.inicio_mais_lista).getVisibility());
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS);   // a barra de rolagem some sozinha
        assertEquals("sem live no ar não há o que assistir", View.GONE, tela.findViewById(R.id.inicio_op_assistir).getVisibility());
        conferir(tela, "igual-a4");

        esquecerIntents(tela);
        tela.findViewById(R.id.inicio_op_ajustes).performClick();
        assertEquals(GameSettingsActivity.class.getName(), sombra(tela).getNextStartedActivity().getComponent().getClassName());

        Dialog antes = ShadowDialog.getLatestDialog();
        tela.findViewById(R.id.inicio_op_live).performClick();
        esperar();
        Dialog live = ShadowDialog.getLatestDialog();
        assertTrue(live != antes && live.isShowing());
        String guia = tudoEscrito(live.getWindow().getDecorView());
        assertTrue(guia, guia.contains("Agora: nenhuma fila aberta."));
        assertFalse("a live é no YouTube", guia.toLowerCase().contains("twitch"));
        foto(live.getWindow().getDecorView(), "como-jogar-na-live");
        live.dismiss();

        tela.findViewById(R.id.inicio_op_sobre).performClick();
        esperar();
        Dialog sobre = ShadowDialog.getLatestDialog();
        assertTrue(sobre != live && sobre.isShowing());
        String s = tudoEscrito(sobre.getWindow().getDecorView());
        assertTrue(s, s.contains("Innersloth"));
        assertTrue(s, s.contains("Política de privacidade") && s.contains("Licenças"));
        foto(sobre.getWindow().getDecorView(), "sobre-o-app");
        sobre.findViewById(R.id.sobre_politica).performClick();
        esperar();
        Dialog politica = ShadowDialog.getLatestDialog();
        assertTrue(politica != sobre && politica.isShowing());
        politica.dismiss();
        sobre.findViewById(R.id.sobre_licencas).performClick();
        esperar();
        assertTrue(tudoEscrito(ShadowDialog.getLatestDialog().getWindow().getDecorView()).contains("Barlow"));

        mais.performClick();
        esperar();
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_mais_lista).getVisibility());
    }

    @Test
    public void modsEConta_abremAsTelasDeHoje_eOVoltarVolta() throws Exception {
        SelectorActivity tela = abrirPronto();
        assertEquals("a primeira tela não tem as abas", View.GONE, tela.findViewById(R.id.navegacao).getVisibility());
        for (int[] par : new int[][] { { R.id.inicio_mods, R.id.painel_mods }, { R.id.inicio_conta, R.id.secao_conta } }) {
            tela.findViewById(par[0]).performClick();
            esperar();
            assertEquals(View.GONE, tela.findViewById(R.id.painel_inicio).getVisibility());
            for (int id : new int[] { par[1], R.id.painel_paginas }) assertEquals(View.VISIBLE, tela.findViewById(id).getVisibility());
            foto(tela.getWindow().getDecorView(), par[0] == R.id.inicio_mods ? "mods-de-hoje" : "conta-de-hoje");
            tela.getOnBackPressedDispatcher().onBackPressed();
            esperar();
            assertFalse(tela.isFinishing());
            assertEquals(View.VISIBLE, tela.findViewById(R.id.painel_inicio).getVisibility());
            assertEquals(View.GONE, tela.findViewById(R.id.painel_paginas).getVisibility());
        }
    }

    @Test
    public void aAjudaSaoTresPassosNaTelaNova() throws Exception {
        instalarJogo();
        SelectorActivity tela = abrir();
        tela.findViewById(R.id.inicio_ajuda).performClick();
        for (int i = 1; i <= 3; i++) {
            ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
            assertTrue(Guia.aberto(tela));
            ViewGroup guia = tela.getWindow().getDecorView().findViewWithTag("cricri_guia");
            foto(tela.getWindow().getDecorView(), "ajuda-" + i);
            assertFalse(tudoEscrito(guia).toLowerCase().contains("twitch"));
            nadaCortado(guia, "ajuda-" + i);
            ((ViewGroup) ((ViewGroup) guia.getChildAt(0)).getChildAt(3)).getChildAt(1).performClick();
        }
        esperar();
        assertFalse(Guia.aberto(tela));
    }

    /** Deitado não sobra lugar embaixo nem em cima: o painel vai para o lado e não cobre o que mostra. */
    @Test @Config(qualifiers = DEITADO)
    public void aAjudaDeitada_naoCobreOQueMostra() throws Exception {
        instalarJogo();
        SelectorActivity tela = abrir();
        tela.findViewById(R.id.inicio_ajuda).performClick();
        int[] alvos = { R.id.inicio_jogar, R.id.inicio_conta, R.id.inicio_janela };
        for (int i = 0; i < alvos.length; i++) {
            ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
            View painel = ((ViewGroup) tela.getWindow().getDecorView().findViewWithTag("cricri_guia")).getChildAt(0);
            foto(tela.getWindow().getDecorView(), "ajuda-deitada-" + (i + 1));
            Rect a = new Rect(), b = new Rect();
            assertTrue(painel.getGlobalVisibleRect(a) && tela.findViewById(alvos[i]).getGlobalVisibleRect(b));
            assertEquals("o painel inteiro na tela", painel.getHeight(), a.height());
            assertFalse("passo " + (i + 1) + ": " + a + " cobre " + b, Rect.intersects(a, b));
            nadaCortado(painel, "ajuda-deitada-" + (i + 1));
            ((ViewGroup) ((ViewGroup) painel).getChildAt(3)).getChildAt(1).performClick();
        }
    }

    // ------------------------------------------------------------------ outros celulares

    @Test @Config(qualifiers = DEITADO)
    public void deitado() throws Exception {
        SelectorActivity tela = abrirPronto();
        conferir(tela, "igual-deitado");
        // tudo na tela, sem rolar
        ScrollView rolagem = tela.findViewById(R.id.inicio_rolagem);
        assertTrue("sobra embaixo", rolagem.getChildAt(0).getHeight() <= rolagem.getHeight());
        assertInteiro(tela, R.id.inicio_jogar);
        assertInteiro(tela, R.id.inicio_mais);
    }

    /** (22/12, 40208) No tamanho do desenho deitado, com JOGAR (a situação do desenho), o botão grande fica com a medida aprovada. Com
     *  "Jogar sem conta" embaixo (fora do desenho deitado) ele perde no máximo 4 dp para MAIS OPÇÕES não encostar na borda. */
    @Test @Config(qualifiers = DEITADO)
    public void deitado_tamanhoDoDesenho_botaoNaoEncolhe() throws Exception {
        float dp = ctx.getResources().getDisplayMetrics().density;
        instalarJogo();
        SelectorActivity tela = abrir();
        int primeira = tela.findViewById(R.id.inicio_jogar).getHeight();
        assertTrue("primeira vez: " + primeira / dp, primeira >= 121 * dp - 1 && primeira <= 125 * dp + 1);
        assertInteiro(tela, R.id.inicio_mais);
        tela.finish();
        tela = abrirPronto();
        assertEquals("pronto", 125 * dp, tela.findViewById(R.id.inicio_jogar).getHeight(), 1.5f);
    }

    /** (22/12, 40208) Deitado no Redmi (310 dp de altura útil; o desenho tem 342): MAIS OPÇÕES aparece inteiro sem rolar com "Jogar sem
     *  conta", com JOGAR e com a fila aberta. O botão grande só encolhe o que falta, nunca abaixo de 76 dp; abrir MAIS OPÇÕES não o muda. */
    @Test @Config(qualifiers = REDMI_DEITADO)
    public void deitado_celularBaixo_maisOpcoesInteiroSemRolar() throws Exception {
        float dp = ctx.getResources().getDisplayMetrics().density;
        instalarJogo();
        SelectorActivity tela = abrir();
        conferir(tela, "redmi-deitado-primeira-vez");
        for (int id : new int[] { R.id.inicio_jogar, R.id.inicio_legenda, R.id.inicio_dupla, R.id.inicio_mais }) assertInteiro(tela, id);
        View jogar = tela.findViewById(R.id.inicio_jogar);
        int encolhido = jogar.getHeight();
        System.out.println("REDMI deitado: botão grande com " + encolhido / dp + " dp");
        assertTrue("encolheu: " + encolhido / dp, encolhido < 125 * dp - 1 && encolhido >= 76 * dp - 1);
        tela.findViewById(R.id.inicio_mais).performClick();
        esperar();
        assertEquals("abrir MAIS OPÇÕES não mexe no botão grande", encolhido, jogar.getHeight());
        tela.findViewById(R.id.inicio_mais).performClick();
        esperar();
        assertEquals(encolhido, jogar.getHeight());
        tela.finish();

        tela = abrirPronto();
        conferir(tela, "redmi-deitado-pronto");
        assertInteiro(tela, R.id.inicio_jogar);
        assertInteiro(tela, R.id.inicio_mais);
        System.out.println("REDMI deitado, JOGAR: " + tela.findViewById(R.id.inicio_jogar).getHeight() / dp + " dp");
        tela.finish();

        FilaDeTeste.lives = ABERTA;
        tela = abrirPronto();
        conferir(tela, "redmi-deitado-fila");
        for (int id : new int[] { R.id.inicio_acao, R.id.inicio_jogar, R.id.inicio_mais }) assertInteiro(tela, id);
        System.out.println("REDMI deitado, fila: " + tela.findViewById(R.id.inicio_jogar).getHeight() / dp + " dp");
    }

    /** O Redmi em pé (a foto que falta do celular): a medida aprovada, sem mudança. */
    @Test @Config(qualifiers = REDMI_EM_PE)
    public void emPe_redmi_medidaDoDesenho() throws Exception {
        float dp = ctx.getResources().getDisplayMetrics().density;
        instalarJogo();
        SelectorActivity tela = abrir();
        conferir(tela, "redmi-em-pe-primeira-vez");
        assertEquals(87 * dp, tela.findViewById(R.id.inicio_jogar).getHeight(), 1.5f);
    }

    @Test @Config(qualifiers = DEITADO)
    public void deitado_primeiraVezEFila() throws Exception {
        instalarJogo();
        SelectorActivity tela = abrir();
        assertInteiro(tela, R.id.inicio_jogar);
        assertInteiro(tela, R.id.inicio_legenda);
        conferir(tela, "deitado-primeira-vez");
        FilaDeTeste.lives = ABERTA;
        tela = abrirPronto();
        assertInteiro(tela, R.id.inicio_acao);
        assertInteiro(tela, R.id.inicio_jogar);
        conferir(tela, "deitado-fila");
    }

    @Test @Config(qualifiers = PEQUENO)
    public void celularPequeno_todasAsSituacoes() throws Exception { todas("320"); }

    @Test @Config(qualifiers = PEQUENO)
    public void celularPequeno_letra150() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        todas("320-letra150");
    }

    @Test
    public void celularComum_letra150() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        todas("360-letra150");
    }

    @Test @Config(qualifiers = PEQUENO_DEITADO)
    public void celularPequenoDeitado_letra150() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        todas("320-deitado-letra150");
    }

    @Test @Config(qualifiers = "w800dp-h1280dp-port-mdpi")
    public void tablet_naoEstica() throws Exception {
        SelectorActivity tela = abrirPronto();
        conferir(tela, "tablet");
        assertTrue(tela.findViewById(R.id.inicio_jogar).getWidth() <= 480);
        assertTrue(tela.findViewById(R.id.inicio_janela).getWidth() <= 480);
    }

    /** O desenho é um só: claro e escuro do Android dão a mesma tela, legível nos dois. */
    @Test
    public void claroEEscuro_aMesmaTela() throws Exception {
        RuntimeEnvironment.setQualifiers("+notnight");
        Bitmap claro = desenhar(abrirPronto().getWindow().getDecorView());
        RuntimeEnvironment.setQualifiers("+night");
        Bitmap escuro = desenhar(abrirPronto().getWindow().getDecorView());
        assertTrue(claro.sameAs(escuro));
    }

    /** Virar o celular não fecha o que estava aberto nem perde o que a tela dizia, e os botões continuam ligados. */
    @Test
    public void virarOCelular() throws Exception {
        instalarJogo();
        entrou(3600);
        ContaVisualDeTeste.guardar(ctx);
        seteMods();
        FilaDeTeste.lives = ABERTA;
        ActivityController<SelectorActivity> c = Robolectric.buildActivity(SelectorActivity.class).setup();
        esperar();
        SelectorActivity tela = c.get();
        tela.findViewById(R.id.inicio_mais).performClick();
        esperar();
        RuntimeEnvironment.setQualifiers(DEITADO);
        Configuration nova = new Configuration(RuntimeEnvironment.getApplication().getResources().getConfiguration());
        c.configurationChange(nova);
        esperar();
        medir(tela);
        assertEquals("a mesma tela, sem abrir de novo", tela, c.get());
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, tela.getResources().getConfiguration().orientation);
        assertEquals("deitado não tem o pé", null, tela.findViewById(R.id.inicio_pe));
        assertTrue(tela.inicio.maisAberto());
        assertEquals("A FILA ABRIU!", texto(tela, R.id.inicio_titulo));
        tela.findViewById(R.id.inicio_acao).performClick();
        esperar();
        assertEquals(1, FilaDeTeste.entradas);
        medir(tela);
        foto(tela.getWindow().getDecorView(), "virou");

        // com a ajuda aberta no passo 2: ela continua no passo 2, em cima do CONTA novo
        tela.findViewById(R.id.inicio_ajuda).performClick();
        esperar();
        ViewGroup guia = tela.getWindow().getDecorView().findViewWithTag("cricri_guia");
        ((ViewGroup) ((ViewGroup) guia.getChildAt(0)).getChildAt(3)).getChildAt(1).performClick();
        esperar();
        RuntimeEnvironment.setQualifiers("w360dp-h756dp-port-xxhdpi");
        c.configurationChange(new Configuration(RuntimeEnvironment.getApplication().getResources().getConfiguration()));
        esperar();
        medir(tela);
        esperar();
        ViewGroup outra = tela.getWindow().getDecorView().findViewWithTag("cricri_guia");
        assertTrue("a de antes apontava para a tela que saiu", outra != null && outra != guia);
        assertTrue(tudoEscrito(outra).contains("2 de 3"));
        medir(tela);
        foto(tela.getWindow().getDecorView(), "virou-com-a-ajuda");
    }

    // ------------------------------------------------------------------ o que vale para todas

    /** Abre cada situação no tamanho atual, com MAIS OPÇÕES fechado e aberto, e confere uma por uma. */
    private void todas(String tamanho) throws Exception {
        Map<String, Runnable> casos = new LinkedHashMap<>();
        casos.put("sem-jogo", () -> { });
        casos.put("primeira-vez", this::instalarJogo);
        casos.put("falta-conta-br", () -> entrou(3600));
        casos.put("pronto", () -> { ContaVisualDeTeste.guardar(ctx); seteMods(); });
        casos.put("fila", () -> { FilaDeTeste.lives = ABERTA; FilaDeTeste.eu = "{\"filaVip\":{\"vip\":true}}"; });
        casos.put("na-fila", () -> { FilaDeTeste.lives = ESTOU; FilaDeTeste.eu = "{\"fila\":{\"posicao\":3}}"; });
        casos.put("pausa", () -> { FilaDeTeste.lives = EM_PAUSA; FilaDeTeste.eu = "{}"; });
        casos.put("sem-resposta", () -> FilaDeTeste.status = 500);
        casos.put("sem-internet", () -> semRede());
        for (Map.Entry<String, Runnable> caso : casos.entrySet()) {
            caso.getValue().run();
            SelectorActivity tela = abrir();
            conferir(tela, tamanho + "-" + caso.getKey());
            if (tela.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) assertInteiro(tela, R.id.inicio_jogar);
            tela.findViewById(R.id.inicio_mais).performClick();
            esperar();
            conferir(tela, caso.getKey().equals("fila") ? tamanho + "-" + caso.getKey() + "-mais" : null);
            tela.finish();
        }
    }

    /** Foto (se tiver nome) e as regras de toda tela: nada cortado, dedo de 48 dp, rótulo em cada botão, sem Twitch nem preço. */
    private void conferir(SelectorActivity tela, String nome) {
        View raiz = tela.findViewById(R.id.painel_inicio);
        if (nome != null) foto(tela.getWindow().getDecorView(), nome);
        String onde = nome == null ? "aberto" : nome;
        nadaCortado(raiz, onde);
        toques(raiz, onde);
        String tudo = tudoEscrito(raiz).toLowerCase();
        for (String nao : new String[] { "twitch", "r$", "pix", "comprar", "assinar", "livepix" }) assertFalse(onde + ": " + nao, tudo.contains(nao));
        assertFalse("o selo de VIP só para quem é", tudo.contains("vip") && !FilaDeTeste.eu.contains("\"vip\":true"));
    }

    private static void toques(View v, String onde) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v.isClickable()) {
            float dp = v.getResources().getDisplayMetrics().density;
            String nome = onde + ", " + v.getResources().getResourceEntryName(v.getId());
            assertTrue(nome + ": menor que o dedo, " + v.getWidth() / dp + " x " + v.getHeight() / dp, v.getWidth() >= 48 * dp - 1 && v.getHeight() >= 48 * dp - 1);
            CharSequence rotulo = v.getContentDescription() != null ? v.getContentDescription() : v instanceof TextView ? ((TextView) v).getText() : null;
            assertTrue(nome + ": o leitor de tela não teria o que dizer", rotulo != null && rotulo.length() > 0);
            AccessibilityNodeInfo info = v.createAccessibilityNodeInfo();
            assertTrue(nome + ": " + info.getClassName(), info.isClickable());
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) toques(((ViewGroup) v).getChildAt(i), onde);
    }

    private static void nadaCortado(View v, String onde) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && ((TextView) v).length() > 0 && ((TextView) v).getLayout() != null) {
            TextView t = (TextView) v;
            Layout l = t.getLayout();
            String nome = onde + ", \"" + t.getText() + "\"";
            int largura = t.getWidth() - t.getCompoundPaddingLeft() - t.getCompoundPaddingRight();
            int altura = t.getHeight() - t.getCompoundPaddingTop() - t.getCompoundPaddingBottom();
            // a letra do menu tira a sobra da fonte em cima e embaixo da linha: o que não pode é cortar a letra
            float sobra = t instanceof dev.allofus.fusioncore.inicio.LetraDoMenu ? t.getTextSize() * 0.2f : 0;
            assertTrue(nome + ": corta na altura, " + l.getHeight() + " em " + altura, l.getHeight() - sobra <= altura + 2);
            for (int i = 0; i < l.getLineCount(); i++) {
                assertEquals(nome + ": com ...", 0, l.getEllipsisCount(i));
                assertTrue(nome + ": corta na largura", l.getLineMax(i) <= largura + 1);
                if (i > 0) assertTrue(nome + ": palavra partida", Character.isWhitespace(t.getText().charAt(l.getLineStart(i) - 1)));
            }
            View pai = (View) t.getParent();
            // o número do sino fica por cima da quina, como no desenho
            assertTrue(nome + ": sai do quadro", t.getId() == R.id.inicio_avisos_numero || t.getLeft() >= -1 && t.getRight() <= pai.getWidth() + 1 && t.getBottom() <= pai.getHeight() + 1);
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) nadaCortado(((ViewGroup) v).getChildAt(i), onde);
    }

    private static void assertInteiro(Activity tela, int id) {
        View v = tela.findViewById(id);
        Rect r = new Rect();
        String nome = v.getResources().getResourceEntryName(id);
        assertTrue(nome + " fora da tela", v.getGlobalVisibleRect(r));
        assertEquals(nome + " cortado", v.getHeight(), r.height());
    }

    private static String tudoEscrito(View v) {
        if (v.getVisibility() != View.VISIBLE) return "";
        StringBuilder s = new StringBuilder();
        if (v instanceof TextView) s.append(((TextView) v).getText()).append('\n');
        if (v.getContentDescription() != null) s.append(v.getContentDescription()).append('\n');
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) s.append(tudoEscrito(((ViewGroup) v).getChildAt(i)));
        return s.toString();
    }

    // ------------------------------------------------------------------ ajuda

    // ------------------------------------------------------------------ o céu vivo (22/12, 40208)

    /** O CriCri: "o app assim tá muito congelado". O céu anda com a tela na frente, no máximo 30 quadros por segundo, e no onPause para
     *  onde está, sem nenhum passo na fila do Android. */
    @Test
    public void ceuVivo_andaNoMaximo30QuadrosPorSegundo_eParaNoOnPause() throws Exception {
        instalarJogo();
        entrou(3600);
        ContaVisualDeTeste.guardar(ctx);
        seteMods();
        ActivityController<SelectorActivity> c = Robolectric.buildActivity(SelectorActivity.class).setup();
        esperar();
        TelaInicial inicio = c.get().inicio;
        View vidro = c.get().findViewById(R.id.inicio_ceu_caixa);
        assertTrue("o céu anda com a tela na frente", inicio.vidro().andando());
        Bitmap antes = desenhar(vidro);
        int q0 = inicio.quadros();
        ShadowLooper.idleMainLooper(3000, TimeUnit.MILLISECONDS);
        int passos = inicio.quadros() - q0;
        // 12 passos por segundo: uns 36 em 3 s
        assertTrue("3 s: " + passos + " passos", passos >= 24 && passos <= 3000 / TelaInicial.QUADRO_MS + 2);
        assertEquals("o texto do vidro fica numa camada pronta enquanto o céu anda", View.LAYER_TYPE_HARDWARE,
                c.get().findViewById(R.id.inicio_vidro).getLayerType());
        assertFalse("as estrelas andaram", antes.sameAs(desenhar(vidro)));
        c.pause();
        int parado = inicio.quadros();
        Bitmap pausado = desenhar(vidro);
        ShadowLooper.idleMainLooper(3000, TimeUnit.MILLISECONDS);
        assertEquals("no onPause, nenhum passo", parado, inicio.quadros());
        assertEquals("parado, sem a camada", View.LAYER_TYPE_NONE, c.get().findViewById(R.id.inicio_vidro).getLayerType());
        assertTrue("e o desenho fica onde estava", pausado.sameAs(desenhar(vidro)));
        c.resume();
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS);
        assertTrue("voltou para a frente: anda de novo", inicio.quadros() > parado);
        // virar o celular monta a tela de novo: um passo só na fila (não dois)
        int antesDeVirar = inicio.quadros();
        RuntimeEnvironment.setQualifiers(DEITADO);
        c.configurationChange(new Configuration(RuntimeEnvironment.getApplication().getResources().getConfiguration()));
        medir(c.get());
        ShadowLooper.idleMainLooper(3000, TimeUnit.MILLISECONDS);
        int depois = inicio.quadros() - antesDeVirar;
        assertTrue("virou: " + depois + " passos em 3 s", depois >= 24 && depois <= 3000 / TelaInicial.QUADRO_MS + 3);
    }

    /** Bateria em economia ou animações desligadas no Android: o desenho parado da folha 1, sem passos; acabou a economia, anda de novo. */
    @Test
    public void ceuVivo_economiaEAnimacoesDesligadas_desenhoParado() throws Exception {
        SelectorActivity tela = abrirPronto();
        TelaInicial inicio = tela.inicio;
        View vidro = tela.findViewById(R.id.inicio_ceu_caixa);
        android.os.PowerManager energia = (android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        ((org.robolectric.shadows.ShadowPowerManager) org.robolectric.shadow.api.Shadow.extract(energia)).setIsPowerSaveMode(true);
        ShadowLooper.idleMainLooper(TelaInicial.OLHAR_ANDANDO_MS + 100, TimeUnit.MILLISECONDS);
        assertFalse("economia: o desenho parado", inicio.vidro().andando());
        Bitmap a = desenhar(vidro);
        int q = inicio.quadros();
        ShadowLooper.idleMainLooper(3000, TimeUnit.MILLISECONDS);
        assertEquals("parado, nenhum passo", q, inicio.quadros());
        assertTrue(a.sameAs(desenhar(vidro)));
        ((org.robolectric.shadows.ShadowPowerManager) org.robolectric.shadow.api.Shadow.extract(energia)).setIsPowerSaveMode(false);
        ShadowLooper.idleMainLooper(TelaInicial.OLHAR_PARADO_MS + 100, TimeUnit.MILLISECONDS);
        assertTrue("a economia acabou: anda de novo", inicio.vidro().andando());

        java.lang.reflect.Method escala = android.animation.ValueAnimator.class.getMethod("setDurationScale", float.class);
        try {
            escala.invoke(null, 0f);
            ShadowLooper.idleMainLooper(TelaInicial.OLHAR_ANDANDO_MS + 100, TimeUnit.MILLISECONDS);
            assertFalse("animações desligadas no Android: parado", inicio.vidro().andando());
        } finally {
            escala.invoke(null, 1f);
        }
    }

    /** A primeira estrela cadente cai aos 2 s, depois a cada 5 a 8 s; o brilho do JOGAR passa a cada 8 s (tudo pronto); nunca os dois
     *  ao mesmo tempo. */
    @Test
    public void ceuVivo_estrelaCadenteEBrilho_umaCoisaDeCadaVez() throws Exception {
        SelectorActivity tela = abrirPronto();
        TelaInicial inicio = tela.inicio;
        long t0 = android.os.SystemClock.uptimeMillis(), primeira = -1;
        int brilhos = 0, cadentes = 0;
        boolean brilhava = false, caia = false;
        for (int i = 0; i < 30000 / 33; i++) {
            ShadowLooper.idleMainLooper(33, TimeUnit.MILLISECONDS);
            boolean cadente = inicio.vidro().cadenteNoAr(), brilho = inicio.brilho().correndo();
            assertFalse("uma coisa de cada vez", cadente && brilho);
            if (cadente && primeira < 0) primeira = android.os.SystemClock.uptimeMillis() - t0;
            if (brilho && !brilhava) brilhos++;
            if (cadente && !caia) cadentes++;
            brilhava = brilho;
            caia = cadente;
        }
        assertTrue("o JOGAR brilhou a cada 8 s, umas 3 vezes em 30 s: " + brilhos, brilhos >= 3 && brilhos <= 4);
        assertTrue("a primeira cadente perto dos 2 s depois de abrir: " + primeira, primeira >= 1000 && primeira <= 4000);
        assertTrue("de 5 a 8 s uma cadente: " + cadentes + " em 30 s", cadentes >= 3 && cadentes <= 6);
    }

    /** O boneco do céu é a camada da frente do ícone EM CAMADAS do jogo instalado: passa a cada 12 a 15 s (o primeiro aos 5 s). Ícone
     *  sem camadas (o do teste é uma cor lisa): nenhum boneco, nunca um quadrado. */
    @Test
    public void ceuVivo_bonecoSoComOIconeEmCamadasDoJogo() {
        DesenhoDoMenu.Vidro vidro = new DesenhoDoMenu.Vidro(ctx);
        vidro.setBounds(0, 0, 900, 400);
        vidro.boneco(new ColorDrawable(0xFFFFDD2A));
        assertFalse("ícone sem camadas: nenhum boneco", vidro.temBoneco());
        Bitmap tela = Bitmap.createBitmap(900, 400, Bitmap.Config.ARGB_8888);
        for (long t = 0; t <= 20000; t += 100) {
            vidro.tempo(100000 + t, true);
            assertFalse(vidro.bonecoNoAr());
        }
        vidro = new DesenhoDoMenu.Vidro(ctx);
        vidro.setBounds(0, 0, 900, 400);
        vidro.boneco(new android.graphics.drawable.AdaptiveIconDrawable(new ColorDrawable(0xFFFFDD2A), new ColorDrawable(0xFFC51111)));
        assertTrue(vidro.temBoneco());
        long primeiro = -1;
        int passagens = 0;
        boolean noAr = false;
        for (long t = 0; t <= 40000; t += 100) {
            vidro.tempo(100000 + t, true);
            boolean agora = vidro.bonecoNoAr();
            if (agora && !noAr) { passagens++; if (primeiro < 0) primeiro = t; }
            noAr = agora;
            if (t % 1000 == 0) vidro.draw(new Canvas(tela));
        }
        assertTrue("o primeiro boneco aos 5 s: " + primeiro, primeiro >= 4900 && primeiro <= 5200);
        assertTrue("de 12 a 15 s um boneco: " + passagens + " em 40 s", passagens >= 3 && passagens <= 4);
    }

    /** 2 minutos sem toque: o céu para onde está (sem estrela cadente nem brilho no meio); um toque ou abrir o app de novo, anda. */
    @Test
    public void ceuVivo_doisMinutosSemToque_paraEVoltaNoToque() throws Exception {
        SelectorActivity tela = abrirPronto();
        TelaInicial inicio = tela.inicio;
        View caixa = tela.findViewById(R.id.inicio_ceu_caixa);
        ShadowLooper.idleMainLooper(TelaInicial.PARA_SEM_TOQUE_MS - 5000, TimeUnit.MILLISECONDS);
        assertFalse("antes dos 2 minutos anda", inicio.dormindo());
        ShadowLooper.idleMainLooper(8000, TimeUnit.MILLISECONDS);
        assertTrue("2 minutos sem toque: parou", inicio.dormindo());
        assertFalse("parou sem estrela cadente no ar", inicio.vidro().cadenteNoAr());
        assertFalse("parou sem brilho no botão", inicio.brilho().correndo());
        assertEquals("parado, sem a camada", View.LAYER_TYPE_NONE, tela.findViewById(R.id.inicio_vidro).getLayerType());
        int q = inicio.quadros();
        Bitmap a = desenhar(caixa);
        ShadowLooper.idleMainLooper(5000, TimeUnit.MILLISECONDS);
        assertEquals("parado, nenhum passo", q, inicio.quadros());
        assertTrue("e o desenho fica onde estava", a.sameAs(desenhar(caixa)));
        tela.onUserInteraction();
        ShadowLooper.idleMainLooper(1000, TimeUnit.MILLISECONDS);
        assertFalse("um toque: anda de novo", inicio.dormindo());
        assertTrue(inicio.quadros() > q);
    }

    /** Sem tudo pronto (primeira vez: ENTRAR COM O GOOGLE) o céu anda igual, mas o botão grande não brilha. */
    @Test
    public void ceuVivo_primeiraVez_oBotaoNaoBrilha() throws Exception {
        instalarJogo();
        SelectorActivity tela = abrir();
        assertEquals(EstadoDoInicio.Grande.ENTRAR, tela.inicio.estado().grande);
        for (int i = 0; i < 10000 / 33; i++) {
            ShadowLooper.idleMainLooper(33, TimeUnit.MILLISECONDS);
            assertFalse(tela.inicio.brilho().correndo());
        }
        assertTrue(tela.inicio.vidro().andando());
    }

    /** O vídeo de prova do céu, só com CRICRI_CEU_VIDEO=pasta: quadros a 15 por segundo, 8 s da tela e 2,4 s da primeira cadente. */
    @Test @Config(qualifiers = REDMI_EM_PE)
    public void ceuVivo_videoDeProva_emPe() throws Exception { videoDoCeu("em-pe"); }

    @Test @Config(qualifiers = REDMI_DEITADO)
    public void ceuVivo_videoDeProva_deitado() throws Exception { videoDoCeu("deitado"); }

    private void videoDoCeu(String nome) throws Exception {
        String pasta = System.getenv("CRICRI_CEU_VIDEO");
        org.junit.Assume.assumeTrue("só para o vídeo de prova", pasta != null && !pasta.isEmpty());
        File saida = new File(pasta, nome);
        assertTrue(saida.isDirectory() || saida.mkdirs());
        SelectorActivity tela = abrirPronto();
        View raiz = tela.getWindow().getDecorView();
        int n = 0;
        long t0 = android.os.SystemClock.uptimeMillis();
        StringBuilder marcas = new StringBuilder();
        for (int i = 0; i < 8 * 15; i++, n++) {
            ShadowLooper.idleMainLooper(66, TimeUnit.MILLISECONDS);
            quadro(raiz, saida, n);
        }
        long falta = tela.inicio.vidro().proximaCadente() - android.os.SystemClock.uptimeMillis() - 400;
        if (falta > 0) ShadowLooper.idleMainLooper(falta, TimeUnit.MILLISECONDS);
        marcas.append("pulo no quadro ").append(n).append(" para ").append(android.os.SystemClock.uptimeMillis() - t0).append(" ms\n");
        for (int i = 0; i < 36; i++, n++) {
            ShadowLooper.idleMainLooper(66, TimeUnit.MILLISECONDS);
            quadro(raiz, saida, n);
        }
        try (FileOutputStream out = new FileOutputStream(new File(saida, "marcas.txt"))) {
            out.write(marcas.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void quadro(View raiz, File pasta, int n) throws Exception {
        try (FileOutputStream out = new FileOutputStream(new File(pasta, String.format(java.util.Locale.ROOT, "%04d.png", n)))) {
            desenhar(raiz).compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private SelectorActivity abrir() {
        SelectorActivity a = Robolectric.buildActivity(SelectorActivity.class).setup().get();
        esperar();
        return a;
    }

    private SelectorActivity abrirPronto() throws Exception {
        instalarJogo();
        entrou(3600);
        ContaVisualDeTeste.guardar(ctx);
        seteMods();
        return abrir();
    }

    /** Os mesmos 7 mods do desenho, e 2 avisos por ler. */
    private void seteMods() {
        java.util.List<ModsManager.Mod> todos = ModsManager.catalog(ctx);
        int ligados = 0;
        for (ModsManager.Mod mod : todos) if (mod.hidden && mod.listed) ligados++;
        for (ModsManager.Mod mod : todos) {
            if (mod.hidden) continue;
            ModsManager.setEnabled(ctx, mod, ligados < 7);
            if (ligados < 7) ligados++;
        }
        CentralDeAvisos.esquecer(ctx);
        CentralDeAvisos.marcarLida(ctx, 41);
    }

    private void entrou(long segundos) {
        try {
            JSONObject corpo = new JSONObject().put("iss", "https://accounts.google.com").put("aud", Conta.CLIENTE_GOOGLE)
                    .put("sub", "123").put("name", "Teste 1").put("exp", System.currentTimeMillis() / 1000 + segundos);
            int f = Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP;
            String token = "eyJhbGciOiJSUzI1NiJ9." + Base64.encodeToString(corpo.toString().getBytes(StandardCharsets.UTF_8), f) + ".assinaturafalsa";
            Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void instalarJogo() {
        PackageInfo pi = new PackageInfo();
        pi.packageName = JOGO;
        pi.versionName = "2026.11.3";
        pi.applicationInfo = new ApplicationInfo();
        pi.applicationInfo.packageName = JOGO;
        pi.applicationInfo.sourceDir = "/nao/existe.apk";
        ShadowPackageManager pm = Shadow.extract(ctx.getPackageManager());
        pm.installPackage(pi);
        String png = System.getenv("CRICRI_ICONE_DO_JOGO");
        Bitmap b = png == null ? null : BitmapFactory.decodeFile(png);
        Drawable icone = b == null ? new ColorDrawable(0xFFFFDD2A) : new BitmapDrawable(ctx.getResources(), b);
        pm.setApplicationIcon(JOGO, icone);
    }

    private void semRede() {
        ((ShadowConnectivityManager) Shadow.extract(ctx.getSystemService(ConnectivityManager.class))).setDefaultNetworkActive(false);
    }

    // Shadow.extract, não Shadows.shadowOf: o segundo pede classes que o SDK 37 já não tem
    private static ShadowActivity sombra(Activity tela) { return Shadow.extract(tela); }

    private void redeVolta() {
        ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
        ShadowConnectivityManager s = Shadow.extract(cm);
        s.setDefaultNetworkActive(true);
        for (ConnectivityManager.NetworkCallback c : s.getNetworkCallbacks()) c.onAvailable(cm.getActiveNetwork());
        esperar();
    }

    private static void esquecerIntents(Activity tela) {
        while (sombra(tela).getNextStartedActivity() != null) { /* o que abriu antes */ }
    }

    /** O JOGAR chegou na abertura do jogo; sem os metadados do FusionCore (como nos testes), ele pede o arquivo numa janela. */
    private static boolean abriuOJogo(Activity tela) {
        Intent i = sombra(tela).getNextStartedActivity();
        Dialog d = ShadowDialog.getLatestDialog();
        return (i != null && i.getComponent() != null && BootstrapActivity.class.getName().equals(i.getComponent().getClassName()))
                || (d != null && d.isShowing() && d != FolhaDoLogin.ultima);
    }

    private static String texto(Activity a, int id) { return ((TextView) a.findViewById(id)).getText().toString(); }

    private static String rotulo(Activity a, int id) { return String.valueOf(a.findViewById(id).getContentDescription()); }

    private static void esperar() {
        for (int i = 0; i < 3; i++) ShadowLooper.idleMainLooper(300, TimeUnit.MILLISECONDS);
    }

    /** O Robolectric troca a configuração, mas não o tamanho da janela, como o Android faz ao virar. */
    private static void medir(Activity tela) {
        View raiz = tela.getWindow().getDecorView();
        android.util.DisplayMetrics m = tela.getResources().getDisplayMetrics();
        raiz.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(m.heightPixels, View.MeasureSpec.EXACTLY));
        raiz.layout(0, 0, raiz.getMeasuredWidth(), raiz.getMeasuredHeight());
    }

    private static Bitmap desenhar(View raiz) {
        Bitmap b = Bitmap.createBitmap(raiz.getWidth(), raiz.getHeight(), Bitmap.Config.ARGB_8888);
        raiz.draw(new Canvas(b));
        return b;
    }

    private static void foto(View raiz, String nome) {
        if (nome == null) return;
        try (FileOutputStream out = new FileOutputStream(new File(TELAS, nome + ".png"))) {
            desenhar(raiz).compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            throw new AssertionError("foto " + nome, e);
        }
    }
}
