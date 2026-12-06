package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * O Sábado CriCri no app (06/12/2026): o evento semanal do servidor, lido de {@code GET /api/mod/sabado} com a chave da conta, e o
 * PARTICIPAR ({@code POST /api/mod/sabado/participar}). O contrato é o da seção 7 do docs/SABADO-CRICRI.md do servidor.
 * <p>
 * O tipo "evento" não entra na {@code /api/mod/avisos} (o dono decidiu: só suporte, denúncia, punição e amigo são importantes), então o
 * aviso do Android do Sábado sai daqui: uma vez quando o evento fica ao vivo e uma vez quando sai um resumo com recompensa para a conta.
 * Ensaio nunca é avisado (o servidor não anuncia ensaio a ninguém).
 */
public final class SabadoDoApp {
    private static final String TAG = "CriCriSabado";
    private static final String PREFS = "sabado_cricri";
    private static final String AO_VIVO_AVISADO = "ao_vivo_avisado";
    private static final String RESUMO_VISTO = "resumo_visto";
    static final int ID_DO_AVISO = 7203;
    private static final ExecutorService rede = Executors.newSingleThreadExecutor();
    private static final Handler tela = new Handler(Looper.getMainLooper());

    private SabadoDoApp() {
    }

    public interface Fim<T> {
        void pronto(T resultado);
    }

    public static final class Recompensa {
        public final String nome;
        public final int quantidade;
        public final boolean soComMeta;

        Recompensa(JSONObject o) {
            nome = o.optString("nome", o.optString("id", ""));
            quantidade = o.optInt("quantidade", 0);
            soComMeta = o.optBoolean("soComMeta", false);
        }
    }

    public static final class Evento {
        public final String id, estado, nome, descricao, quando, objetivo, comoParticipar;
        public final long inicio, fim;
        public final long meta, progresso;
        public final int porcento, participantes;
        public final boolean precisaDoMod, ensaio;
        public final List<Recompensa> recompensas = new ArrayList<>();
        public final List<String> requisitos = new ArrayList<>();

        Evento(JSONObject o) {
            id = o.optString("id", "");
            estado = o.optString("estado", "");
            nome = o.optString("nome", "Sábado CriCri");
            descricao = o.optString("descricao", "");
            quando = o.optString("quando", "");
            objetivo = o.optString("objetivo", "");
            comoParticipar = o.optString("comoParticipar", "");
            inicio = instante(o.optString("inicioUtc", ""));
            fim = instante(o.optString("fimUtc", ""));
            meta = o.optLong("meta", 0);
            progresso = o.optLong("progresso", 0);
            porcento = Math.max(0, Math.min(100, o.optInt("porcento", 0)));
            participantes = o.optInt("participantes", 0);
            precisaDoMod = o.optBoolean("precisaDoMod", false);
            ensaio = o.optBoolean("ensaio", false);
            JSONArray r = o.optJSONArray("recompensas");
            if (r != null) for (int i = 0; i < r.length(); i++) {
                JSONObject x = r.optJSONObject(i);
                if (x != null) recompensas.add(new Recompensa(x));
            }
            JSONArray q = o.optJSONArray("requisitos");
            if (q != null) for (int i = 0; i < q.length(); i++) {
                String s = q.optString(i, "");
                if (!s.isEmpty()) requisitos.add(s);
            }
        }

        public boolean aoVivo() {
            return "ativo".equals(estado);
        }
    }

    /** A parte da conta no evento mostrado. */
    public static final class Eu {
        public final int partidas, precisa, tarefas;
        public final boolean cumpriu;

        Eu(JSONObject o) {
            partidas = o.optInt("partidas", 0);
            precisa = o.optInt("precisa", 0);
            tarefas = o.optInt("tarefas", 0);
            cumpriu = o.optBoolean("cumpriu", false);
        }
    }

    /** O último evento, até 7 dias depois do fim (só contagens). */
    public static final class Resumo {
        public final String id, nome, objetivo;
        public final int participantes, partidas;
        public final long progresso, meta;
        public final boolean metaBatida;
        public final List<String> euGanhei = new ArrayList<>();

        Resumo(JSONObject o) {
            id = o.optString("id", "");
            nome = o.optString("nome", "Sábado CriCri");
            objetivo = o.optString("objetivo", "");
            participantes = o.optInt("participantes", 0);
            partidas = o.optInt("partidas", 0);
            progresso = o.optLong("progresso", 0);
            meta = o.optLong("meta", 0);
            metaBatida = o.optBoolean("metaBatida", false);
            JSONArray g = o.optJSONArray("euGanhei");
            if (g != null) for (int i = 0; i < g.length(); i++) {
                String s = g.optString(i, "");
                if (!s.isEmpty()) euGanhei.add(s);
            }
        }
    }

    public static final class Leitura {
        /** 200 lido; 401/403 sem conta; -1 sem chave; 0 sem rede ou resposta estranha. */
        public final int status;
        public final boolean ligado;
        @Nullable public final Evento evento;
        @Nullable public final Eu eu;
        @Nullable public final Resumo resumo;
        /** Hora do servidor menos a do celular, para a contagem regressiva não depender do relógio do aparelho. */
        final long agoraDoServidor;
        final long recebidoEm;

        Leitura(int status, @Nullable JSONObject o) {
            this.status = status;
            recebidoEm = SystemClock.elapsedRealtime();
            if (o == null) {
                ligado = false;
                evento = null;
                eu = null;
                resumo = null;
                agoraDoServidor = -1;
                return;
            }
            ligado = o.optBoolean("ligado", false);
            JSONObject ev = o.optJSONObject("evento");
            evento = ligado && ev != null ? new Evento(ev) : null;
            JSONObject e = o.optJSONObject("eu");
            eu = evento != null && e != null ? new Eu(e) : null;
            JSONObject r = o.optJSONObject("resumo");
            resumo = ligado && r != null ? new Resumo(r) : null;
            agoraDoServidor = instante(o.optString("agoraUtc", ""));
        }

        public boolean ok() {
            return status == 200;
        }

        public boolean semConta() {
            return status == -1 || status == 401 || status == 403;
        }

        /** Tem alguma coisa para mostrar (o evento ou o resumo). */
        public boolean temAlgo() {
            return ok() && (evento != null || resumo != null);
        }

        /** Milissegundos até {@code instante} pela hora do servidor; -1 sem hora. */
        public long faltaPara(long instante) {
            if (instante <= 0 || agoraDoServidor <= 0) return -1;
            long agora = agoraDoServidor + (SystemClock.elapsedRealtime() - recebidoEm);
            return Math.max(0, instante - agora);
        }
    }

    public static Leitura ler(int status, String corpo) {
        if (status != 200) return new Leitura(status, null);
        try {
            return new Leitura(200, new JSONObject(corpo));
        } catch (Exception e) {
            return new Leitura(0, null);
        }
    }

    /** O que o PARTICIPAR respondeu. */
    public static final class Participar {
        public static final String ENTRAR = "entrar", JA_ESTA = "ja-esta", SEM_EVENTO = "sem-evento", GRAVACAO = "gravacao",
                SEM_SALA = "sem-sala", SEM_CONTA = "sem-conta", SEM_REDE = "sem-rede";
        /** ENTRAR, JA_ESTA ou o motivo da recusa. */
        public final String modo;
        @Nullable public final String codigo;
        /** O texto que o servidor mandou com a recusa (o "como participar" do sem-sala). */
        public final String texto;

        Participar(String modo, @Nullable String codigo, String texto) {
            this.modo = modo;
            this.codigo = codigo;
            this.texto = texto;
        }
    }

    static Participar lerParticipar(int status, String corpo) {
        if (status == -1 || status == 401 || status == 403) return new Participar(Participar.SEM_CONTA, null, "");
        JSONObject o;
        try {
            o = new JSONObject(corpo);
        } catch (Exception e) {
            return new Participar(Participar.SEM_REDE, null, "");
        }
        if (status == 200) {
            String modo = o.optString("modo", "");
            String codigo = o.optString("codigo", "");
            if (Participar.ENTRAR.equals(modo) && codigo.matches("[A-Z]{4}|[A-Z]{6}")) return new Participar(modo, codigo, "");
            if (Participar.JA_ESTA.equals(modo)) return new Participar(modo, null, "");
            return new Participar(Participar.SEM_REDE, null, "");
        }
        String motivo = o.optString("motivo", "");
        return new Participar(motivo.isEmpty() ? Participar.SEM_REDE : motivo, null, o.optString("texto", ""));
    }

    // ---- servidor ----

    public static void buscar(Context context, Fim<Leitura> fim) {
        Context app = context.getApplicationContext();
        rede.execute(() -> {
            final Leitura l = buscarAgora(app);
            tela.post(() -> fim.pronto(l));
        });
    }

    static Leitura buscarAgora(Context app) {
        String chave = ChaveBr.ler(app);
        if (chave == null) return new Leitura(-1, null);
        try {
            String[] r = CentralDeAvisos.pedir("GET", "/api/mod/sabado", chave, null);
            return ler(Integer.parseInt(r[0]), r[1]);
        } catch (Throwable t) {
            Log.w(TAG, "sabado: " + t.getClass().getSimpleName());
            return new Leitura(0, null);
        }
    }

    public static void participar(Context context, Fim<Participar> fim) {
        Context app = context.getApplicationContext();
        rede.execute(() -> {
            Participar p;
            String chave = ChaveBr.ler(app);
            if (chave == null) {
                p = lerParticipar(-1, "");
            } else {
                try {
                    String[] r = CentralDeAvisos.pedir("POST", "/api/mod/sabado/participar", chave, "{}");
                    p = lerParticipar(Integer.parseInt(r[0]), r[1]);
                } catch (Throwable t) {
                    Log.w(TAG, "participar: " + t.getClass().getSimpleName());
                    p = new Participar(Participar.SEM_REDE, null, "");
                }
            }
            final Participar pronto = p;
            tela.post(() -> fim.pronto(pronto));
        });
    }

    // ---- o aviso do Android ----

    /** A pessoa viu o resumo na tela: ele não vira aviso depois. */
    public static void resumoVisto(Context c, @Nullable Resumo r) {
        if (r != null && !r.id.isEmpty()) prefs(c).edit().putString(RESUMO_VISTO, r.id).apply();
    }

    /** Título e texto do aviso, ou null. Anota o que já foi avisado (cada coisa sai uma vez só). Puro: os testes chamam. */
    @Nullable
    static String[] paraAvisar(Context c, Leitura l) {
        if (!l.ok() || !l.ligado) return null;
        SharedPreferences p = prefs(c);
        Evento e = l.evento;
        if (e != null && e.aoVivo() && !e.ensaio && !e.id.isEmpty() && !e.id.equals(p.getString(AO_VIVO_AVISADO, ""))) {
            p.edit().putString(AO_VIVO_AVISADO, e.id).apply();
            String texto = e.objetivo.isEmpty() ? "Toque para participar." : "Meta da comunidade: " + e.objetivo + ". Toque para participar.";
            return new String[]{"Sábado CriCri ao vivo: " + e.nome, texto};
        }
        Resumo r = l.resumo;
        if (r != null && !r.euGanhei.isEmpty() && !r.id.isEmpty() && !r.id.equals(p.getString(RESUMO_VISTO, ""))) {
            p.edit().putString(RESUMO_VISTO, r.id).apply();
            return new String[]{"Você ganhou no Sábado CriCri", String.join(", ", r.euGanhei)};
        }
        return null;
    }

    /** Chamado pelo {@link AvisoDeLive} fora da linha da tela, com a mesma chave "no celular" da central. */
    static void avisarNoAndroid(Context app) {
        if (ChaveBr.ler(app) == null || !CentralDeAvisos.noCelular(app)) return;
        avisarNoAndroid(app, buscarAgora(app));
    }

    static void avisarNoAndroid(Context app, Leitura l) {
        if (!CentralDeAvisos.noCelular(app)) return;
        String[] texto = paraAvisar(app, l);
        if (texto == null) return;
        android.content.Intent abrir = new android.content.Intent(app, dev.allofus.fusioncore.SelectorActivity.class)
                .putExtra(dev.allofus.fusioncore.SelectorActivity.EXTRA_ABRIR_SABADO, true)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
        CentralDeAvisos.mostrarNaBarra(app, ID_DO_AVISO, 5, abrir, texto);
    }

    public static void fecharNoAndroid(Context c) {
        android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_DO_AVISO);
    }

    static void esquecer(Context c) {
        prefs(c).edit().clear().apply();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- hora ----

    /** "2026-12-12T17:20:00.0000000+00:00" (o formato do .NET) em milissegundos; -1 se não der. Sem java.time: o app vai até o Android 7. */
    static long instante(String s) {
        if (s == null || s.length() < 19) return -1;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            long base = f.parse(s.substring(0, 19)).getTime();
            String resto = s.substring(19);
            int i = Math.max(resto.lastIndexOf('+'), resto.lastIndexOf('-'));
            if (i >= 0 && resto.length() - i == 6 && resto.charAt(i + 3) == ':') {
                int h = Integer.parseInt(resto.substring(i + 1, i + 3));
                int m = Integer.parseInt(resto.substring(i + 4, i + 6));
                long desvio = (h * 60L + m) * 60_000L;
                return resto.charAt(i) == '+' ? base - desvio : base + desvio;
            }
            return resto.endsWith("Z") || resto.matches("\\.\\d+") || resto.isEmpty() ? base : -1;
        } catch (ParseException | NumberFormatException e) {
            return -1;
        }
    }

    /** "começa em 2 d 3 h", "em 45 min" e parecidos, em português simples. */
    public static String duracao(long ms) {
        long min = (ms + 59_999) / 60_000;
        if (min < 60) return min + " min";
        long h = min / 60;
        if (h < 24) return h + " h" + (min % 60 == 0 ? "" : " " + (min % 60) + " min");
        long d = h / 24;
        return d + " d" + (h % 24 == 0 ? "" : " " + (h % 24) + " h");
    }
}
