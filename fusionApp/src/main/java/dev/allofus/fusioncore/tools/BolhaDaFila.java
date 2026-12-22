package dev.allofus.fusioncore.tools;

import android.app.Activity;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import dev.allofus.fusioncore.EntradaRapidaActivity;
import dev.allofus.fusioncore.R;
import dev.allofus.fusioncore.hooks.GameRuntime;

/**
 * CriCri Mods (16/11/2026, o CriCri: "dá pra deixar o mod fazer o jogo sobrepor em outros aplicativos? aí fica uma janela da sua posição na
 * fila e se você tá subindo ou descendo"; "a pessoa assiste a live e na vez entra automaticamente e com uma notificação").
 * <p>A JANELINHA DA FILA DA LIVE: um serviço em primeiro plano (o aviso fixo que o Android exige) que, enquanto a pessoa está na fila,
 * pergunta a vez ao servidor do CRICRI BR (GET /api/mod/fila, com a chave do mod guardada pelo {@link ChaveBr}; só HTTPS, nunca pacote
 * do jogo) e:</p>
 * <ul>
 *   <li>com a permissão "Sobrepor a outros apps": uma bolha por cima de qualquer app (a live na Twitch, no YouTube...) com a posição, a
 *   seta de subiu e a chance da cadeira sorteada; arrastável; tocar abre o jogo. Some quando o jogo está na frente;</li>
 *   <li>no EMBARQUE (a pessoa joga na próxima partida) e na VEZ: vibra e abre o jogo sozinho ({@link EntradaRapidaActivity}: abre ou traz
 *   de volta o jogo; com a bolha visível o Android deixa o app abrir a tela). Dentro do jogo, a pessoa toca em ESTOU AQUI (na fila clássica não
 *   precisa) e o mod entra na sala quando abre a vaga;</li>
 *   <li>sem a permissão: o aviso fixo mostra a posição, e na vez vira um aviso "É a sua vez!" que abre o jogo ao tocar.</li>
 * </ul>
 * <p>Quem liga é o app, quando a pessoa entra na fila por ele ({@link #naFila}), e o mod do jogo ({@link #ligar(String)}, pela ponte do
 * Unity); o serviço para sozinho quando ela sai da fila ou entra na sala. Se o Android fechar o jogo por falta de memória, o serviço volta
 * sozinho e abre o jogo na vez. A chave nunca vai para log, URL nem erro.</p>
 */
public final class BolhaDaFila extends Service {
    private static final String TAG = "CriCriFila";
    private static final String CANAL = "fila_da_live";
    private static final String CANAL_VEZ = "fila_da_live_vez";
    private static final int ID = 7101;
    private static final int ID_VEZ = 7102;
    private static final String PREFS = "fila_da_live";
    /** Só estes servidores (o do jogo e o de teste). */
    private static final String PRODUCAO = "https://cricribr.com.br";
    private static final String TESTE = "https://cricribr.com.br:22034";
    /** No máximo isto ligado sem a pessoa voltar ao jogo (bateria). */
    private static final long MAXIMO_MS = 4L * 60 * 60 * 1000;

    private static int telasDoAppNaFrente;
    private static volatile boolean chamado, naVez;

    /** (21/12) A fila chamou esta pessoa agora (próxima partida ou a vez dela): quem abre o jogo vai direto para a sala. */
    public static boolean foiChamado() {
        // o segundo pedaço é só para conferir a tela num aparelho de teste, sem conta: adb shell setprop log.tag.CriCriChamado VERBOSE
        return chamado || Log.isLoggable("CriCriChamado", Log.VERBOSE);
    }

    /** O título da tela de quem a fila chamou: já é a vez, ou é a próxima partida. */
    public static int tituloDaEntrada() {
        return naVez ? R.string.entrada_titulo : R.string.entrada_titulo_proxima;
    }

    private static boolean ouvindoTelas;

    private HandlerThread fundo;
    private Handler rede;
    private Handler tela;
    private String base = PRODUCAO;
    private long comecou;
    private WindowManager janelas;
    private LinearLayout bolha;
    private TextView linha1, linha2, linha3;
    private String estadoAntes = "";
    private int posicaoAntes = -1;
    private String subiu;
    private long subiuAte;
    private int falhas;
    private final Runnable abrirDeNovo = this::abrirSozinho;
    /** O jogo que cai ao abrir leva o serviço junto e ele volta: não reabre sozinho de novo nestes 2 min (o aviso para tocar continua). */
    static final long NAO_INSISTE_MS = 120_000;
    private long abriuAntes;
    /** Menos gente que uma sala na frente: hora de deixar o jogo aberto. Abrir do zero leva uns 20 s, e a chamada dura 30 s. */
    static final int PERTO = 14;
    /** Quem sai da fila e volta logo não recebe o mesmo aviso de novo. */
    static final long PERTO_DE_NOVO_MS = 10L * 60 * 1000;
    private boolean avisouPerto;
    private static volatile boolean pertoNaTela;

    // ---------------- o que o mod chama (ponte do Unity: AndroidJavaClass.CallStatic) ----------------

    /** Liga (ou mantém) a janelinha. {@code servidor} = o do build do mod (produção ou teste). */
    public static void ligar(String servidor) {
        try {
            Context app = app();
            if (app == null || !ChaveBr.temChave(app)) return;
            String b = TESTE.equals(servidor) ? TESTE : PRODUCAO;
            app.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("base", b).apply();
            ouvirTelas(app);
            Intent i = new Intent(app, BolhaDaFila.class).putExtra("base", b);
            if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i); else app.startService(i);
        } catch (Throwable t) {
            Log.w(TAG, "ligar: " + t.getClass().getSimpleName());
        }
    }

    /** (22/12) O app viu que a pessoa está na fila (acabou de entrar, ou abriu o app já na fila): liga sem esperar o jogo abrir. */
    static void naFila() {
        ligar(dev.allofus.fusioncore.BuildConfig.SITE_URL);
    }

    public static void desligar() {
        try {
            Context app = app();
            if (app != null) app.stopService(new Intent(app, BolhaDaFila.class));
        } catch (Throwable t) {
            Log.w(TAG, "desligar: " + t.getClass().getSimpleName());
        }
    }

    /** Abre a tela do Android para a pessoa deixar o app "sobrepor a outros apps" (só se ainda não deixou). */
    public static void pedirPermissao() {
        try {
            Context app = app();
            if (app == null || podeSobrepor(app)) return;
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + app.getPackageName()));
            app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            Log.w(TAG, "pedirPermissao: " + t.getClass().getSimpleName());
        }
    }

    /** "1" se a janelinha pode aparecer por cima, "0" se não (texto: a ponte do Unity lê fácil). */
    public static String permissao() {
        Context app = app();
        return app != null && podeSobrepor(app) ? "1" : "0";
    }

    static boolean podeSobrepor(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    private static Context app() {
        try {
            return (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    // A bolha some quando uma tela do app (o jogo) está na frente: conta as telas do app em primeiro plano.
    private static synchronized void ouvirTelas(Context app) {
        if (ouvindoTelas || !(app instanceof Application)) return;
        ouvindoTelas = true;
        // a tela que já estava na frente não passa pelo onActivityResumed: sem isto a bolha aparecia por cima do próprio jogo
        android.app.ActivityManager.RunningAppProcessInfo eu = new android.app.ActivityManager.RunningAppProcessInfo();
        android.app.ActivityManager.getMyMemoryState(eu);
        if (eu.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) telasDoAppNaFrente = 1;
        ((Application) app).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity a) { telasDoAppNaFrente++; if (GameRuntime.jogoAberto()) tirarAvisoDePerto(a); }
            @Override public void onActivityPaused(Activity a) { telasDoAppNaFrente = Math.max(0, telasDoAppNaFrente - 1); }
            @Override public void onActivityCreated(Activity a, Bundle b) { }
            @Override public void onActivityStarted(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }

    // ---------------- o serviço ----------------

    @Override
    public void onCreate() {
        super.onCreate();
        tela = new Handler(Looper.getMainLooper());
        fundo = new HandlerThread("CriCriFila");
        fundo.start();
        rede = new Handler(fundo.getLooper());
        comecou = System.currentTimeMillis();
        abriuAntes = getSharedPreferences(PREFS, MODE_PRIVATE).getLong("abriu", 0);
        avisouPerto = Math.abs(comecou - getSharedPreferences(PREFS, MODE_PRIVATE).getLong("perto", 0)) < PERTO_DE_NOVO_MS;
        canais();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Primeiro plano antes de tudo: serviço iniciado com startForegroundService que não faz isso derruba o processo.
        try {
            Notification n = aviso("Fila da live", "Você está na fila. A posição aparece aqui.");
            if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(ID, n);
        } catch (Throwable t) {
            Log.w(TAG, "startForeground: " + t.getClass().getSimpleName());
            stopSelf();
            return START_NOT_STICKY;
        }

        String b = intent != null ? intent.getStringExtra("base") : null;
        if (b == null) b = getSharedPreferences(PREFS, MODE_PRIVATE).getString("base", PRODUCAO);
        base = TESTE.equals(b) ? TESTE : PRODUCAO;
        if (getApplicationContext() instanceof Application) ouvirTelas(getApplicationContext());
        rede.removeCallbacksAndMessages(null);
        rede.post(this::perguntar);
        return START_STICKY;   // (22/12) o jogo morre por falta de memória e leva este serviço junto: o Android liga só o serviço de novo
    }

    @Override
    public void onDestroy() {
        chamado = false;
        rede.removeCallbacksAndMessages(null);
        fundo.quitSafely();
        tela.removeCallbacks(abrirDeNovo);
        pertoNaTela = false;
        tirarAvisoDaVez();
        tela.post(this::tirarBolha);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // Uma pergunta ao servidor (na linha de fundo) e a próxima.
    private void perguntar() {
        long proxima = 5000;
        try {
            if (System.currentTimeMillis() - comecou > MAXIMO_MS) { pararNaLinhaDaTela(); return; }
            String chave = ChaveBr.ler(this);
            if (chave == null) { pararNaLinhaDaTela(); return; }
            HttpURLConnection c = (HttpURLConnection) new URL(base + "/api/mod/fila").openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Authorization", "Bearer " + chave);
            c.setRequestProperty("Accept", "application/json");
            int status = c.getResponseCode();
            if (status == 200) {
                String corpo;
                try (InputStream in = c.getInputStream()) {
                    corpo = new String(ler(in), StandardCharsets.UTF_8);
                }
                falhas = 0;
                JSONObject r = new JSONObject(corpo);
                proxima = Math.max(2, r.optInt("proximaEmSeg", 5)) * 1000L;
                JSONObject f = r.optJSONObject("fila");
                if (f == null || "nasala".equals(f.optString("estado"))) { pararNaLinhaDaTela(); return; }
                final JSONObject vez = f;
                tela.post(() -> mostrar(vez));
            } else if (status == 401 || status == 403) {
                pararNaLinhaDaTela();
                return;
            } else {
                proxima = Math.min(60000, 5000L * (++falhas));
            }
            c.disconnect();
        } catch (Throwable t) {
            proxima = Math.min(60000, 5000L * (++falhas));
            Log.w(TAG, "pergunta: " + t.getClass().getSimpleName());
        }
        rede.postDelayed(this::perguntar, proxima);
    }

    private static byte[] ler(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > 64 * 1024) break;
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

    private void pararNaLinhaDaTela() {
        tela.post(this::stopSelf);
    }

    // ---------------- mostrar (na linha da tela) ----------------

    void mostrar(JSONObject f) {
        String estado = f.optString("estado");
        String nick = limpo(f.optString("nick", "CriCri"), 24);
        int posicao = f.isNull("posicao") ? -1 : f.optInt("posicao", -1);
        int total = f.optInt("total", 0);
        double chance = f.optDouble("chance", 0);

        if (posicao > 0 && posicaoAntes > 0 && posicao != posicaoAntes) {
            subiu = posicao < posicaoAntes ? "Subiu " + (posicaoAntes - posicao) : "Voltou para o fim";
            subiuAte = System.currentTimeMillis() + 15000;
        }
        posicaoAntes = posicao;

        String t1, t2, t3;
        switch (estado) {
            case "chamado":
                t1 = "Sua vez na fila de " + nick;
                t2 = "Entrando na sala...";
                t3 = "Toque aqui se o jogo não abrir";
                break;
            case "embarque":
                t1 = "Você joga na próxima";
                t2 = "Partida do " + nick;
                t3 = "O jogo abre sozinho";
                break;
            default:
                t1 = "Fila do " + nick + ": " + (posicao > 0 ? posicao + "º" : "na fila");
                t2 = subiu != null && System.currentTimeMillis() < subiuAte ? subiu : "";
                t3 = "Sorteada " + Math.round(chance * 100) + "% · " + fmt(f.optDouble("pontos", 0)) + " pontos";
                break;
        }

        // o aviso fixo sempre diz a posição (com ou sem a bolha)
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(ID, aviso(t1, t2));

        naVez = estado.equals("chamado");
        chamado = naVez || estado.equals("embarque");
        boolean mudou = !estado.equals(estadoAntes);
        estadoAntes = estado;
        if (mudou && !chamado) tirarAvisoDaVez();   // a vez passou: o aviso antigo não pode ficar chamando

        boolean jogoNaFrente = telasDoAppNaFrente > 0;
        if (podeSobrepor(this) && !jogoNaFrente) {
            garantirBolha();
            if (bolha != null) {
                linha1.setText(t1);
                linha2.setText(t2);
                linha2.setVisibility(t2.isEmpty() ? View.GONE : View.VISIBLE);
                linha3.setText(t3);
                int cor = getColor(estado.equals("chamado") ? R.color.cricri_ok : estado.equals("embarque") ? R.color.cricri_warning : R.color.cricri_texto);
                linha1.setTextColor(cor);
                linha2.setTextColor(getColor(t2.startsWith("Subiu") ? R.color.cricri_ok : R.color.cricri_secundario));
                bolha.setVisibility(View.VISIBLE);
            }
        } else if (bolha != null) {
            bolha.setVisibility(View.GONE);
        }
        if (chamado) pertoNaTela = false;   // o aviso da vez toma o lugar deste
        else avisarQueEstaPerto(posicao, jogoNaFrente);
        if (mudou && chamado) vez();   // depois da bolha: é com ela na tela que o Android deixa abrir o jogo
    }

    // (22/12) Entre os próximos e com o jogo fechado: um aviso, uma vez só. Com o jogo aberto, mesmo atrás de outro app, não precisa.
    private void avisarQueEstaPerto(int posicao, boolean naFrente) {
        if (GameRuntime.jogoAberto()) tirarAvisoDePerto(this);
        if (avisouPerto || naFrente || posicao < 1 || posicao > PERTO || GameRuntime.jogoAberto()) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        avisouPerto = pertoNaTela = true;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putLong("perto", System.currentTimeMillis()).apply();
        nm.notify(ID_VEZ, avisoDeAbrir(R.string.fila_perto_titulo, R.string.fila_perto_texto));
    }

    private static void tirarAvisoDePerto(Context c) {
        if (!pertoNaTela) return;
        pertoNaTela = false;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID_VEZ);
    }

    private Notification avisoDeAbrir(int titulo, int texto) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL_VEZ) : new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_notificacao).setColor(getColor(R.color.cricri_accent)).setContentTitle(getString(titulo))
                .setContentText(getString(texto)).setAutoCancel(true).setContentIntent(abrirJogo()).build();
    }

    private void tirarAvisoDaVez() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID_VEZ);
    }

    // Embarque ou vez: vibra, avisa e abre o jogo (ou traz de volta).
    private void vez() {
        boolean jogoNaFrente = telasDoAppNaFrente > 0;
        try {
            Vibrator v = getSystemService(Vibrator.class);
            if (v != null && Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(new long[] {0, 250, 150, 250}, -1));
        } catch (Throwable ignored) {
        }

        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && !jogoNaFrente) {
            nm.notify(ID_VEZ, avisoDeAbrir(naVez ? R.string.fila_vez_titulo : R.string.fila_proxima_titulo, naVez ? R.string.fila_vez_texto : R.string.fila_proxima_texto));
        }

        // Com a bolha visível o Android deixa abrir a tela do jogo daqui (sem ela, a pessoa toca no aviso). A bolha que acabou de nascer
        // leva um instante para contar como visível: por isso a segunda tentativa.
        tela.removeCallbacks(abrirDeNovo);
        abrirSozinho();
        tela.postDelayed(abrirDeNovo, 1500);
    }

    private void abrirSozinho() {
        if (!chamado || telasDoAppNaFrente > 0 || !podeSobrepor(this)) return;
        long agora = System.currentTimeMillis();
        if (Math.abs(agora - abriuAntes) < NAO_INSISTE_MS) return;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putLong("abriu", agora).apply();
        try {
            startActivity(new Intent(this, EntradaRapidaActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            Log.w(TAG, "abrir o jogo: " + t.getClass().getSimpleName());
        }
    }

    private void garantirBolha() {
        if (bolha != null) return;
        try {
            janelas = getSystemService(WindowManager.class);
            bolha = new LinearLayout(this);
            bolha.setOrientation(LinearLayout.VERTICAL);
            int p = dp(10);
            bolha.setPadding(p, dp(8), p, dp(8));
            GradientDrawable fundo = new GradientDrawable();
            fundo.setColor(getColor(R.color.cricri_barra));
            fundo.setCornerRadius(dp(12));
            fundo.setStroke(dp(1), getColor(R.color.cricri_linha));
            bolha.setBackground(fundo);
            linha1 = texto(16, true);
            linha2 = texto(14, false);
            linha3 = texto(14, false);
            linha3.setTextColor(getColor(R.color.cricri_secundario));
            bolha.setMinimumHeight(dp(48));
            bolha.addView(linha1);
            bolha.addView(linha2);
            bolha.addView(linha3);

            int tipo = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
            final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, tipo,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            lp.x = prefs.getInt("x", dp(12));
            lp.y = prefs.getInt("y", dp(80));

            // arrastar move; tocar sem arrastar abre o jogo
            bolha.setOnTouchListener(new View.OnTouchListener() {
                float dx, dy;
                int x0, y0;
                boolean moveu;

                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            dx = e.getRawX();
                            dy = e.getRawY();
                            x0 = lp.x;
                            y0 = lp.y;
                            moveu = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            int mx = (int) (e.getRawX() - dx), my = (int) (e.getRawY() - dy);
                            if (Math.abs(mx) > dp(6) || Math.abs(my) > dp(6)) moveu = true;
                            lp.x = x0 + mx;
                            lp.y = y0 + my;
                            try { janelas.updateViewLayout(bolha, lp); } catch (Throwable ignored) { }
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (moveu) prefs.edit().putInt("x", lp.x).putInt("y", lp.y).apply();
                            else {
                                try { abrirJogo().send(); } catch (Throwable ignored) { }
                            }
                            return true;
                        default:
                            return false;
                    }
                }
            });
            janelas.addView(bolha, lp);
        } catch (Throwable t) {
            Log.w(TAG, "bolha: " + t.getClass().getSimpleName());
            bolha = null;
        }
    }

    private void tirarBolha() {
        if (bolha == null) return;
        try { janelas.removeView(bolha); } catch (Throwable ignored) { }
        bolha = null;
    }

    private TextView texto(int sp, boolean forte) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(getColor(R.color.cricri_texto));
        if (forte) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setMaxWidth(dp(240));
        return t;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private PendingIntent abrirJogo() {
        Intent i = new Intent(this, EntradaRapidaActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void canais() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CANAL, "Fila da live (posição)", NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(CANAL_VEZ, "Fila da live (sua vez)", NotificationManager.IMPORTANCE_HIGH));
    }

    private Notification aviso(String titulo, String texto) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_notificacao).setColor(getColor(R.color.cricri_accent)).setContentTitle(titulo).setContentText(texto)
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(abrirJogo()).build();
    }

    private static String limpo(String s, int max) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length() && b.length() < max; i++) {
            char c = s.charAt(i);
            b.append(c < ' ' ? ' ' : c);
        }
        return b.toString();
    }

    private static String fmt(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.1f", v).replace('.', ',');
    }
}
