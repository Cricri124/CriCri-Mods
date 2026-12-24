package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.allofus.fusioncore.BuildConfig;

/**
 * A central de notificações do CriCri Mods (06/12/2026, ele: "tbm tava precisando de uma central de notificaçoes do cricrimods" e
 * "pode adaptar as coisas se ja existir algo q possa ajudar que ja tem no serv"). Não tem servidor novo: lê o que o mod do jogo já lê,
 * {@code GET /api/mod/avisos} (as notificações importantes dos últimos 7 dias da conta da chave, as mesmas da página Minha conta, e a
 * escolha de quais tipos chegam), e muda um tipo por {@code POST /api/mod/avisos/tipo} (a mesma escolha do /notificacoes do site).
 * O que é novo e o que já foi lido fica só no aparelho (o número {@code n} de cada aviso). Só HTTPS para o SITE_URL; a chave só no
 * cabeçalho; o texto particular (punição, suporte, denúncia) só aparece na tela e nunca vai para log.
 */
public final class CentralDeAvisos {
    private static final String TAG = "CriCriAvisos";
    private static final String PREFS = "central_de_avisos";
    private static final String LIDAS = "lidas";
    private static final String ULTIMA = "ultima_resposta";
    /** Quantos números lidos ficam guardados (o servidor manda no máximo 20 avisos). */
    static final int MAX_LIDAS = 200;
    private static final ExecutorService rede = Executors.newSingleThreadExecutor();
    private static final Handler tela = new Handler(Looper.getMainLooper());

    private CentralDeAvisos() {
    }

    public interface Fim<T> {
        void pronto(T valor);
    }

    /** Uma notificação da conta. */
    public static final class Aviso {
        public final long n;
        public final String tipo, rotulo, texto, hora, onde;
        public final boolean particular;

        Aviso(JSONObject j) {
            n = j.optLong("n", -1);
            tipo = LinkDaFila.limpo(j.optString("tipo", ""), 24);
            rotulo = LinkDaFila.limpo(j.optString("rotulo", ""), 60);
            texto = j.optString("texto", "").trim();
            hora = LinkDaFila.limpo(j.optString("hora", ""), 40);
            onde = LinkDaFila.limpo(j.optString("onde", ""), 80);
            particular = j.optBoolean("particular", false);
        }
    }

    /** Um tipo que a pessoa pode ligar ou desligar ({@code sempre}: a obrigatória, que não desliga). */
    public static final class Tipo {
        public final String nome, rotulo;
        public final boolean ligado, sempre;

        Tipo(JSONObject j) {
            nome = LinkDaFila.limpo(j.optString("nome", ""), 24);
            rotulo = LinkDaFila.limpo(j.optString("rotulo", ""), 60);
            ligado = j.optBoolean("ligado", false);
            sempre = j.optBoolean("sempre", false);
        }
    }

    /** O que o servidor disse. {@code status} 0: sem resposta; 401/403: sem conta ligada (ou a chave foi apagada no site). */
    public static final class Leitura {
        public final int status;
        public final boolean gravando, guardada;
        public final List<Aviso> avisos;
        public final List<Tipo> tipos;
        public final int suporteRespondidos;

        Leitura(int status, boolean guardada, JSONObject j) {
            this.status = status;
            this.guardada = guardada;
            List<Aviso> a = new ArrayList<>();
            List<Tipo> t = new ArrayList<>();
            gravando = j != null && j.optBoolean("gravando", false);
            JSONArray lista = j == null ? null : j.optJSONArray("avisos");
            for (int i = 0; lista != null && i < lista.length() && a.size() < 50; i++) {
                JSONObject o = lista.optJSONObject(i);
                if (o == null) continue;
                Aviso aviso = new Aviso(o);
                if (aviso.n >= 0 && !aviso.tipo.isEmpty() && !aviso.texto.isEmpty()) a.add(aviso);
            }
            JSONArray listaDeTipos = j == null ? null : j.optJSONArray("tipos");
            for (int i = 0; listaDeTipos != null && i < listaDeTipos.length() && t.size() < 30; i++) {
                JSONObject o = listaDeTipos.optJSONObject(i);
                if (o == null) continue;
                Tipo tipo = new Tipo(o);
                if (!tipo.nome.isEmpty() && !tipo.rotulo.isEmpty()) t.add(tipo);
            }
            JSONObject suporte = j == null ? null : j.optJSONObject("suporte");
            suporteRespondidos = suporte == null ? 0 : Math.max(0, suporte.optInt("respondidos", 0));
            avisos = Collections.unmodifiableList(a);
            tipos = Collections.unmodifiableList(t);
        }

        public boolean ok() {
            return status == 200;
        }

        public boolean semConta() {
            return status == 401 || status == 403 || status == -1;
        }
    }

    /** Lê o corpo da /api/mod/avisos (puro: os testes chamam). */
    public static Leitura ler(int status, String corpo) {
        JSONObject j = null;
        if (status == 200 && corpo != null) {
            try {
                j = new JSONObject(corpo);
            } catch (org.json.JSONException e) {
                status = 0;
            }
        }
        return new Leitura(status, false, j);
    }

    // ---- o que já foi lido (só neste aparelho) ----

    public static boolean lida(Context c, long n) {
        return lidas(c).contains(n);
    }

    public static int naoLidas(Context c, List<Aviso> avisos) {
        Set<Long> lidas = lidas(c);
        int total = 0;
        for (Aviso a : avisos) if (!lidas.contains(a.n)) total++;
        return total;
    }

    public static void marcarLida(Context c, long n) {
        Set<Long> lidas = lidas(c);
        if (lidas.add(n)) gravarLidas(c, lidas);
    }

    public static void marcarTodas(Context c, List<Aviso> avisos) {
        Set<Long> lidas = lidas(c);
        boolean mudou = false;
        for (Aviso a : avisos) mudou |= lidas.add(a.n);
        if (mudou) gravarLidas(c, lidas);
    }

    private static Set<Long> lidas(Context c) {
        Set<Long> s = new LinkedHashSet<>();
        for (String parte : prefs(c).getString(LIDAS, "").split(",")) {
            try {
                if (!parte.isEmpty()) s.add(Long.parseLong(parte));
            } catch (NumberFormatException ignorado) {
                // um número estranho não derruba a lista
            }
        }
        return s;
    }

    private static void gravarLidas(Context c, Set<Long> lidas) {
        List<Long> lista = new ArrayList<>(lidas);
        Collections.sort(lista);
        // guarda os mais novos (o número só sobe)
        List<Long> ultimos = lista.subList(Math.max(0, lista.size() - MAX_LIDAS), lista.size());
        StringBuilder b = new StringBuilder();
        for (Long n : ultimos) {
            if (b.length() > 0) b.append(',');
            b.append(n);
        }
        prefs(c).edit().putString(LIDAS, b.toString()).apply();
    }

    /** Ao desligar a conta, o que estava guardado dela sai do aparelho. */
    public static void esquecer(Context c) {
        prefs(c).edit().clear().apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- para onde o toque leva ----

    /** Onde abrir: uma página do site (começa com "/") ou {@link #NO_APP_CONTA} (a aba Conta do app). */
    public static final String NO_APP_CONTA = "app:conta";
    /** (24/12) A resposta da equipe abre a conversa no próprio app (SuporteActivity), não no site. */
    public static final String NO_APP_SUPORTE = "app:suporte";

    /** O destino de um tipo. Tipo novo que o app ainda não conhece: a página das notificações do site. */
    public static String destino(String tipo) {
        switch (tipo == null ? "" : tipo) {
            case "suporte": return NO_APP_SUPORTE;
            case "denuncia":
            case "punicao": return "/conta";
            case "rank":
            case "nivel": return "/ranking";
            case "codigo":
            case "recorde": return "/salas/minha";
            case "boost": return "/conta";
            case "amigo": return "/amigo";
            case "live": return "/criador";
            case "verificar": return NO_APP_CONTA;
            default: return "/notificacoes";
        }
    }

    // ---- servidor ----

    /** Busca os avisos com a chave da conta. Sem chave: {@code status=-1}. Sem rede: a última resposta guardada ({@code guardada}). */
    public static void buscar(Context context, Fim<Leitura> fim) {
        Context app = context.getApplicationContext();
        rede.execute(() -> {
            final Leitura pronto = buscarAgora(app);
            tela.post(() -> fim.pronto(pronto));
        });
    }

    /** A mesma busca, na linha de quem chamou (fora da linha da tela). */
    static Leitura buscarAgora(Context app) {
        String chave = ChaveBr.ler(app);
        if (chave == null) return new Leitura(-1, false, null);
        try {
            String[] r = pedir("GET", "/api/mod/avisos", chave, null);
            Leitura l = ler(Integer.parseInt(r[0]), r[1]);
            if (l.ok()) prefs(app).edit().putString(ULTIMA, r[1]).apply();
            return l;
        } catch (Throwable t) {
            Log.w(TAG, "avisos: " + t.getClass().getSimpleName());
            return guardada(app);
        }
    }

    // ---- o aviso do Android (a cada ~15 min, junto com a pergunta do AvisoDeLive) ----

    private static final String CANAL = "cricri_avisos";
    private static final int ID_DO_AVISO = 7202;
    /** (24/12, folha 1, tela 5) A resposta do suporte tem o aviso dela, sempre com estas palavras: sem o assunto, quem está do lado não lê. */
    static final int ID_DO_SUPORTE = 7204;
    private static final String AVISADO_ATE = "avisado_ate";
    private static final String NO_CELULAR = "no_celular";

    /** A pessoa quer o aviso na barra do celular (padrão: sim). Os tipos são os mesmos que ela deixou ligados. */
    public static boolean noCelular(Context c) {
        return prefs(c).getBoolean(NO_CELULAR, true);
    }

    public static void mudarNoCelular(Context c, boolean sim) {
        prefs(c).edit().putBoolean(NO_CELULAR, sim).apply();
    }

    /**
     * O que vai para a barra: os avisos que ainda não foram avisados nem lidos, dos tipos que a pessoa deixou ligados (a mesma escolha
     * do /notificacoes). Na primeira vez só marca até onde já chegou (nada de avisar a semana inteira de uma vez). Puro: os testes chamam.
     */
    static List<Aviso> paraAvisar(Context c, Leitura l) {
        List<Aviso> novos = new ArrayList<>();
        if (!l.ok() || l.guardada) return novos;
        long ate = prefs(c).getLong(AVISADO_ATE, -1);
        long maior = ate;
        for (Aviso a : l.avisos) maior = Math.max(maior, a.n);
        if (maior > ate) prefs(c).edit().putLong(AVISADO_ATE, maior).apply();
        if (ate < 0 || !noCelular(c)) return novos;
        Set<String> ligados = new java.util.HashSet<>();
        for (Tipo t : l.tipos) if (t.ligado || t.sempre) ligados.add(t.nome);
        Set<Long> lidas = lidas(c);
        for (Aviso a : l.avisos) {
            if (a.n > ate && !lidas.contains(a.n) && ligados.contains(a.tipo)) novos.add(a);
        }
        return novos;
    }

    /**
     * O texto da barra. O particular (punição, suporte, denúncia) nunca aparece ali (a tela de bloqueio mostra), e com o modo gravação
     * nenhum texto aparece: só o tipo.
     */
    static String[] textoDaBarra(Leitura l, List<Aviso> novos) {
        if (novos.size() == 1) {
            Aviso a = novos.get(0);
            String titulo = TelaDaCentral.curto(a.rotulo);
            titulo = titulo.isEmpty() ? "Aviso do CRICRI BR" : Character.toUpperCase(titulo.charAt(0)) + titulo.substring(1);
            return new String[]{titulo, a.particular || l.gravando ? "Toque para ver no CriCri Mods." : a.texto};
        }
        LinkedHashSet<String> tipos = new LinkedHashSet<>();
        for (Aviso a : novos) tipos.add(TelaDaCentral.curto(a.rotulo));
        return new String[]{novos.size() + " avisos novos no CRICRI BR", String.join(", ", tipos)};
    }

    /** Chamado pelo {@link AvisoDeLive} fora da linha da tela. Sem chave, sem permissão ou nada novo: não faz nada. */
    static void avisarNoAndroid(Context app) {
        if (ChaveBr.ler(app) == null) return;
        avisarNoAndroid(app, buscarAgora(app));
    }

    static void avisarNoAndroid(Context app, Leitura l) {
        List<Aviso> novos = paraAvisar(app, l), outros = new ArrayList<>();
        for (Aviso a : novos) if (!"suporte".equals(a.tipo)) outros.add(a);
        if (outros.size() < novos.size()) {
            mostrarNaBarra(app, ID_DO_SUPORTE, 6, abrirNoInicio(app, dev.allofus.fusioncore.SelectorActivity.EXTRA_ABRIR_SUPORTE), new String[]{
                    app.getString(dev.allofus.fusioncore.R.string.suporte_aviso_titulo), app.getString(dev.allofus.fusioncore.R.string.suporte_aviso_texto)});
        }
        if (outros.isEmpty()) return;
        mostrarNaBarra(app, ID_DO_AVISO, 4, abrirNoInicio(app, dev.allofus.fusioncore.SelectorActivity.EXTRA_ABRIR_AVISOS), textoDaBarra(l, outros));
    }

    private static android.content.Intent abrirNoInicio(Context app, String pedido) {
        return new android.content.Intent(app, dev.allofus.fusioncore.SelectorActivity.class).putExtra(pedido, true)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    /** Põe um aviso no canal "Avisos do CRICRI BR" (a central e o Sábado usam o mesmo canal). */
    static void mostrarNaBarra(Context app, int id, int pedido, android.content.Intent abrir, String[] texto) {
        android.app.NotificationManager nm = (android.app.NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (android.os.Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CANAL) == null) {
            nm.createNotificationChannel(new android.app.NotificationChannel(CANAL, "Avisos do CRICRI BR",
                    android.app.NotificationManager.IMPORTANCE_DEFAULT));
        }
        android.app.PendingIntent toque = android.app.PendingIntent.getActivity(app, pedido, abrir,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
        android.app.Notification.Builder b = android.os.Build.VERSION.SDK_INT >= 26
                ? new android.app.Notification.Builder(app, CANAL) : new android.app.Notification.Builder(app);
        b.setSmallIcon(dev.allofus.fusioncore.R.drawable.ic_notificacao)
                .setColor(app.getColor(dev.allofus.fusioncore.R.color.cricri_accent))
                .setContentTitle(texto[0])
                .setContentText(texto[1])
                .setStyle(new android.app.Notification.BigTextStyle().bigText(texto[1]))
                .setVisibility(android.app.Notification.VISIBILITY_PRIVATE)
                .setContentIntent(toque)
                .setAutoCancel(true);
        try {
            nm.notify(id, b.build());
        } catch (SecurityException e) {
            Log.w(TAG, "avisos: sem permissão de notificação");
        }
    }

    /** Tira o aviso da barra (a central foi aberta). */
    public static void fecharNoAndroid(Context c) { fecharNoAndroid(c, ID_DO_AVISO); }

    static void fecharSuporteNoAndroid(Context c) { fecharNoAndroid(c, ID_DO_SUPORTE); }

    private static void fecharNoAndroid(Context c, int id) {
        android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(id);
    }

    /** (24/12) As respostas do suporte foram lidas na conversa: o sino para de contar as mesmas. */
    static void suporteLido(Context c) {
        List<Aviso> doSuporte = new ArrayList<>();
        for (Aviso a : guardada(c.getApplicationContext()).avisos) if ("suporte".equals(a.tipo)) doSuporte.add(a);
        marcarTodas(c, doSuporte);
        fecharSuporteNoAndroid(c);
    }

    private static Leitura guardada(Context app) {
        String corpo = prefs(app).getString(ULTIMA, null);
        if (corpo == null) return new Leitura(0, false, null);
        try {
            return new Leitura(200, true, new JSONObject(corpo));
        } catch (org.json.JSONException e) {
            return new Leitura(0, false, null);
        }
    }

    /** Liga ou desliga um tipo (a mesma escolha do /notificacoes). Volta a leitura nova, ou o status do erro. */
    public static void mudarTipo(Context context, String tipo, boolean ligado, Fim<Leitura> fim) {
        Context app = context.getApplicationContext();
        rede.execute(() -> {
            Leitura l;
            String chave = ChaveBr.ler(app);
            if (chave == null) {
                l = new Leitura(-1, false, null);
            } else {
                try {
                    JSONObject corpo = new JSONObject().put("tipo", tipo).put("ligado", ligado);
                    String[] r = pedir("POST", "/api/mod/avisos/tipo", chave, corpo.toString());
                    l = ler(Integer.parseInt(r[0]), r[1]);
                    if (l.ok()) prefs(app).edit().putString(ULTIMA, r[1]).apply();
                } catch (Throwable t) {
                    Log.w(TAG, "mudar tipo: " + t.getClass().getSimpleName());
                    l = new Leitura(0, false, null);
                }
            }
            final Leitura pronto = l;
            tela.post(() -> fim.pronto(pronto));
        });
    }

    static String[] pedir(String metodo, String caminho, String chave, String corpo) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(BuildConfig.SITE_URL + caminho).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod(metodo);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + chave);
            if (corpo != null) {
                byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int status = c.getResponseCode();
            InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            return new String[]{String.valueOf(status), ler(in)};
        } finally {
            c.disconnect();
        }
    }

    private static String ler(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream entrada = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int lidos, total = 0;
            while ((lidos = entrada.read(buf)) > 0) {
                total += lidos;
                if (total > 256 * 1024) throw new IOException("resposta grande demais");
                out.write(buf, 0, lidos);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
