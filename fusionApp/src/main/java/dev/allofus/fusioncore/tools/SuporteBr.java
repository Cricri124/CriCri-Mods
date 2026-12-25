package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import dev.allofus.fusioncore.BuildConfig;

/**
 * (24/12, folhas 1 e 2 aprovadas pelo CriCri) O suporte, a suspensão e o apelo dentro do app: os pedidos e a conversa com a equipe
 * ({@code /api/mod/suporte}, os mesmos do site) e o que vale na conta agora ({@code /api/mod/conta/situacao}). Aqui só se lê e se manda;
 * quem mostra são as telas (SuporteActivity e as outras) e a primeira tela.
 *
 * Tudo o que vem do servidor é texto puro. A chave vai só no cabeçalho ({@link PedidoBr}); nada de texto, conta ou número de pedido no log.
 * No aparelho ficam: a última situação, quais respostas já foram lidas e os rascunhos. Tudo sai junto com a conta ({@link #esquecer}).
 */
public final class SuporteBr {
    private static final String TAG = "SuporteBr", PREFS = "suporte_br";
    private static final String SITUACAO = "situacao", ULTIMO_TIPO = "ultimo_tipo", VISTAS = "vistas", NAO_LIDAS = "nao_lidas",
            RESPOSTA_VISTA = "resposta_vista", RASCUNHO = "rascunho:", VIDEO = "video";

    public static final String SUSPENSAO = "suspensao", BANIMENTO = "banimento", SILENCIO = "silencio";
    public static final String ABERTO = "aberto", RESPONDIDO = "respondido", FECHADO = "fechado";
    public static final String ESPERANDO = "esperando", ACEITO = "aceito", NEGADO = "negado";

    /** Sem a conta do CRICRI BR neste celular; e sem resposta (sem internet, servidor fora do ar ou resposta estranha). */
    public static final int SEM_CHAVE = -1, SEM_RESPOSTA = 0;

    /** A situação é perguntada no máximo uma vez por minuto; sem resposta, dá para tentar de novo antes. */
    static final long INTERVALO_MS = 60_000L, INTERVALO_SEM_RESPOSTA_MS = 8_000L;

    /** O menor texto que o servidor aceita, e o que sobra para a pessoa digitar (o resto é do "erro do app"). */
    public static final int MENOR_TEXTO = 10, MAIOR_TEXTO = 2000, MAIOR_DO_APP = 480;

    /** O começo da linha do app dentro do texto do pedido: a equipe lê, e a conversa mostra em letra pequena. */
    static final String MARCA_DO_APP = "\n\n[Do app] ";

    private static final boolean SEM_REDE = "robolectric".equals(Build.FINGERPRINT);
    /** Só nos testes: o servidor escrito no teste responde na hora, na mesma linha. */
    static boolean servidorDeTeste;
    static Executor rede = Executors.newSingleThreadExecutor();
    private static final Handler tela = new Handler(Looper.getMainLooper());

    private static int statusDaSituacao = SEM_CHAVE;
    private static long perguntadaEm;
    private static boolean perguntando;
    /** Muda quando a conta sai: a resposta que ainda vinha é da conta antiga e não entra. */
    private static volatile int conta;

    private SuporteBr() {}

    public interface Fim<T> { void pronto(T valor); }

    /** O que o servidor respondeu a um pedido. */
    public static final class Volta<T> {
        /** 200, 400, 401, 404, 429..., {@link #SEM_CHAVE} ou {@link #SEM_RESPOSTA}. */
        public final int status;
        public final T valor;
        /** A frase pronta do servidor quando ele recusa (400); vazia nas outras. */
        public final String problema;

        Volta(int status, T valor, String problema) {
            this.status = status;
            this.valor = valor;
            this.problema = problema == null ? "" : problema;
        }

        public boolean ok() { return status == 200 && valor != null; }

        public boolean semConta() { return status == SEM_CHAVE || status == 401 || status == 403; }
    }

    // ------------------------------------------------------------------ o que chega

    /** O que vale na conta agora. Nunca diz quem denunciou nem quem decidiu. */
    public static final class Castigo {
        public final String contesta, tipo, motivo;
        /** Milissegundos; {@code ate} -1 = sem data para acabar; {@code desde} 0 = o servidor não disse. */
        public final long desde, ate;
        public final boolean automatico;
        public final List<String> frases;

        Castigo(JSONObject j) {
            contesta = texto(j.optString("contesta", ""), 120);
            tipo = texto(j.optString("tipo", ""), 24);
            motivo = LinkDaFila.limpo(textoDe(j, "motivo"), 300);
            desde = Math.max(0, j.optLong("desde", 0));
            ate = j.isNull("ate") ? -1 : j.optLong("ate", -1);
            automatico = j.optBoolean("automatico", false);
            List<String> f = new ArrayList<>();
            JSONArray lista = j.optJSONArray("frases");
            for (int i = 0; lista != null && i < lista.length() && f.size() < 3; i++) {
                String frase = LinkDaFila.limpo(lista.isNull(i) ? "" : lista.optString(i, ""), 300);
                if (!frase.isEmpty()) f.add(frase);
            }
            frases = Collections.unmodifiableList(f);
        }

        /** Suspensão e banimento: não entra no servidor. O silêncio joga, só não escreve. */
        public boolean fora() { return SUSPENSAO.equals(tipo) || BANIMENTO.equals(tipo); }

        boolean conhecido() { return fora() || SILENCIO.equals(tipo); }

        public boolean vale(long agora) { return ate < 0 || ate > agora; }
    }

    /** O pedido de revisão do castigo de agora (ou o que acabou de ser aceito). */
    public static final class Apelo {
        public final String pedido, resultado;
        /** O tipo do castigo contestado, ou vazio (o servidor de antes de 25/12 não manda). */
        public final String tipo;
        public final long quando;

        Apelo(JSONObject j) {
            pedido = idLimpo(j.optString("pedido", ""));
            resultado = texto(j.optString("resultado", ""), 24);
            String t = j.isNull("tipo") ? "" : j.optString("tipo", "");
            tipo = SUSPENSAO.equals(t) || BANIMENTO.equals(t) || SILENCIO.equals(t) ? t : "";
            quando = Math.max(0, j.optLong("quando", 0));
        }
    }

    public static final class Situacao {
        /** Null: a conta está livre. */
        public final Castigo castigo;
        public final Apelo apelo;
        public final int respostas;

        Situacao(JSONObject j) {
            JSONObject c = j.optJSONObject("castigo"), a = j.optJSONObject("apelo");
            Castigo lido = c == null ? null : new Castigo(c);
            castigo = lido != null && lido.conhecido() ? lido : null;
            Apelo pedido = a == null ? null : new Apelo(a);
            apelo = pedido != null && !pedido.pedido.isEmpty() ? pedido : null;
            respostas = Math.max(0, j.optInt("respostas", 0));
        }

        public Castigo castigo(long agora) { return castigo != null && castigo.vale(agora) ? castigo : null; }
    }

    public static final class Pedido {
        public final String id, assunto, categoria, rotulo, estado, hora;
        public final int mensagens;

        Pedido(JSONObject j) {
            id = idLimpo(j.optString("id", ""));
            assunto = LinkDaFila.limpo(j.optString("assunto", ""), 80);
            categoria = LinkDaFila.limpo(j.optString("categoria", ""), 40);
            rotulo = LinkDaFila.limpo(j.optString("rotulo", ""), 80);
            estado = LinkDaFila.limpo(j.optString("estado", ""), 24);
            hora = LinkDaFila.limpo(j.optString("hora", ""), 40);
            mensagens = Math.max(0, j.optInt("mensagens", 0));
        }
    }

    public static final class Opcao {
        public final String id, rotulo;

        Opcao(JSONObject j) {
            id = LinkDaFila.limpo(j.optString("id", ""), 120);
            rotulo = LinkDaFila.limpo(j.optString("rotulo", ""), 120);
        }
    }

    /** A resposta da {@code GET /api/mod/suporte}. */
    public static final class Lista {
        public final boolean gravando, podeAbrir;
        public final List<Pedido> pedidos;
        public final List<Opcao> sugestoes, contestaveis;

        Lista(JSONObject j) {
            gravando = j.optBoolean("gravando", false);
            podeAbrir = j.optBoolean("podeAbrir", true);
            List<Pedido> p = new ArrayList<>();
            JSONArray lista = j.optJSONArray("pedidos");
            for (int i = 0; lista != null && i < lista.length() && p.size() < 30; i++) {
                JSONObject o = lista.optJSONObject(i);
                Pedido pedido = o == null ? null : new Pedido(o);
                if (pedido != null && !pedido.id.isEmpty()) p.add(pedido);
            }
            pedidos = Collections.unmodifiableList(p);
            sugestoes = opcoes(j.optJSONArray("sugestoes"));
            contestaveis = opcoes(j.optJSONArray("contestaveis"));
        }

        private static List<Opcao> opcoes(JSONArray lista) {
            List<Opcao> o = new ArrayList<>();
            for (int i = 0; lista != null && i < lista.length() && o.size() < 12; i++) {
                JSONObject j = lista.optJSONObject(i);
                Opcao opcao = j == null ? null : new Opcao(j);
                if (opcao != null && !opcao.id.isEmpty() && !opcao.rotulo.isEmpty()) o.add(opcao);
            }
            return Collections.unmodifiableList(o);
        }
    }

    public static final class Mensagem {
        public final boolean equipe;
        /** O que a pessoa (ou a equipe) escreveu; {@code doApp}: a linha que o app pôs junto, ou vazio. */
        public final String texto, doApp, hora;

        Mensagem(JSONObject j) {
            equipe = j.optBoolean("equipe", false);
            hora = LinkDaFila.limpo(j.optString("hora", ""), 40);
            String t = SuporteBr.texto(j.optString("texto", ""), 4000);
            int i = equipe ? -1 : t.lastIndexOf(MARCA_DO_APP);
            texto = i < 0 ? t : t.substring(0, i).trim();
            doApp = i < 0 ? "" : t.substring(i + MARCA_DO_APP.length()).trim();
        }
    }

    /** Uma conversa inteira (as últimas 30 mensagens). */
    public static final class Conversa {
        public final String id, assunto, categoria, estado, contesta;
        public final int total;
        public final List<Mensagem> mensagens;

        Conversa(JSONObject j) {
            id = idLimpo(j.optString("id", ""));
            assunto = LinkDaFila.limpo(j.optString("assunto", ""), 80);
            categoria = LinkDaFila.limpo(j.optString("categoria", ""), 40);
            estado = LinkDaFila.limpo(j.optString("estado", ""), 24);
            contesta = LinkDaFila.limpo(textoDe(j, "contesta"), 120);
            List<Mensagem> m = new ArrayList<>();
            JSONArray lista = j.optJSONArray("mensagens");
            for (int i = 0; lista != null && i < lista.length() && m.size() < 200; i++) {
                JSONObject o = lista.optJSONObject(i);
                Mensagem mensagem = o == null ? null : new Mensagem(o);
                if (mensagem != null && !mensagem.texto.isEmpty()) m.add(mensagem);
            }
            mensagens = Collections.unmodifiableList(m);
            total = Math.max(m.size(), j.optInt("total", 0));
        }

        public boolean fechada() { return FECHADO.equals(estado); }

        /** A última palavra é da equipe: é a vez da pessoa. */
        public boolean equipeFalouPorUltimo() { return !mensagens.isEmpty() && mensagens.get(mensagens.size() - 1).equipe; }

        /** As últimas mensagens seguidas da equipe, juntas: a resposta do pedido de revisão. */
        public String respostaDaEquipe() {
            StringBuilder b = new StringBuilder();
            for (int i = mensagens.size() - 1; i >= 0; i--) {
                Mensagem m = mensagens.get(i);
                if (!m.equipe) {
                    if (b.length() > 0) break;
                    continue;
                }
                b.insert(0, b.length() == 0 ? m.texto : m.texto + "\n\n");
            }
            return b.toString();
        }
    }

    // ------------------------------------------------------------------ a situação da conta

    /**
     * Pergunta o que vale na conta, fora da linha da tela, no máximo uma vez por minuto. {@code fim} só é chamado quando há resposta nova.
     * Não depende das outras rotas: com a conta suspensa elas respondem 401, e esta continua respondendo.
     */
    public static void perguntar(Context context, Runnable fim) {
        if (SEM_REDE && !servidorDeTeste) return;
        Context app = context.getApplicationContext();
        if (perguntando || !ChaveBr.temChave(app)) return;
        long agora = SystemClock.elapsedRealtime();
        if (perguntadaEm != 0 && agora - perguntadaEm < (statusDaSituacao == SEM_RESPOSTA ? INTERVALO_SEM_RESPOSTA_MS : INTERVALO_MS)) return;
        perguntando = true;
        perguntadaEm = Math.max(1, agora);
        int minha = conta;
        rede.execute(() -> {
            int status = SEM_RESPOSTA;
            try {
                status = perguntarAgora(app, minha);
            } catch (Throwable t) {
                Log.w(TAG, "situacao: " + t.getClass().getSimpleName());
            }
            int pronto = status;
            tela.post(() -> {
                perguntando = false;
                if (minha != conta) return;
                statusDaSituacao = pronto;
                fim.run();
            });
        });
    }

    private static int perguntarAgora(Context app, int minha) throws Exception {
        PedidoBr.Resposta r = PedidoBr.pedir(app, "GET", "/api/mod/conta/situacao");
        if (r == null) return SEM_CHAVE;
        if (r.status != 200) {
            // 401: a chave não vale mais (ou os termos venceram); 404: um servidor de antes. Nos dois, o app age como sempre agiu.
            if (minha == conta && (r.status == 401 || r.status == 403 || r.status == 404)) prefs(app).edit().remove(SITUACAO).remove(NAO_LIDAS).apply();
            return r.status;
        }
        Situacao s = new Situacao(new JSONObject(r.corpo));
        Set<String> naoLidas = s.respostas == 0 ? new HashSet<>() : respostasNaoLidas(app, s.respostas);
        if (minha != conta) return SEM_RESPOSTA;
        SharedPreferences.Editor e = prefs(app).edit().putString(SITUACAO, r.corpo).putStringSet(NAO_LIDAS, naoLidas);
        if (s.castigo != null) e.putString(ULTIMO_TIPO, s.castigo.tipo);
        else if (s.apelo != null && !s.apelo.tipo.isEmpty()) e.putString(ULTIMO_TIPO, s.apelo.tipo);
        e.apply();
        return 200;
    }

    /** A situação só traz quantas são; a lista diz quais, e o aparelho sabe quais já foram lidas. */
    private static Set<String> respostasNaoLidas(Context app, int quantas) {
        Set<String> ids = new HashSet<>();
        try {
            PedidoBr.Resposta r = PedidoBr.pedir(app, "GET", "/api/mod/suporte");
            if (r != null && r.status == 200) {
                for (Pedido p : new Lista(new JSONObject(r.corpo)).pedidos) if (naoLida(app, p)) ids.add(p.id);
                return ids;
            }
        } catch (Exception e) {
            Log.w(TAG, "respostas: " + e.getClass().getSimpleName());
        }
        for (int i = 0; i < quantas; i++) ids.add("?" + i);
        return ids;
    }

    /** A última situação que o servidor contou, mesmo sem internet agora. Null: nunca contou (ou a conta saiu). */
    public static Situacao situacao(Context c) {
        String corpo = prefs(c).getString(SITUACAO, null);
        if (corpo == null || !ChaveBr.temChave(c)) return null;
        try {
            return new Situacao(new JSONObject(corpo));
        } catch (JSONException e) {
            return null;
        }
    }

    public static Castigo castigo(Context c) {
        Situacao s = situacao(c);
        return s == null ? null : s.castigo(System.currentTimeMillis());
    }

    /**
     * Suspensa ou banida agora. Então o 401 das outras rotas é por isso, e não porque a conta caiu: ninguém pede para entrar de novo, nem
     * apaga a chave.
     */
    public static boolean suspensa(Context c) {
        Castigo castigo = castigo(c);
        return castigo != null && castigo.fora();
    }

    /** O servidor já disse (200, 401, 404...) o que vale nesta conta desde que o app abriu? Sem isso, um 401 das outras não prova nada. */
    public static boolean respondeu() { return SEM_REDE && !servidorDeTeste || statusDaSituacao > 0 && statusDaSituacao != 429 && statusDaSituacao < 500; }

    /**
     * A própria situação respondeu 401: a chave guardada não vale mais (não é suspensão, que responde 200). Vale até a chave mudar ou o servidor
     * dizer outra coisa; quem liga de novo é a próxima sala do CRICRI BR.
     */
    public static boolean contaCaiu(Context c) { return statusDaSituacao == 401 && ChaveBr.temChave(c); }

    /** O tipo do último castigo visto aqui: quando o pedido é aceito, o castigo some da resposta e a tela ainda precisa dizer o que saiu. */
    public static String ultimoTipo(Context c) { return prefs(c).getString(ULTIMO_TIPO, SUSPENSAO); }

    /** O pedido de revisão foi aceito e a pessoa ainda não leu a resposta: o início conta. */
    public static Apelo aceitoSemVer(Context c) {
        Situacao s = situacao(c);
        return s != null && s.apelo != null && ACEITO.equals(s.apelo.resultado) && s.castigo(System.currentTimeMillis()) == null
                && !s.apelo.pedido.equals(prefs(c).getString(RESPOSTA_VISTA, "")) ? s.apelo : null;
    }

    public static void respostaVista(Context c, String pedido) { prefs(c).edit().putString(RESPOSTA_VISTA, pedido).apply(); }

    /** O pedido de revisão saiu agora: o início e o motivo já sabem, antes da próxima pergunta. */
    public static void pediuRevisao(Context c, String contesta, String pedido) {
        perguntadaEm = 0;
        String corpo = prefs(c).getString(SITUACAO, null);
        if (corpo == null || pedido.isEmpty()) return;
        try {
            JSONObject j = new JSONObject(corpo);
            JSONObject castigo = j.optJSONObject("castigo");
            if (castigo == null || !contesta.equals(castigo.optString("contesta", ""))) return;
            j.put("apelo", new JSONObject().put("pedido", pedido).put("resultado", ESPERANDO).put("quando", System.currentTimeMillis()));
            prefs(c).edit().putString(SITUACAO, j.toString()).apply();
        } catch (JSONException e) {
            Log.w(TAG, "revisao: " + e.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------------ respostas lidas

    /** Quantas respostas da equipe a pessoa ainda não abriu (a etiqueta do início). */
    public static int respostas(Context c) {
        return ChaveBr.temChave(c) ? prefs(c).getStringSet(NAO_LIDAS, Collections.emptySet()).size() : 0;
    }

    public static boolean naoLida(Context c, Pedido p) {
        return RESPONDIDO.equals(p.estado) && p.mensagens > vistas(c).optInt(p.id, 0);
    }

    /** A conversa foi aberta: a resposta dela deixa de contar. */
    public static void lida(Context c, Conversa conversa) {
        JSONObject v = vistas(c);
        try {
            if (v.length() > 60) v = new JSONObject();   // só os últimos importam; a lista do servidor tem 10
            v.put(conversa.id, conversa.total);
        } catch (JSONException e) {
            return;
        }
        Set<String> faltam = new HashSet<>(prefs(c).getStringSet(NAO_LIDAS, Collections.emptySet()));
        faltam.remove(conversa.id);
        prefs(c).edit().putString(VISTAS, v.toString()).putStringSet(NAO_LIDAS, faltam).apply();
        if (faltam.isEmpty()) CentralDeAvisos.suporteLido(c);
    }

    private static JSONObject vistas(Context c) {
        try {
            return new JSONObject(prefs(c).getString(VISTAS, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    // ------------------------------------------------------------------ os pedidos

    private interface Leitor<T> { T ler(JSONObject j) throws JSONException; }

    public static void listar(Context c, Fim<Volta<Lista>> fim) {
        Context app = c.getApplicationContext();
        ir(app, "GET", "/api/mod/suporte", null, Lista::new, v -> {
            if (v.ok()) {
                Set<String> ids = new HashSet<>();
                for (Pedido p : v.valor.pedidos) if (naoLida(app, p)) ids.add(p.id);
                prefs(app).edit().putStringSet(NAO_LIDAS, ids).apply();
            }
            fim.pronto(v);
        });
    }

    public static void abrir(Context c, String id, Fim<Volta<Conversa>> fim) {
        ir(c, "GET", "/api/mod/suporte/" + idLimpo(id), null, Conversa::new, fim);
    }

    /** {@code contesta}: o castigo do pedido de revisão, ou null. */
    public static void criar(Context c, String categoria, String assunto, String texto, String contesta, Fim<Volta<Conversa>> fim) {
        try {
            JSONObject j = new JSONObject().put("categoria", categoria).put("assunto", assunto).put("texto", texto);
            if (contesta != null) j.put("contesta", contesta);
            ir(c, "POST", "/api/mod/suporte", j.toString(), Conversa::new, fim);
        } catch (JSONException e) {
            fim.pronto(new Volta<>(SEM_RESPOSTA, null, ""));
        }
    }

    public static void responder(Context c, String id, String texto, Fim<Volta<Conversa>> fim) {
        try {
            ir(c, "POST", "/api/mod/suporte/" + idLimpo(id) + "/responder", new JSONObject().put("texto", texto).toString(), Conversa::new, fim);
        } catch (JSONException e) {
            fim.pronto(new Volta<>(SEM_RESPOSTA, null, ""));
        }
    }

    public static void fechar(Context c, String id, Fim<Volta<Conversa>> fim) {
        ir(c, "POST", "/api/mod/suporte/" + idLimpo(id) + "/fechar", "{}", Conversa::new, fim);
    }

    private static <T> void ir(Context c, String metodo, String caminho, String corpo, Leitor<T> leitor, Fim<Volta<T>> fim) {
        Context app = c.getApplicationContext();
        rede.execute(() -> {
            Volta<T> v;
            try {
                PedidoBr.Resposta r = SEM_REDE && !servidorDeTeste ? new PedidoBr.Resposta(SEM_RESPOSTA, "") : PedidoBr.pedir(app, metodo, caminho, corpo);
                if (r == null) v = new Volta<>(SEM_CHAVE, null, "");
                else if (r.status == 200) v = new Volta<>(200, leitor.ler(new JSONObject(r.corpo)), "");
                else v = new Volta<>(r.status, null, r.status == 400 ? problema(r.corpo) : "");
            } catch (Throwable t) {
                Log.w(TAG, "suporte: " + t.getClass().getSimpleName());
                v = new Volta<>(SEM_RESPOSTA, null, "");
            }
            Volta<T> pronto = v;
            tela.post(() -> fim.pronto(pronto));
        });
    }

    private static String problema(String corpo) {
        try {
            return LinkDaFila.limpo(new JSONObject(corpo).optString("problema", ""), 300);
        } catch (JSONException e) {
            return "";
        }
    }

    // ------------------------------------------------------------------ o vídeo

    /** O dono ligou o vídeo do tutorial? O último que se soube; {@link #verSeTemVideo} pergunta. */
    public static boolean temVideo(Context c) { return prefs(c).getBoolean(VIDEO, false); }

    /** Com vídeo, a página do tutorial leva direto para ele (um redirecionamento); sem vídeo, ela mostra os passos. Sem a chave da conta. */
    public static void verSeTemVideo(Context c, Runnable mudou) {
        if (SEM_REDE) return;
        Context app = c.getApplicationContext();
        rede.execute(() -> {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(BuildConfig.SITE_URL + "/tutorial?parte=jogar").openConnection();
                boolean tem;
                try {
                    h.setInstanceFollowRedirects(false);
                    h.setConnectTimeout(8000);
                    h.setReadTimeout(8000);
                    int status = h.getResponseCode();
                    tem = status >= 300 && status < 400;
                } finally {
                    h.disconnect();
                }
                guardarVideo(app, tem);
                tela.post(mudou);
            } catch (Throwable t) {
                Log.i(TAG, "video: " + t.getClass().getSimpleName());   // fica o último que se soube
            }
        });
    }

    static void guardarVideo(Context c, boolean tem) { prefs(c).edit().putBoolean(VIDEO, tem).apply(); }

    // ------------------------------------------------------------------ o erro do app e o rascunho

    /**
     * Exatamente o que vai junto quando "Mandar junto o erro do app" está ligada, e só isto: a versão do app, o modelo do celular e os mods
     * ligados. A tela mostra esta mesma frase antes de mandar.
     */
    public static String doApp(Context c) {
        String marca = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim(), modelo = Build.MODEL == null ? "" : Build.MODEL.trim();
        String celular = modelo.toLowerCase(Locale.ROOT).startsWith(marca.toLowerCase(Locale.ROOT)) ? modelo : marca + " " + modelo;
        List<String> ligados = new ArrayList<>();
        for (ModsManager.Mod m : ModsManager.catalog(c)) {
            if (m.hidden ? m.listed : ModsManager.isEnabled(c, m)) ligados.add(m.name.replaceFirst("(?i)^cricri ", "") + " " + m.version);
        }
        return doApp(BuildConfig.VERSION_NAME, celular, ligados);
    }

    static String doApp(String versao, String celular, List<String> mods) {
        StringBuilder b = new StringBuilder("CriCri Mods ").append(LinkDaFila.limpo(versao, 24)).append(" · ").append(LinkDaFila.limpo(celular, 60))
                .append(" · Mods: ");
        if (mods.isEmpty()) return b.append("nenhum").toString();
        for (int i = 0; i < mods.size(); i++) {
            String m = (i == 0 ? "" : ", ") + LinkDaFila.limpo(mods.get(i), 60);
            if (b.length() + m.length() > MAIOR_DO_APP - 20) return b.append(" e mais ").append(mods.size() - i).toString();
            b.append(m);
        }
        return b.toString();
    }

    /** O texto que vai para a equipe. {@code doApp} null: a chave está desligada e nada do aparelho vai. */
    public static String comDoApp(String texto, String doApp) {
        return doApp == null || doApp.isEmpty() ? texto.trim() : texto.trim() + MARCA_DO_APP + doApp;
    }

    /** O que a pessoa escreveu e ainda não mandou, por lugar ("contar:entrar", "conversa:ID", "revisao"). Só neste aparelho. */
    public static String rascunho(Context c, String lugar) { return prefs(c).getString(RASCUNHO + lugar, ""); }

    public static void guardarRascunho(Context c, String lugar, String texto) {
        SharedPreferences.Editor e = prefs(c).edit();
        if (texto == null || texto.trim().isEmpty()) e.remove(RASCUNHO + lugar);
        else e.putString(RASCUNHO + lugar, texto);
        e.apply();
    }

    /** Ao desligar ou trocar a conta: nada dela fica no aparelho. */
    public static void esquecer(Context c) {
        conta++;
        statusDaSituacao = SEM_CHAVE;
        perguntadaEm = 0;
        boolean video = temVideo(c);
        prefs(c).edit().clear().putBoolean(VIDEO, video).apply();
        fecharAviso(c);
    }

    /** Tira da barra do celular o aviso "A equipe respondeu você". */
    public static void fecharAviso(Context c) { CentralDeAvisos.fecharSuporteNoAndroid(c); }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ palavras

    /** "2 dias e 5 horas", "5 horas e 20 minutos", "20 minutos". Só as duas partes maiores. */
    public static String duracao(long ms) {
        long minutos = Math.max(0, ms) / 60_000L;
        if (minutos == 0) return "menos de 1 minuto";
        long dias = minutos / 1440, horas = minutos / 60 % 24, resto = minutos % 60;
        if (dias > 0) return juntar(quantos(dias, "dia"), horas == 0 ? "" : quantos(horas, "hora"));
        if (horas > 0) return juntar(quantos(horas, "hora"), resto == 0 ? "" : quantos(resto, "minuto"));
        return quantos(resto, "minuto");
    }

    private static String quantos(long n, String nome) { return n + " " + nome + (n == 1 ? "" : "s"); }

    private static String juntar(String a, String b) { return b.isEmpty() ? a : a + " e " + b; }

    /** "24/12, às 14h20", no relógio do celular; com o ano quando não é o de agora. */
    public static String dia(long ms, long agora) {
        Calendar d = Calendar.getInstance(), hoje = Calendar.getInstance();
        d.setTimeInMillis(ms);
        hoje.setTimeInMillis(agora);
        String ano = d.get(Calendar.YEAR) == hoje.get(Calendar.YEAR) ? "" : "/" + d.get(Calendar.YEAR);
        return String.format(Locale.ROOT, "%02d/%02d%s, às %dh%02d", d.get(Calendar.DAY_OF_MONTH), d.get(Calendar.MONTH) + 1, ano,
                d.get(Calendar.HOUR_OF_DAY), d.get(Calendar.MINUTE));
    }

    /** O número do pedido vai no endereço: só letras, números, "-" e "_". */
    static String idLimpo(String id) { return id != null && id.matches("[A-Za-z0-9_-]{1,64}") ? id : ""; }

    private static String textoDe(JSONObject j, String campo) { return j.isNull(campo) ? "" : j.optString(campo, ""); }

    /** Texto de várias linhas, sem letras de controle nem as que viram a ordem da escrita. Nunca é lido como HTML. */
    static String texto(String s, int max) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length() && b.length() < max; i++) {
            char ch = s.charAt(i);
            boolean vira = ch >= 0x202A && ch <= 0x202E || ch >= 0x2066 && ch <= 0x2069;
            if (ch == '\n' || !Character.isISOControl(ch) && !vira) b.append(ch);
        }
        return b.toString().trim();
    }
}
