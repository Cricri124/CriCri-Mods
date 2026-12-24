package dev.allofus.fusioncore.tools;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * (23/12/2026) "Seu celular está em 60 Hz": quem escolhe 90 ou 120 FPS no jogo com a tela do celular presa em 60 Hz não ganha nada, e o
 * jogo não tem como mudar isso sozinho. Medido no Note 13: de fábrica o HyperOS deixa a tela em 60 e ignora o pedido do app
 * (preferredDisplayModeId + setFrameRate); com a taxa em 120 nas configurações, a tela sobe na hora, com o jogo aberto.
 *
 * <p>Quem desenha o aviso é o mod Otimização (aba Gráficos). Aqui mora o que só o Android sabe: a taxa de verdade da tela, a escolha da
 * pessoa nas configurações, a economia de bateria, e a abertura da tela certa. O mod chama {@link #estado} a cada quadro com a aba aberta:
 * ela só faz conta com números já lidos (as leituras são na thread da tela), então não custa nada no quadro do jogo.
 *
 * <p>Sem alarme falso, que é o mais importante aqui: ver {@link #decidir}. Nada é escrito nas configurações e nenhuma permissão é usada.
 */
public final class AvisoDaTela {
    private static final String TAG = "CriCriMods";

    static final int NADA = 0;
    /** A taxa escolhida nas configurações do celular está abaixo do FPS escolhido no jogo. */
    static final int AJUSTE = 1;
    /** A economia de bateria está segurando a tela. */
    static final int BATERIA = 2;

    /** O tempo que a tela tem para subir depois do pedido do app. */
    static final long ESPERA_MS = 2000;
    static final long RELER_MS = 1000;
    /** A configuração da pessoa deixa a tela subir, sem dizer um número (Samsung "adaptável", Android puro sem limite). */
    static final int SEM_LIMITE = 999;

    private AvisoDaTela() {
    }

    /** O que se sabe agora sobre a tela. As taxas são números inteiros (59,94 = 60); 0 = não se sabe. */
    static final class Leitura {
        int hzDaTela;          // o modo em que o painel está
        int hzDoJogo;          // o que o Android deixa este app usar (o modo de jogo e a economia podem segurar só ele)
        int ajuste;            // o que a pessoa escolheu nas configurações do celular (0 = este aparelho não diz)
        boolean economia, quente;
        int[] taxas = {};      // as que o painel tem, da menor para a maior

        int hz() {
            return hzDoJogo > 0 && hzDoJogo < hzDaTela ? hzDoJogo : hzDaTela;
        }

        int maior() {
            return taxas.length == 0 ? 0 : taxas[taxas.length - 1];
        }
    }

    // ---------------- a regra (pura, com teste) ----------------

    static boolean serve(int hz, int escolhido) {
        return hz + 2 >= escolhido;
    }

    /**
     * Avisa só quando dá para dizer à pessoa o que segura a tela:
     * <ul>
     * <li>o próprio celular diz que a escolha dela está abaixo (Xiaomi, Samsung no modo padrão, Android puro): certeza;</li>
     * <li>a economia de bateria está ligada: ela segura a tela em 60 no Android inteiro;</li>
     * <li>o celular não diz nada: só se o jogo já ABRIU pedindo essa taxa e a tela nunca subiu. Assim, em aparelho que só sobe ao
     * reabrir o jogo, quem acabou de tocar em 120 não é mandado mexer à toa; e quem viu a tela subir uma vez (e descer porque
     * parou de tocar ou porque esquentou) também não.</li>
     * </ul>
     */
    static int decidir(int escolhido, Leitura l, long baixaHaMs, boolean jaAvisando, boolean jaSubiu, boolean pedidoAoAbrir) {
        if (l == null || escolhido < 90 || l.hz() <= 0) return NADA;
        if (serve(l.hz(), escolhido) || !serve(l.maior(), escolhido)) return NADA;   // já está lá, ou o painel não chega lá
        if (!jaAvisando && baixaHaMs < ESPERA_MS) return NADA;
        boolean painelBaixo = !serve(l.hzDaTela, escolhido);
        if (painelBaixo && l.ajuste > 0 && !serve(l.ajuste, escolhido)) return AJUSTE;
        if (l.economia) return BATERIA;
        if (!painelBaixo || l.ajuste > 0) return NADA;   // quem segura é outra coisa (modo de jogo, calor): as configurações de tela não resolvem
        return jaSubiu || !pedidoAoAbrir || l.quente ? NADA : AJUSTE;
    }

    /** As taxas para dizer à pessoa: a escolhida, ou a primeira acima dela que o painel tem. Quem escolheu 90 lê "90 ou 120" (há celular que só oferece 60 e 120). */
    static int[] sugestoes(int[] taxas, int escolhido) {
        int primeira = 0, segunda = 0;
        for (int t : taxas) {
            if (!serve(t, escolhido)) continue;
            if (primeira == 0) primeira = t;
            else if (segunda == 0 && t > primeira) segunda = t;
        }
        if (Math.abs(primeira - escolhido) > 2 || escolhido >= 120) segunda = 0;
        return new int[] {primeira, segunda};
    }

    /** Tudo num número só, que atravessa a ponte do Unity sem criar texto: 2 bits do tipo, 10 da taxa de agora, 10 e 10 das sugestões. */
    static int empacotar(int tipo, int hz, int primeira, int segunda) {
        return (tipo & 3) | (Math.min(hz, 1023) & 1023) << 2 | (Math.min(primeira, 1023) & 1023) << 12 | (Math.min(segunda, 511) & 511) << 22;
    }

    // ---------------- o que o jogo está pedindo ----------------

    private static WeakReference<Activity> jogo = new WeakReference<>(null);
    private static int escolhido = -1;
    private static boolean pedidoAoAbrir, jaSubiu, avisando, lendo, leituraMarcada;
    private static long baixaDesde, lidoEm, perguntouEm;
    private static Leitura ultima;
    private static boolean ouvindo;

    /** Só o teste troca: de onde vem a leitura e o relógio. */
    interface Leitor { Leitura ler(Activity a); }
    static final Leitor DO_ANDROID = AvisoDaTela::lerDoAndroid;
    static Leitor leitor = DO_ANDROID;
    interface Relogio { long agora(); }
    static Relogio relogio = SystemClock::elapsedRealtime;

    static synchronized void zerar() {
        jogo = new WeakReference<>(null);
        escolhido = -1;
        pedidoAoAbrir = jaSubiu = avisando = lendo = leituraMarcada = false;
        baixaDesde = lidoEm = perguntouEm = 0;
        ultima = null;
    }

    /** Do {@link Otimizacoes#pedirTaxaDaTela(Activity)}, na thread da tela: a janela do jogo abriu ou voltou, e o app acabou de pedir {@code fps}. */
    static void janelaDoJogo(Activity a, int fps) {
        synchronized (AvisoDaTela.class) {
            boolean abriu = jogo.get() != a;
            jogo = new WeakReference<>(a);
            if (abriu || fps != escolhido) {
                trocou(fps);
                pedidoAoAbrir = abriu;
            } else if (!avisando) {
                baixaDesde = relogio.agora();   // voltou de outro app: a tela ganha o tempo dela de novo. Se o aviso já estava ali, ele não pisca.
            }
        }
        ouvir(a);
        ler(a);
    }

    private static void trocou(int fps) {
        escolhido = fps;
        jaSubiu = avisando = pedidoAoAbrir = false;
        baixaDesde = relogio.agora();
    }

    // ---------------- o que o mod chama (ponte do Unity) ----------------

    /**
     * O mod Otimização, a cada quadro com a aba Gráficos aberta. {@code fps} = o limite escolhido (0 = o do próprio jogo). Se ele mudou, o
     * app pede a taxa nova na hora (antes só pedia ao abrir ou voltar para o jogo). Devolve {@link #empacotar}.
     */
    public static int estado(int fps) {
        try {
            Activity a;
            boolean pedir = false, reler = false;
            int resposta;
            synchronized (AvisoDaTela.class) {
                a = jogo.get();
                if (a == null) return 0;
                long agora = relogio.agora();
                perguntouEm = agora;
                if (fps != escolhido) {
                    trocou(fps);
                    pedir = true;
                } else if (!lendo && agora - lidoEm >= RELER_MS) {
                    reler = true;
                }
                if (pedir || reler) lendo = true;
                resposta = conta(agora);
            }
            if (pedir || reler) {
                final boolean novo = pedir;
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (novo) Otimizacoes.pedirTaxaDaTela(a, fps, 0);
                    ler(a);
                });
            }
            return resposta;
        } catch (Throwable t) {
            Log.w(TAG, "AvisoDaTela.estado: " + t);
            return 0;
        }
    }

    private static int conta(long agora) {
        Leitura l = ultima;
        if (l == null) return 0;
        int tipo = decidir(escolhido, l, agora - baixaDesde, avisando, jaSubiu, pedidoAoAbrir);
        avisando = tipo != NADA;
        int[] s = sugestoes(l.taxas, escolhido);
        return empacotar(tipo, l.hz(), s[0], s[1]);
    }

    /** O botão do aviso. Abre por cima do jogo (que só fica em pausa, como em qualquer troca de app) e o "voltar" cai de novo nele. */
    public static void abrirConfiguracoes(int tipo) {
        try {
            final Activity a;
            synchronized (AvisoDaTela.class) { a = jogo.get(); }
            if (a == null) return;
            a.runOnUiThread(() -> abrir(a, caminhos(tipo)));
        } catch (Throwable t) {
            Log.w(TAG, "AvisoDaTela.abrirConfiguracoes: " + t);
        }
    }

    // ---------------- a tela do sistema ----------------

    private static final String XIAOMI = "com.xiaomi.misettings";

    /** Da mais perto da opção para a mais geral. */
    static List<Intent> caminhos(int tipo) {
        List<Intent> l = new ArrayList<>();
        if (tipo == BATERIA) {
            l.add(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS));
            l.add(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY));
        } else {
            // a tela "Taxa de atualização" da Xiaomi (o nome mudou no HyperOS). Em outro aparelho não existe e o próximo atende.
            l.add(new Intent().setComponent(new ComponentName(XIAOMI, XIAOMI + ".display.RefreshRate.NewRefreshRateActivity")));
            l.add(new Intent().setComponent(new ComponentName(XIAOMI, XIAOMI + ".display.RefreshRate.RefreshRateActivity")));
            l.add(new Intent(Settings.ACTION_DISPLAY_SETTINGS));
        }
        l.add(new Intent(Settings.ACTION_SETTINGS));
        return l;
    }

    /**
     * A primeira que abrir. Quem diz se ela existe e se outro app pode abrir é o próprio Android, ao abrir: perguntar antes
     * (resolveActivity) exigiria declarar os pacotes no manifesto, e sem isso a resposta é sempre "não existe".
     */
    static Intent abrir(Activity a, List<Intent> caminhos) {
        for (Intent i : caminhos) {
            try {
                a.startActivity(i);
                Log.i(TAG, "Tela: abri " + (i.getComponent() != null ? i.getComponent().getShortClassName() : i.getAction()));
                return i;
            } catch (RuntimeException e) {   // não existe (ActivityNotFoundException) ou é fechada para outros apps (SecurityException)
                Log.i(TAG, "Tela: sem " + (i.getComponent() != null ? i.getComponent().getShortClassName() : i.getAction()) + " (" + e.getClass().getSimpleName() + ")");
            }
        }
        return null;
    }

    // ---------------- as leituras (thread da tela) ----------------

    private static void ouvir(Activity a) {
        if (ouvindo) return;
        try {
            DisplayManager dm = (DisplayManager) a.getSystemService(Context.DISPLAY_SERVICE);
            if (dm == null) return;
            // a tela subiu: o número muda aqui, e o quadro seguinte do jogo já tira o aviso
            dm.registerDisplayListener(new DisplayManager.DisplayListener() {
                @Override public void onDisplayAdded(int id) { }
                @Override public void onDisplayRemoved(int id) { }
                @Override public void onDisplayChanged(int id) { mudou(); }
            }, new Handler(Looper.getMainLooper()));
            ouvindo = true;
        } catch (RuntimeException e) {
            Log.w(TAG, "AvisoDaTela.ouvir: " + e);
        }
    }

    /**
     * O Android avisou que a tela mudou. Com a aba aberta, lê na hora. Com ela fechada, junta os avisos e lê no máximo uma vez por segundo: em
     * tela adaptável a taxa sobe e desce o tempo todo durante a partida.
     */
    static void mudou() {
        long espera;
        synchronized (AvisoDaTela.class) {
            if (leituraMarcada || jogo.get() == null) return;
            leituraMarcada = true;
            espera = perguntouEm > 0 && relogio.agora() - perguntouEm < RELER_MS ? 0 : RELER_MS;
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            Activity a;
            synchronized (AvisoDaTela.class) {
                leituraMarcada = false;
                a = jogo.get();
            }
            if (a != null) ler(a);
        }, espera);
    }

    static void ler(Activity a) {
        Leitura nova = null;
        try { nova = leitor.ler(a); } catch (RuntimeException e) { Log.w(TAG, "AvisoDaTela.ler: " + e); }
        synchronized (AvisoDaTela.class) {
            long agora = relogio.agora();
            lendo = false;
            lidoEm = agora;
            if (nova == null) return;
            boolean antesServia = ultima != null && serve(ultima.hz(), escolhido);
            boolean serve = serve(nova.hz(), escolhido);
            if (serve) jaSubiu = true;
            else if (antesServia) baixaDesde = agora;
            if (ultima == null || ultima.hz() != nova.hz() || ultima.ajuste != nova.ajuste || ultima.economia != nova.economia)
                Log.i(TAG, "Tela: " + nova.hzDaTela + " Hz (jogo " + nova.hzDoJogo + "), escolhido " + escolhido + ", configuracao " + nova.ajuste
                        + (nova.economia ? ", economia de bateria" : "") + (nova.quente ? ", quente" : ""));
            ultima = nova;
        }
    }

    private static Leitura lerDoAndroid(Activity a) {
        Display d = a.getWindowManager().getDefaultDisplay();
        if (d == null) return null;
        Leitura l = new Leitura();
        Display.Mode atual = d.getMode();
        l.hzDaTela = Math.round(atual.getRefreshRate());
        l.hzDoJogo = Math.round(d.getRefreshRate());
        java.util.TreeSet<Integer> taxas = new java.util.TreeSet<>();
        for (Display.Mode m : d.getSupportedModes())
            if (m.getPhysicalWidth() == atual.getPhysicalWidth() && m.getPhysicalHeight() == atual.getPhysicalHeight()) taxas.add(Math.round(m.getRefreshRate()));
        l.taxas = new int[taxas.size()];
        int k = 0;
        for (int t : taxas) l.taxas[k++] = t;
        l.ajuste = escolhaNasConfiguracoes(a.getContentResolver(), Build.MANUFACTURER);
        PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            l.economia = pm.isPowerSaveMode();
            l.quente = Build.VERSION.SDK_INT >= 29 && pm.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE;
        }
        return l;
    }

    /**
     * A taxa que a pessoa escolheu nas configurações do celular, onde o fabricante a deixa à vista de qualquer app (só leitura):
     * Xiaomi (medido no Note 13), Samsung ("Suavidade dos movimentos") e Android puro. 0 = este aparelho não diz.
     */
    static int escolhaNasConfiguracoes(ContentResolver r, String fabricante) {
        for (String chave : new String[] {"user_refresh_rate", "miui_refresh_rate"}) {
            int v = Math.round(numero(r, true, chave));
            if (v > 0) return v;
        }
        if ("samsung".equalsIgnoreCase(fabricante)) {
            float modo = numero(r, true, "refresh_rate_mode");
            if (modo >= 0) return modo == 0 ? 60 : SEM_LIMITE;   // 0 = Padrão (60 Hz); os outros são Adaptável/Alta
        }
        float pico = numero(r, false, "peak_refresh_rate");
        if (pico <= 0) return 0;
        return pico >= SEM_LIMITE ? SEM_LIMITE : Math.round(pico);
    }

    private static float numero(ContentResolver r, boolean secure, String chave) {
        try {
            String s = secure ? Settings.Secure.getString(r, chave) : Settings.System.getString(r, chave);
            return s == null ? -1f : Float.parseFloat(s.trim());
        } catch (RuntimeException e) {   // chave fechada para apps (SecurityException) ou que não é número
            return -1f;
        }
    }
}
