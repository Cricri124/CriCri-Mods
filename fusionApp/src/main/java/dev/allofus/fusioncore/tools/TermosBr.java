package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.system.Os;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.allofus.fusioncore.BuildConfig;

/**
 * (24/12, ele: "pq não faz o aceitar termos direto do app ao invés do jogo pra não ser chato?") Os Termos do CRICRI BR aceitos aqui, antes de abrir o
 * jogo, em vez de parar a pessoa na porta da sala.
 *  - O texto e a versão vêm do servidor (GET /api/mod/termos), com a cópia guardada para abrir sem internet. A marca é o SHA-256 dos bytes que
 *    chegaram: é ela que diz qual texto a pessoa viu. Servidor antigo ou com a chave do dono desligada responde 404: nada disto aparece.
 *  - O aceite fica neste celular (no_backup), com a versão, a marca, a idade e o login do Among Us de quem tocou. Ele não prova quem é a pessoa: o
 *    jogo entrega ao servidor na primeira sala (variável de ambiente, como a chave do CRICRI BR), junto da conta que a Epic confirmou.
 *  - Um aceite serve para uma conta. Entrou outra conta do Google, a tela pergunta de novo com o nome dela.
 *  - Menos de 13 anos: nada é guardado.
 */
public final class TermosBr {
    private static final String TAG = "CriCriTermos";
    /** Lida pelo CriCriServidor quando a sala pede os termos. Sem segredo nenhum: o aceite sozinho não abre nada. */
    public static final String VARIAVEL = "CRICRI_BR_TERMOS";
    private static final String TEXTO = "cricri-br-termos.json", ACEITE = "cricri-br-termos-aceite.json";
    private static final String PREFS = "cricri_termos";
    private static final String CHEGOU_EM_DIA = "conta_em_dia", CHEGOU = "conta_sabe", RETIRADO = "conta_retirado", ACEITO_EM = "conta_aceito_em",
            DONO_DA_CHAVE = "dono_da_chave", PULOU = "pulou";
    private static final int LIMITE = 512 * 1024;

    /** Os testes abrem a tela inicial dezenas de vezes: nenhum deles fala com o servidor de verdade. */
    private static final boolean SEM_REDE = "robolectric".equals(android.os.Build.FINGERPRINT);

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static final Handler tela = new Handler(Looper.getMainLooper());
    private static Documento lido;
    private static long lidoEm = -1;

    private TermosBr() {}

    public static final class Parte {
        public final String id, nome, titulo, curto, html;
        public final List<String> resumo = new ArrayList<>();

        Parte(JSONObject o) {
            id = o.optString("id");
            titulo = o.optString("titulo");
            nome = o.optString("nome", titulo);
            curto = o.optString("curto");
            html = o.optString("html");
            JSONArray r = o.optJSONArray("resumo");
            for (int i = 0; r != null && i < r.length(); i++) resumo.add(r.optString(i));
        }
    }

    public static final class Faixa {
        public final String id, curto;

        Faixa(JSONObject o) {
            id = o.optString("id");
            curto = o.optString("curto", o.optString("rotulo"));
        }
    }

    /** O texto de agora, como o servidor mandou. */
    public static final class Documento {
        public final String versao, marca, frase, menorId, menorTexto, rodape;
        public final List<Parte> partes = new ArrayList<>();
        public final List<Faixa> faixas = new ArrayList<>();
        final Set<String> aindaValem = new HashSet<>();

        Documento(byte[] corpo) throws Exception {
            JSONObject o = new JSONObject(new String(corpo, StandardCharsets.UTF_8));
            marca = sha256(corpo);
            versao = o.getString("versao");
            frase = o.getString("frase");
            rodape = o.optString("rodape");
            JSONObject menor = o.getJSONObject("menorDe13");
            menorId = menor.getString("id");
            menorTexto = menor.getString("texto");
            JSONArray p = o.getJSONArray("partes"), f = o.getJSONArray("faixas"), v = o.optJSONArray("aindaValem");
            for (int i = 0; i < p.length(); i++) partes.add(new Parte(p.getJSONObject(i)));
            for (int i = 0; i < f.length(); i++) faixas.add(new Faixa(f.getJSONObject(i)));
            for (int i = 0; v != null && i < v.length(); i++) aindaValem.add(v.optString(i));
            if (versao.isEmpty() || partes.isEmpty() || faixas.isEmpty()) throw new IOException("termos incompletos");
        }

        Faixa faixa(String id) {
            for (Faixa f : faixas) if (f.id.equals(id)) return f;
            return null;
        }
    }

    /** O que a pessoa aceitou neste celular. */
    public static final class Aceite {
        public final String versao, idade;
        public final long em;
        final String id, marca, dono, conta;
        /** O jogo já entregou ao servidor. */
        public boolean usado() { return !conta.isEmpty(); }

        Aceite(JSONObject o) {
            id = o.optString("id");
            versao = o.optString("versao");
            marca = o.optString("marca");
            idade = o.optString("idade");
            em = o.optLong("em");
            dono = o.optString("dono");
            conta = o.optString("conta");
        }
    }

    // ---------- o texto ----------

    /** O texto guardado, ou null: servidor sem isto (ou desligado), ou nunca baixou. */
    public static synchronized Documento documento(Context context) {
        File f = arquivo(context, TEXTO);
        if (!f.isFile()) {
            lido = null;
            return null;
        }
        if (lido != null && lidoEm == f.lastModified()) return lido;
        try {
            lido = new Documento(lerArquivo(f));
            lidoEm = f.lastModified();
        } catch (Exception e) {
            Log.w(TAG, "texto guardado ilegivel; apaguei (" + e.getClass().getSimpleName() + ")");
            lido = null;
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
        return lido;
    }

    /** Ao abrir o app, em segundo plano: o texto (só se mudou) e, com a chave do CRICRI BR, se a conta está com os termos em dia. */
    public static void atualizar(Context context, Runnable depois) {
        if (SEM_REDE) return;
        Context app = context.getApplicationContext();
        fila.execute(() -> {
            try {
                buscarTexto(app);
                if (documento(app) != null && ChaveBr.temChave(app)) guardarConta(app, PedidoBr.pedir(app, "GET", "/api/mod/termos/conta"));
            } catch (Throwable t) {
                Log.i(TAG, "sem resposta: " + t.getClass().getSimpleName());   // fica a copia guardada
            }
            if (depois != null) tela.post(depois);
        });
    }

    private static void buscarTexto(Context app) throws Exception {
        Documento antes = documento(app);
        HttpURLConnection c = (HttpURLConnection) new URL(BuildConfig.SITE_URL + "/api/mod/termos").openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestProperty("Accept", "application/json");
            if (antes != null) c.setRequestProperty("If-None-Match", "\"" + antes.marca + "\"");
            int status = c.getResponseCode();
            if (status == 200) {
                byte[] corpo;
                try (InputStream in = c.getInputStream()) { corpo = ler(in); }
                receber(app, corpo);
            } else if (status == 404 || status == 401) {
                // desligado pelo dono, ou servidor de antes: a tela some e o jogo pergunta como sempre
                esquecerTexto(app);
            }
        } finally {
            c.disconnect();
        }
    }

    /** O texto que chegou. Só troca o guardado se dá para ler inteiro. */
    static synchronized void receber(Context app, byte[] corpo) throws Exception {
        new Documento(corpo);
        gravar(arquivo(app, TEXTO), corpo);
        lido = null;
    }

    static synchronized void esquecerTexto(Context app) {
        //noinspection ResultOfMethodCallIgnored
        arquivo(app, TEXTO).delete();
        lido = null;
    }

    static void guardarConta(Context app, PedidoBr.Resposta r) throws Exception {
        if (r == null || r.status != 200) return;
        JSONObject o = new JSONObject(r.corpo);
        prefs(app).edit().putBoolean(CHEGOU, true).putBoolean(CHEGOU_EM_DIA, o.optBoolean("emDia")).putBoolean(RETIRADO, o.optBoolean("retirado"))
                .putLong(ACEITO_EM, o.optLong("aceitoEm")).apply();
        // Retirou depois de aceitar aqui (no site, em Minha conta, ou noutro celular): o aceite guardado acabou. O que foi feito depois fica.
        Aceite a = aceite(app);
        if (o.optBoolean("retirado") && a != null && a.dono.equals(donoDoLogin(app)) && a.em <= o.optLong("retiradoEm")) apagarAceite(app);
    }

    // ---------- precisa perguntar? ----------

    /**
     * Antes de abrir o jogo: a pessoa entrou com a conta dela (o convidado não joga no CRICRI BR) e ainda não aceitou este texto com ela. Na dúvida,
     * false: o jogo pergunta na sala, como sempre.
     */
    public static boolean precisa(Context context) {
        Documento d = documento(context);
        String dono = donoDoLogin(context);
        return d != null && dono != null && !emDia(context) && !(d.marca + dono).equals(prefs(context).getString(PULOU, ""));
    }

    /** A linha de Conta: só com o texto do servidor e com alguém para aceitar. */
    public static boolean temOQueMostrar(Context context) { return documento(context) != null && donoDoLogin(context) != null; }

    /** Esta pessoa já aceitou o texto que vale: pela conta do CRICRI BR, ou aqui neste celular. */
    public static boolean emDia(Context context) {
        Documento d = documento(context);
        if (d == null) return false;
        String dono = donoDoLogin(context);
        Aceite a = aceite(context);
        if (a != null && a.dono.equals(dono) && (a.marca.equals(d.marca) || (a.usado() && (a.versao.equals(d.versao) || d.aindaValem.contains(a.versao))))) return true;
        // sem resposta ainda, quem tem a chave já aceitou um dia
        return chaveDestaConta(context) && (!prefs(context).getBoolean(CHEGOU, false) || prefs(context).getBoolean(CHEGOU_EM_DIA, false));
    }

    /** A conta já existe no CRICRI BR e os termos mudaram: a tela pede só o aceite (a idade fica a da conta). */
    public static boolean soOAceite(Context context) {
        return chaveDestaConta(context) && prefs(context).getBoolean(CHEGOU, false) && !prefs(context).getBoolean(CHEGOU_EM_DIA, false);
    }

    /** A pessoa tirou o aceite, em Conta ou no site. */
    public static boolean retirado(Context context) {
        return soOAceite(context) && prefs(context).getBoolean(RETIRADO, false);
    }

    /** "Agora não": não pergunta de novo este texto para esta conta. Em Conta continua dando para aceitar. */
    public static void pular(Context context) {
        Documento d = documento(context);
        String dono = donoMesmoVencido(context);
        if (d != null && dono != null) prefs(context).edit().putString(PULOU, d.marca + dono).apply();
    }

    /** Quando aceitou (ms), ou 0. */
    public static long aceitoEm(Context context) {
        Aceite a = aceite(context);
        if (a != null && a.dono.equals(donoDoLogin(context))) return a.em;
        return chaveDestaConta(context) && prefs(context).getBoolean(CHEGOU_EM_DIA, false) ? prefs(context).getLong(ACEITO_EM, 0) : 0;
    }

    // ---------- o aceite ----------

    /**
     * O toque em ACEITO TUDO: guarda o texto exato, a idade e de quem é o login. {@code idade} null com {@link #soOAceite}.
     * O login do Google vale uma hora. Quem deixou a tela aberta e tocou depois (24/12, Note 13 do CriCri) continua sendo a mesma pessoa: o aceite é
     * da conta escrita na tela, e o JOGAR renova o login antes de abrir o jogo. Se ela entrar com outra conta, a tela pergunta de novo.
     */
    public static void aceitar(Context context, Documento d, String idade) throws Exception {
        String dono = donoMesmoVencido(context);
        if (dono == null) throw new IllegalStateException("sem login");
        boolean so = soOAceite(context);
        if (!so && (d.faixa(idade) == null || d.menorId.equals(idade))) throw new IllegalArgumentException("idade");
        byte[] sorteio = new byte[16];
        new SecureRandom().nextBytes(sorteio);
        JSONArray partes = new JSONArray();
        for (Parte p : d.partes) partes.put(p.id);
        gravar(arquivo(context, ACEITE), new JSONObject().put("id", hex(sorteio)).put("versao", d.versao).put("marca", d.marca).put("aceitos", partes)
                .put("idade", so ? "" : idade).put("em", System.currentTimeMillis()).put("dono", dono).put("conta", "")
                .toString().getBytes(StandardCharsets.UTF_8));
        prefs(context).edit().remove(PULOU).apply();
        Log.i(TAG, "termos " + d.versao + " aceitos no app");
    }

    public static Aceite aceite(Context context) {
        JSONObject o = aceiteCru(context);
        return o == null ? null : new Aceite(o);
    }

    private static JSONObject aceiteCru(Context context) {
        File f = arquivo(context, ACEITE);
        if (!f.isFile()) return null;
        try {
            return new JSONObject(new String(lerArquivo(f), StandardCharsets.UTF_8));
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            return null;
        }
    }

    /** No JOGAR (BootstrapActivity, ao lado do ChaveBr.prepararJogo): o jogo recebe o aceite deste login e deste texto; outro, nada. */
    public static void prepararJogo(Context context) {
        try {
            String pronto = paraOJogo(context);
            if (pronto != null) Os.setenv(VARIAVEL, pronto, true);
            else Os.unsetenv(VARIAVEL);
        } catch (Exception e) {
            Log.w(TAG, "setenv " + VARIAVEL + ": " + e.getClass().getSimpleName());
        }
    }

    /** O que o mod manda ao servidor (sem o login do Google), ou null. */
    static String paraOJogo(Context context) throws Exception {
        Documento d = documento(context);
        JSONObject o = aceiteCru(context);
        if (d == null || o == null || !d.marca.equals(o.optString("marca")) || !o.optString("dono").equals(donoDoLogin(context))) return null;
        o.remove("dono");
        o.remove("conta");
        return o.toString();
    }

    /** Chamada pelo CriCriServidor, dentro do jogo, quando o servidor guardou o aceite: de qual conta ele é agora. */
    public static void usadoNoJogo(String conta) throws Exception {
        Context app = (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        if (app != null) usado(app, conta);
    }

    static void usado(Context app, String conta) throws Exception {
        JSONObject o = aceiteCru(app);
        if (o == null || conta == null || !conta.matches("[0-9a-f]{64}")) return;
        gravar(arquivo(app, ACEITE), o.put("conta", conta.substring(0, 16)).toString().getBytes(StandardCharsets.UTF_8));
    }

    public interface Fim { void pronto(int texto); }

    /** RETIRAR O ACEITE, em Conta. O que o jogo ainda não entregou some daqui; o que já virou conta sai no servidor, com a chave. */
    public static void retirar(Context context, Fim fim) {
        Context app = context.getApplicationContext();
        Aceite a = aceite(app);
        if (!chaveDestaConta(app)) {
            boolean usado = a != null && a.usado();
            if (!usado) apagarAceite(app);
            fim.pronto(usado ? dev.allofus.fusioncore.R.string.termos_retirar_sem_conta : dev.allofus.fusioncore.R.string.termos_retirado);
            return;
        }
        fila.execute(() -> {
            int texto = dev.allofus.fusioncore.R.string.chave_br_sem_servidor;
            try {
                PedidoBr.Resposta r = PedidoBr.pedir(app, "POST", "/api/mod/termos/retirar");
                if (r != null && r.status == 200) {
                    guardarConta(app, r);
                    apagarAceite(app);
                    texto = dev.allofus.fusioncore.R.string.termos_retirado;
                }
            } catch (Throwable t) {
                Log.w(TAG, "retirar: " + t.getClass().getSimpleName());
            }
            final int pronto = texto;
            tela.post(() -> fim.pronto(pronto));
        });
    }

    static void apagarAceite(Context app) {
        //noinspection ResultOfMethodCallIgnored
        arquivo(app, ACEITE).delete();
        prefs(app).edit().remove(PULOU).apply();
    }

    // ---------- de quem é ----------

    /** ChaveBr: chegou uma chave (pelo jogo ou colada). Ela é da conta que está com o login agora; o que se sabia da outra sai. */
    static void chaveNova(Context context) {
        String dono = donoDoLogin(context);
        SharedPreferences.Editor e = prefs(context).edit().remove(CHEGOU).remove(CHEGOU_EM_DIA).remove(RETIRADO).remove(ACEITO_EM);
        if (dono != null) e.putString(DONO_DA_CHAVE, dono);
        else e.remove(DONO_DA_CHAVE);
        e.apply();
    }

    static void semChave(Context context) {
        prefs(context).edit().remove(CHEGOU).remove(CHEGOU_EM_DIA).remove(RETIRADO).remove(ACEITO_EM).remove(DONO_DA_CHAVE).apply();
    }

    /** Tem a chave do CRICRI BR, e ela não é sabidamente de outro login. */
    private static boolean chaveDestaConta(Context context) {
        if (!ChaveBr.temChave(context)) return false;
        String dono = prefs(context).getString(DONO_DA_CHAVE, null), agora = donoDoLogin(context);
        return dono == null || agora == null || dono.equals(agora);
    }

    /** Um resumo do login do Google (nunca o id em claro), ou null para o convidado e o login vencido. */
    static String donoDoLogin(Context context) {
        Conta.Login login = Conta.carregar(context);
        return login != null && login.valido() ? resumo(login) : null;
    }

    /** O mesmo, também com o login vencido (null só para o convidado): de quem é a tela que ficou aberta. */
    private static String donoMesmoVencido(Context context) {
        Conta.Login login = Conta.carregar(context);
        return login != null ? resumo(login) : null;
    }

    private static String resumo(Conta.Login login) {
        if (login.sub == null || login.sub.isEmpty()) return null;
        return sha256(("termos:" + login.sub).getBytes(StandardCharsets.UTF_8)).substring(0, 32);
    }

    // ---------- miudezas ----------

    private static SharedPreferences prefs(Context context) { return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    private static File arquivo(Context context, String nome) { return new File(context.getNoBackupFilesDir(), nome); }

    private static void gravar(File destino, byte[] corpo) throws IOException {
        File temp = new File(destino.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(corpo);
            out.getFD().sync();
        }
        if (!temp.renameTo(destino)) throw new IOException("nao gravei " + destino.getName());
    }

    private static byte[] lerArquivo(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return ler(in); }
    }

    private static byte[] ler(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
            if (b.size() > LIMITE) throw new IOException("grande demais");
        }
        return b.toByteArray();
    }

    private static String sha256(byte[] b) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }
}
