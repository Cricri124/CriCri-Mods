package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Intent;
import android.os.PowerManager;
import android.provider.Settings;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowDisplayManager;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPowerManager;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;

/** "Seu celular está em 60 Hz": avisa quem dá para ajudar e nunca manda mexer à toa. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class AvisoDaTelaTest {
    private static final int NADA = AvisoDaTela.NADA, AJUSTE = AvisoDaTela.AJUSTE, BATERIA = AvisoDaTela.BATERIA;
    private final AvisoDaTela.Leitura tela = new AvisoDaTela.Leitura();
    private long agora = 100_000;
    private Activity jogo;

    /** O jogo de mentira anota o que tentou abrir; {@code fechadas} = as telas que este celular não tem ou não deixa abrir. */
    public static class Jogo extends Activity {
        final List<String> tentou = new ArrayList<>();
        final List<String> fechadas = new ArrayList<>();
        final List<String> proibidas = new ArrayList<>();
        @Override public void startActivity(Intent i) {
            String n = i.getComponent() != null ? i.getComponent().getShortClassName() : i.getAction();
            tentou.add(n);
            for (String f : fechadas) if (n.endsWith(f)) throw new ActivityNotFoundException(n);
            for (String p : proibidas) if (n.endsWith(p)) throw new SecurityException("not exported");
        }
    }

    @Before
    public void comeca() {
        AvisoDaTela.zerar();
        ReflectionHelpers.setStaticField(AvisoDaTela.class, "ouvindo", false);
        AvisoDaTela.relogio = () -> agora;
        AvisoDaTela.leitor = a -> copia(tela);
        tela.taxas = new int[] {60, 90, 120};
        painel(60);
        jogo = Robolectric.buildActivity(Jogo.class).setup().get();
    }

    @After
    public void acaba() {
        AvisoDaTela.zerar();
        AvisoDaTela.relogio = android.os.SystemClock::elapsedRealtime;
        AvisoDaTela.leitor = AvisoDaTela.DO_ANDROID;
    }

    private static AvisoDaTela.Leitura copia(AvisoDaTela.Leitura l) {
        AvisoDaTela.Leitura c = new AvisoDaTela.Leitura();
        c.hzDaTela = l.hzDaTela; c.hzDoJogo = l.hzDoJogo; c.ajuste = l.ajuste; c.economia = l.economia; c.quente = l.quente; c.taxas = l.taxas;
        return c;
    }

    private void painel(int hz) { tela.hzDaTela = tela.hzDoJogo = hz; }

    private void passa(long ms) { agora += ms; }

    /** O mod perguntando, com a thread da tela em dia. */
    private int tipo(int fps) {
        AvisoDaTela.estado(fps);
        ShadowLooper.idleMainLooper();
        return AvisoDaTela.estado(fps) & 3;
    }

    // ---------------- a regra ----------------

    private int regra(int escolhido, long baixaHaMs, boolean jaAvisando, boolean jaSubiu, boolean aoAbrir) {
        return AvisoDaTela.decidir(escolhido, tela, baixaHaMs, jaAvisando, jaSubiu, aoAbrir);
    }

    @Test
    public void xiaomiEm60_escolheu90ou120_avisaDepoisDoTempoDaTela() {
        tela.ajuste = 60;
        assertEquals("ainda subindo", NADA, regra(120, 1999, false, false, false));
        assertEquals(AJUSTE, regra(120, 2000, false, false, false));
        assertEquals(AJUSTE, regra(90, 2000, false, false, false));
        assertEquals("60 não precisa de nada", NADA, regra(60, 9000, false, false, true));
        assertEquals("30 também não", NADA, regra(30, 9000, false, false, true));
        assertEquals("do jogo", NADA, regra(0, 9000, false, false, true));
    }

    @Test
    public void telaJaNaTaxa_semAviso() {
        tela.ajuste = 60;   // mesmo com a configuração estranha: a tela é que manda
        painel(120);
        assertEquals(NADA, regra(120, 9000, false, true, true));
        painel(119);
        assertEquals("119,88 é 120", NADA, regra(120, 9000, false, false, true));
        painel(120);
        assertEquals("120 serve para 90", NADA, regra(90, 9000, false, false, true));
    }

    @Test
    public void aparelhoSoDe60_nunca() {
        tela.taxas = new int[] {60};
        tela.ajuste = 60;
        assertEquals("120 veio salvo de outro celular", NADA, regra(120, 9000, false, false, true));
    }

    @Test
    public void celularQueNaoDizNada_soAvisaSeOJogoAbriuPedindo() {
        assertEquals("acabou de tocar em 120: talvez só suba ao reabrir", NADA, regra(120, 60_000, false, false, false));
        assertEquals("abriu pedindo 120 e nunca subiu", AJUSTE, regra(120, 2000, false, false, true));
        assertEquals("já subiu uma vez: baixou sozinha", NADA, regra(120, 60_000, false, true, true));
        tela.quente = true;
        assertEquals("está quente: as configurações não resolvem", NADA, regra(120, 60_000, false, false, true));
    }

    @Test
    public void configuracaoJaLiberada_naoMandaMexer() {
        tela.ajuste = 120;
        assertEquals(NADA, regra(120, 60_000, false, false, true));
        tela.ajuste = AvisoDaTela.SEM_LIMITE;   // Samsung "Adaptável"
        assertEquals(NADA, regra(120, 60_000, false, false, true));
        tela.ajuste = 90;
        assertEquals("90 não chega para 120", AJUSTE, regra(120, 60_000, false, false, true));
        assertEquals("mas serve para 90", NADA, regra(90, 60_000, false, false, true));
    }

    @Test
    public void economiaDeBateria() {
        tela.economia = true;
        assertEquals("celular que não diz a escolha", BATERIA, regra(120, 2000, false, false, false));
        tela.ajuste = 120;
        assertEquals("a escolha está certa: é a bateria", BATERIA, regra(120, 2000, false, false, true));
        tela.ajuste = 60;
        assertEquals("os dois: primeiro a escolha (sem ela a bateria não adianta)", AJUSTE, regra(120, 2000, false, false, true));
        // Android 13+: o painel fica em 120 e só o app é segurado em 60
        tela.ajuste = 0;
        painel(120);
        tela.hzDoJogo = 60;
        assertEquals(BATERIA, regra(120, 2000, false, true, true));
    }

    @Test
    public void modoDeJogoSegurandoSoOApp_semAviso() {
        painel(120);
        tela.hzDoJogo = 60;
        tela.ajuste = 60;
        assertEquals(NADA, regra(120, 60_000, false, false, true));
    }

    @Test
    public void quaisTaxasDizer() {
        int[] note13 = {60, 90, 120};
        assertArrayEquals(new int[] {120, 0}, AvisoDaTela.sugestoes(note13, 120));
        assertArrayEquals(new int[] {90, 120}, AvisoDaTela.sugestoes(note13, 90));
        assertArrayEquals("painel sem 90", new int[] {120, 0}, AvisoDaTela.sugestoes(new int[] {60, 120}, 90));
        assertArrayEquals(new int[] {90, 0}, AvisoDaTela.sugestoes(new int[] {60, 90}, 90));
        assertArrayEquals(new int[] {120, 0}, AvisoDaTela.sugestoes(new int[] {60, 120, 144}, 120));
        assertArrayEquals("painel de 144", new int[] {144, 0}, AvisoDaTela.sugestoes(new int[] {60, 144}, 120));
    }

    @Test
    public void umNumeroSo_oModLeDeVolta() {
        int n = AvisoDaTela.empacotar(AJUSTE, 60, 90, 120);
        assertEquals(AJUSTE, n & 3);
        assertEquals(60, n >>> 2 & 1023);
        assertEquals(90, n >>> 12 & 1023);
        assertEquals(120, n >>> 22);
        assertEquals("o valor que o teste do mod usa", 503_685_361, n);
    }

    // ---------------- a história inteira ----------------

    @Test
    public void escolheu120NoJogo_mudouNasConfiguracoes_oAvisoSome() {
        tela.ajuste = 60;
        AvisoDaTela.janelaDoJogo(jogo, 60);
        passa(10_000);
        assertEquals(NADA, tipo(60));
        assertEquals("acabou de tocar", NADA, tipo(120));
        passa(1500);
        assertEquals(NADA, tipo(120));
        passa(600);
        assertEquals(AJUSTE, tipo(120));
        int n = AvisoDaTela.estado(120);
        assertEquals(60, n >>> 2 & 1023);
        assertEquals(120, n >>> 12 & 1023);
        // foi às configurações e voltou sem mudar: o aviso não pisca
        passa(20_000);
        AvisoDaTela.janelaDoJogo(jogo, 120);
        assertEquals(AJUSTE, AvisoDaTela.estado(120) & 3);
        // foi de novo e mudou: na volta já não há aviso, nem no primeiro quadro
        passa(20_000);
        tela.ajuste = 120;
        AvisoDaTela.janelaDoJogo(jogo, 120);
        assertEquals(NADA, AvisoDaTela.estado(120) & 3);
        painel(120);
        AvisoDaTela.ler(jogo);
        assertEquals(NADA, AvisoDaTela.estado(120) & 3);
    }

    @Test
    public void aTelaSobe_oAvisoSomeNaPerguntaSeguinte() {
        tela.ajuste = 60;
        AvisoDaTela.janelaDoJogo(jogo, 120);
        passa(5000);
        assertEquals("ao abrir a aba o aviso já está pronto", AJUSTE, AvisoDaTela.estado(120) & 3);
        painel(120);
        AvisoDaTela.ler(jogo);   // o Android avisou que a tela mudou
        assertEquals(NADA, AvisoDaTela.estado(120) & 3);
    }

    @Test
    public void samsungQueSobeSozinho_nuncaAvisa() {
        tela.ajuste = AvisoDaTela.SEM_LIMITE;
        AvisoDaTela.janelaDoJogo(jogo, 60);
        assertEquals(NADA, tipo(120));
        passa(300);
        painel(120);
        AvisoDaTela.ler(jogo);
        passa(5000);
        assertEquals(NADA, tipo(120));
        // ninguém toca na tela e ela descansa em 60
        painel(60);
        AvisoDaTela.ler(jogo);
        passa(60_000);
        assertEquals(NADA, tipo(120));
    }

    @Test
    public void celularQueSoSobeAoReabrir_naoMandaMexer() {
        AvisoDaTela.janelaDoJogo(jogo, 60);
        assertEquals(NADA, tipo(120));
        passa(60_000);
        assertEquals("nesta abertura, nada", NADA, tipo(120));
        AvisoDaTela.janelaDoJogo(jogo, 120);   // voltou de outro app: ainda é a mesma abertura
        passa(60_000);
        assertEquals(NADA, tipo(120));
        AvisoDaTela.zerar();                   // fechou e abriu o jogo
        painel(120);
        AvisoDaTela.janelaDoJogo(jogo, 120);
        passa(60_000);
        assertEquals("reabriu e subiu", NADA, tipo(120));
    }

    @Test
    public void celularQueNaoDizNada_reabriuEContinuaEm60_avisa() {
        AvisoDaTela.janelaDoJogo(jogo, 120);
        assertEquals(NADA, tipo(120));
        passa(2100);
        assertEquals(AJUSTE, tipo(120));
    }

    @Test
    public void economiaLigadaComOJogoAberto_eDesligada() {
        AvisoDaTela.janelaDoJogo(jogo, 120);
        painel(120);
        AvisoDaTela.ler(jogo);
        passa(5000);
        assertEquals(NADA, tipo(120));
        tela.economia = true;
        painel(60);
        AvisoDaTela.ler(jogo);
        passa(2100);
        assertEquals(BATERIA, tipo(120));
        tela.economia = false;
        painel(120);
        AvisoDaTela.ler(jogo);
        assertEquals(NADA, AvisoDaTela.estado(120) & 3);
    }

    @Test
    public void semJogo_oModRecebeZero() {
        assertEquals(0, AvisoDaTela.estado(120));
    }

    /** Uma tela de 60, 90 e 120 Hz, como a do Note 13. Os números dos modos são 0, 5 e 7 de propósito: o pedido é pelo número do modo, não pela taxa. */
    private void telaDe120() {
        android.view.Display.Mode m = jogo.getWindowManager().getDefaultDisplay().getMode();
        ShadowDisplayManager.setSupportedModes(0, modo(m, m.getModeId(), 60f), modo(m, 5, 90f), modo(m, 7, 120f));
    }

    private static android.view.Display.Mode modo(android.view.Display.Mode m, int id, float hz) {
        return ReflectionHelpers.callConstructor(android.view.Display.Mode.class,
                ReflectionHelpers.ClassParameter.from(int.class, id),
                ReflectionHelpers.ClassParameter.from(int.class, m.getPhysicalWidth()),
                ReflectionHelpers.ClassParameter.from(int.class, m.getPhysicalHeight()),
                ReflectionHelpers.ClassParameter.from(float.class, hz));
    }

    private int pedido() {
        return jogo.getWindow().getAttributes().preferredDisplayModeId;
    }

    /** Trocou a escolha no jogo: o app pede a taxa na hora (antes só pedia ao abrir ou voltar). */
    @Test
    public void trocouAEscolha_oAppPedeDeNovo() {
        telaDe120();
        AvisoDaTela.janelaDoJogo(jogo, 60);
        assertEquals("não havia pedido", 0, pedido());
        for (int i = 0; i < 50; i++) AvisoDaTela.estado(120);   // o mod pergunta a cada quadro
        assertEquals("a thread do jogo não mexe na janela", 0, pedido());
        ShadowLooper.idleMainLooper();
        assertEquals("120", 7, pedido());
        tipo(90);
        assertEquals("90", 5, pedido());
        tipo(0);
        assertEquals("perfil Original: o pedido sai", 0, pedido());
    }

    /** 50 quadros por segundo perguntando: uma leitura por segundo, e o pedido uma vez só. */
    @Test
    public void perguntarTodoQuadro_leUmaVezPorSegundo() {
        int[] leituras = {0};
        AvisoDaTela.leitor = a -> { leituras[0]++; return copia(tela); };
        AvisoDaTela.janelaDoJogo(jogo, 120);
        assertEquals(1, leituras[0]);
        for (int i = 0; i < 500; i++) {
            passa(20);
            AvisoDaTela.estado(120);
            ShadowLooper.idleMainLooper();
        }
        assertEquals("10 s", 11, leituras[0]);
    }

    /** Tela adaptável: 100 trocas de taxa por segundo com a aba fechada = uma leitura. Com ela aberta, a troca é lida na hora. */
    @Test
    public void aTelaTrocaOTempoTodo_leSoUmaVezPorSegundo() {
        int[] leituras = {0};
        AvisoDaTela.leitor = a -> { leituras[0]++; return copia(tela); };
        AvisoDaTela.janelaDoJogo(jogo, 120);
        for (int i = 0; i < 100; i++) AvisoDaTela.mudou();
        ShadowLooper.idleMainLooper(900, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1, leituras[0]);
        ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(2, leituras[0]);
        AvisoDaTela.estado(120);
        painel(120);
        AvisoDaTela.mudou();
        ShadowLooper.idleMainLooper();
        assertEquals(3, leituras[0]);
        assertEquals(120, AvisoDaTela.estado(120) >>> 2 & 1023);
    }

    /** A leitura de verdade com o painel de 120: o jogo segurado em 60 e as três taxas do aparelho. */
    @Test
    public void aLeituraDeVerdade_painelDe120() {
        telaDe120();
        AvisoDaTela.Leitura l = AvisoDaTela.DO_ANDROID.ler(jogo);
        assertArrayEquals(new int[] {60, 90, 120}, l.taxas);
        assertEquals(60, l.hz());
        assertEquals(AJUSTE, AvisoDaTela.decidir(120, l, 9000, false, false, true));
    }

    // ---------------- as configurações do celular (só leitura) ----------------

    @Test
    public void leAEscolhaDaPessoa() {
        ContentResolver r = RuntimeEnvironment.getApplication().getContentResolver();
        assertEquals("nada à vista", 0, AvisoDaTela.escolhaNasConfiguracoes(r, "motorola"));
        Settings.System.putString(r, "peak_refresh_rate", "60.0");
        assertEquals("Android puro em 60", 60, AvisoDaTela.escolhaNasConfiguracoes(r, "Google"));
        Settings.System.putString(r, "peak_refresh_rate", "Infinity");
        assertEquals(AvisoDaTela.SEM_LIMITE, AvisoDaTela.escolhaNasConfiguracoes(r, "Google"));
        Settings.System.putString(r, "peak_refresh_rate", "lixo");
        assertEquals(0, AvisoDaTela.escolhaNasConfiguracoes(r, "Google"));
        Settings.Secure.putString(r, "refresh_rate_mode", "0");
        assertEquals("Samsung no Padrão", 60, AvisoDaTela.escolhaNasConfiguracoes(r, "samsung"));
        Settings.Secure.putString(r, "refresh_rate_mode", "1");
        assertEquals(AvisoDaTela.SEM_LIMITE, AvisoDaTela.escolhaNasConfiguracoes(r, "samsung"));
        Settings.Secure.putString(r, "miui_refresh_rate", "60");
        assertEquals("Xiaomi sem a chave da pessoa", 60, AvisoDaTela.escolhaNasConfiguracoes(r, "Xiaomi"));
        Settings.Secure.putString(r, "user_refresh_rate", "120");
        assertEquals("Xiaomi: a escolha da pessoa manda", 120, AvisoDaTela.escolhaNasConfiguracoes(r, "Xiaomi"));
    }

    @Test
    public void aLeituraDeVerdade_naoQuebraEVeAEconomia() {
        AvisoDaTela.Leitor real = AvisoDaTela.DO_ANDROID;
        PowerManager pm = (PowerManager) jogo.getSystemService(Activity.POWER_SERVICE);
        ((ShadowPowerManager) Shadow.extract(pm)).setIsPowerSaveMode(true);
        AvisoDaTela.Leitura l = real.ler(jogo);
        assertEquals(60, l.hzDaTela);
        assertEquals(60, l.maior());
        assertTrue(l.economia);
        assertEquals("tela só de 60: nunca avisa", NADA, AvisoDaTela.decidir(120, l, 9000, false, false, true));
    }

    // ---------------- o botão ----------------

    private Jogo jogoAberto() {
        AvisoDaTela.janelaDoJogo(jogo, 120);
        return (Jogo) jogo;
    }

    @Test
    public void botao_xiaomi_abreATaxaDeAtualizacao() {
        Jogo j = jogoAberto();
        AvisoDaTela.abrirConfiguracoes(AJUSTE);
        ShadowLooper.idleMainLooper();
        assertEquals(1, j.tentou.size());
        assertTrue(j.tentou.get(0), j.tentou.get(0).contains("RefreshRate"));
        assertTrue("o jogo continua aberto", !j.isFinishing());
    }

    @Test
    public void botao_semATelaDaXiaomi_abreATela() {
        Jogo j = jogoAberto();
        j.fechadas.add(".NewRefreshRateActivity");
        j.proibidas.add(".RefreshRateActivity");   // existe, mas fechada para outros apps
        AvisoDaTela.abrirConfiguracoes(AJUSTE);
        ShadowLooper.idleMainLooper();
        assertEquals(Settings.ACTION_DISPLAY_SETTINGS, j.tentou.get(j.tentou.size() - 1));
        assertEquals(3, j.tentou.size());
    }

    @Test
    public void botao_bateria() {
        Jogo j = jogoAberto();
        AvisoDaTela.abrirConfiguracoes(BATERIA);
        ShadowLooper.idleMainLooper();
        assertEquals(Settings.ACTION_BATTERY_SAVER_SETTINGS, j.tentou.get(0));
        assertEquals(1, j.tentou.size());
    }

    @Test
    public void botao_nadaAbre_naoQuebra() {
        Jogo j = jogoAberto();
        j.fechadas.add("");
        assertNull(AvisoDaTela.abrir(j, AvisoDaTela.caminhos(AJUSTE)));
        AvisoDaTela.abrirConfiguracoes(AJUSTE);
        ShadowLooper.idleMainLooper();
        assertTrue(!j.isFinishing());
    }
}
