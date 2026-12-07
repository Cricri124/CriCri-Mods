package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.allofus.fusioncore.BuildConfig;

/**
 * CriCri Mods (07/12/2026, pedido do CriCri): o conjunto Tester Fundador para quem ENTROU pelo teste fechado da Play (os 14 dias são só um pedido).
 *
 * O que o app sabe de verdade (e manda ao servidor, nada além disso): o canal do build, a FAIXA do build (o AAB do teste fechado sai
 * com -PcricriFaixa=teste-fechado; o de produção, sem), se quem instalou foi a Play (com.android.vending, dito pelo Android) e o
 * versionCode. A Play NÃO diz ao app que a pessoa é testadora nem qual é a conta Google dela. Quem conta os dias e dá a marca é o
 * servidor (POST /api/mod/tester/entrada, com a chave da conta): a marca vem na 1ª entrada válida dentro da janela do teste; a equipe só confere o total contra o Console.
 *
 * Nada aqui pede avaliação na loja: o conjunto é por participar (decisão dele e política da Play).
 */
public final class TesterFundador {
    private static final String TAG = "TesterFundador";
    public static final String MARCA = "tester-fundador";
    static final String ROTA = "/api/mod/tester/entrada";
    static final String PREFS = "tester_fundador";
    static final String DIA = "ultimo_dia";
    static final String TEM = "tem_marca";
    static final String MOSTRADA = "tela_mostrada";
    static final String DIAS = "dias";
    static final String FAIXA_DO_TESTE = "teste-fechado";
    private static final ExecutorService REDE = Executors.newSingleThreadExecutor();
    private static final Handler TELA = new Handler(Looper.getMainLooper());

    /** Só para testes: o "servidor" (status, corpo) no lugar da rede. */
    interface Servidor { String[] enviar(String chave, String corpo) throws Exception; }
    static Servidor servidorParaTeste;

    private TesterFundador() {}

    /** Este build é o do teste fechado da Play? (o servidor confere de novo; isto só decide se vale mandar). */
    public static boolean buildDoTeste() {
        return "stable".equals(BuildConfig.CANAL) && FAIXA_DO_TESTE.equals(BuildConfig.FAIXA);
    }

    /** "play" se quem instalou este app foi a Play Store; "outro" no resto (site, adb, outra loja). */
    @SuppressWarnings("deprecation")
    public static String instalador(Context context) {
        String quem = null;
        try {
            PackageManager pm = context.getPackageManager();
            if (Build.VERSION.SDK_INT >= 30) quem = pm.getInstallSourceInfo(context.getPackageName()).getInstallingPackageName();
            else quem = pm.getInstallerPackageName(context.getPackageName());
        } catch (Exception ignored) {
        }
        return "com.android.vending".equals(quem) ? "play" : "outro";
    }

    /** O corpo do aviso de entrada: só canal, faixa, instalador e versão (nada pessoal; a conta vai pela chave no cabeçalho). */
    public static JSONObject corpo(Context context) throws Exception {
        return new JSONObject().put("canal", BuildConfig.CANAL).put("faixa", BuildConfig.FAIXA)
                .put("instalador", instalador(context)).put("versao", BuildConfig.VERSION_CODE);
    }

    static String hoje(long agora) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("America/Sao_Paulo"));
        return f.format(new Date(agora));
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** A tela "você ganhou" ainda não apareceu para a marca que já chegou? */
    public static boolean ganhouSemVer(Context c) {
        SharedPreferences p = prefs(c);
        return p.getBoolean(TEM, false) && !p.getBoolean(MOSTRADA, false);
    }

    public static void marcarTelaVista(Context c) {
        prefs(c).edit().putBoolean(MOSTRADA, true).apply();
    }

    /** Dias que o servidor já contou (0 se não respondeu ainda). */
    public static int dias(Context c) {
        return prefs(c).getInt(DIAS, 0);
    }

    /**
     * No máximo 1 vez por dia, com a chave do CRICRI BR: avisa o servidor que este app está em uso. O build do teste conta os dias;
     * os outros só leem as marcas. {@code fim} roda na tela com true quando a marca acabou de chegar (para mostrar a tela uma vez).
     */
    public static void avisarEntrada(Context context, Runnable seGanhou) {
        Context app = context.getApplicationContext();
        long agora = System.currentTimeMillis();
        if (hoje(agora).equals(prefs(app).getString(DIA, ""))) {
            if (ganhouSemVer(app) && seGanhou != null) TELA.post(seGanhou);
            return;
        }
        REDE.execute(() -> {
            boolean novo = avisarAgora(app, agora);
            if ((novo || ganhouSemVer(app)) && seGanhou != null) TELA.post(seGanhou);
        });
    }

    /** Puro o bastante para teste: manda, lê a resposta, guarda. true = a marca chegou agora. */
    static boolean avisarAgora(Context app, long agora) {
        String chave = ChaveBr.ler(app);
        if (chave == null) return false;
        SharedPreferences p = prefs(app);
        try {
            String[] r = servidorParaTeste != null ? servidorParaTeste.enviar(chave, corpo(app).toString())
                    : enviar(chave, corpo(app).toString());
            p.edit().putString(DIA, hoje(agora)).apply();   // 404 (rota ainda não existe) ou erro: tenta de novo amanhã
            if (!"200".equals(r[0])) return false;
            JSONObject j = new JSONObject(r[1]);
            JSONObject teste = j.optJSONObject("teste");
            Long dias = teste == null ? null : DadosNivel.inteiro(teste, "dias");
            boolean tinha = p.getBoolean(TEM, false);
            boolean tem = temMarca(j);
            SharedPreferences.Editor e = p.edit().putBoolean(TEM, tem);
            if (dias != null) e.putInt(DIAS, (int) Math.min(dias, 999));
            e.apply();
            return tem && !tinha;
        } catch (Exception e) {
            Log.w(TAG, "entrada do teste: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** A conta (resposta de /api/mod/conta ou da entrada) tem a marca? */
    public static boolean temMarca(JSONObject conta) {
        JSONArray marcas = conta == null ? null : conta.optJSONArray("marcas");
        for (int i = 0; marcas != null && i < Math.min(50, marcas.length()); i++) {
            if (MARCA.equals(marcas.opt(i))) return true;
        }
        return false;
    }

    /**
     * (07/12, achado L6-1 da caça) A marca da 1ª entrada fica PENDENTE até a verificação confirmar (a equipe contra o Console; depois a
     * Play Integrity): ela vem em "pendentes". Pendente mostra "esperando confirmação" na ficha e NÃO abre a tela "você ganhou".
     */
    public static boolean temPendente(JSONObject conta) {
        if (temMarca(conta)) return false;
        JSONArray pendentes = conta == null ? null : conta.optJSONArray("pendentes");
        for (int i = 0; pendentes != null && i < Math.min(50, pendentes.length()); i++) {
            if (MARCA.equals(pendentes.opt(i))) return true;
        }
        return false;
    }

    /** "criadaEm" (AAAA-MM-DD) da conta do CRICRI BR em dd/MM/aaaa; "" se o servidor não mandou ou veio estranho. */
    public static String criadaEm(JSONObject conta) {
        String v = DadosNivel.texto(conta, "criadaEm");
        if (!v.matches("\\d{4}-\\d{2}-\\d{2}")) return "";
        return v.substring(8, 10) + "/" + v.substring(5, 7) + "/" + v.substring(0, 4);
    }

    /** Guarda a marca vinda de /api/mod/conta (a ficha), para a tela "você ganhou" aparecer mesmo sem o aviso do dia. */
    public static boolean lembrarMarcaDaConta(Context c, JSONObject conta) {
        if (!temMarca(conta)) return false;
        SharedPreferences p = prefs(c);
        boolean tinha = p.getBoolean(TEM, false);
        p.edit().putBoolean(TEM, true).apply();
        return !tinha;
    }

    /** "Sair" da conta do CRICRI BR: tudo do teste sai junto (a marca é da conta, não do aparelho). */
    public static void esquecer(Context c) {
        prefs(c).edit().clear().apply();
    }

    private static String[] enviar(String chave, String corpo) throws Exception {
        URL url = new URL(BuildConfig.SITE_URL + ROTA);
        if (!"https".equals(url.getProtocol())) throw new java.io.IOException("HTTPS obrigatório");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + chave);
            try (OutputStream out = c.getOutputStream()) {
                out.write(corpo.getBytes(StandardCharsets.UTF_8));
            }
            int status = c.getResponseCode();
            String texto = "";
            if (status == 200) {
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        if (b.size() + n > 64 * 1024) throw new java.io.IOException("resposta grande demais");
                        b.write(buf, 0, n);
                    }
                    texto = b.toString("UTF-8");
                }
            }
            return new String[] { String.valueOf(status), texto };
        } finally {
            c.disconnect();
        }
    }
}
