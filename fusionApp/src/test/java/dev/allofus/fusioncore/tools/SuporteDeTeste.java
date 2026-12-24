package dev.allofus.fusioncore.tools;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * (24/12) O servidor do suporte dos testes de tela: responde como o contrato (/api/mod/suporte e /api/mod/conta/situacao), lido pelo mesmo
 * código do app, sem rede. Guarda tudo o que o app mandou, para o teste olhar letra por letra.
 */
public final class SuporteDeTeste {
    private SuporteDeTeste() {}

    /** O que o app mandou: "MÉTODO caminho", e o corpo na mesma posição. */
    public static final List<String> pedidos = new ArrayList<>(), corpos = new ArrayList<>();
    /** 200: responde pelo contrato. Outro: esse número em todas as rotas do suporte. */
    public static int status, statusDaSituacao;
    /** Cai a internet só na hora de mandar. */
    public static boolean semInternetAoMandar, gravando, podeAbrir;
    public static String problema, situacao;
    public static final List<JSONObject> conversas = new ArrayList<>();
    public static JSONArray contestaveis, sugestoes;

    public static void ligar(Context c) {
        SuporteBr.servidorDeTeste = true;
        SuporteBr.rede = Runnable::run;
        pedidos.clear();
        corpos.clear();
        conversas.clear();
        status = statusDaSituacao = 200;
        semInternetAoMandar = gravando = false;
        podeAbrir = true;
        problema = null;
        situacao = livre();
        contestaveis = new JSONArray();
        sugestoes = new JSONArray();
        SuporteBr.esquecer(c);
        SuporteBr.guardarVideo(c, true);
    }

    public static void desligar(Context c) {
        SuporteBr.esquecer(c);
        SuporteBr.servidorDeTeste = false;
        SuporteBr.rede = Executors.newSingleThreadExecutor();
    }

    public static void video(Context c, boolean tem) { SuporteBr.guardarVideo(c, tem); }

    public static boolean temConta(Context c) { return ChaveBr.temChave(c); }

    public static void outraConta(Context c) throws Exception { ChaveBr.salvar(c, "cbr_outra_conta_de_teste"); }

    public static void tirarConta(Context c) { ChaveBr.apagar(c); }

    public static String doApp(Context c) { return SuporteBr.doApp(c); }

    /** O que a janela do Sábado diz quando o servidor recusa a chave; "|" e o botão, se houver. */
    public static String sabadoRecusado(android.app.Activity tela) {
        TelaDoSabado t = TelaDoSabado.abrir(tela, d -> { });
        t.mostrar(SabadoDoApp.ler(401, ""));
        android.widget.TextView botao = t.folha().findViewById(dev.allofus.fusioncore.R.id.sabado_acao);
        String s = ((android.widget.TextView) t.folha().findViewById(dev.allofus.fusioncore.R.id.sabado_sub)).getText() + "|"
                + (botao.getVisibility() == android.view.View.VISIBLE ? botao.getText() : "");
        t.folha().dismiss();
        return s;
    }

    /** Como se o minuto entre duas perguntas já tivesse passado. */
    public static void passouOMinuto(Context c) { SuporteBr.pediuRevisao(c, "", ""); }

    // ------------------------------------------------------------------ respostas

    public static String livre() { return "{\"castigo\":null,\"apelo\":null,\"respostas\":0}"; }

    /** {@code falta} em milissegundos; menor que zero: sem data. */
    public static JSONObject castigo(String tipo, long falta, boolean automatico, String... frases) {
        try {
            long agora = System.currentTimeMillis();
            JSONArray f = new JSONArray();
            for (String x : frases) f.put(x);
            return new JSONObject().put("contesta", "punicao:91").put("tipo", tipo).put("motivo", "Ofensa no chat").put("desde", agora - 19 * 3600_000L)
                    .put("ate", falta < 0 ? JSONObject.NULL : agora + falta).put("automatico", automatico).put("frases", f);
        } catch (JSONException e) { throw new AssertionError(e); }
    }

    public static String situacao(JSONObject castigo, String pedidoDeRevisao, String resultado, int respostas) {
        try {
            return new JSONObject().put("castigo", castigo == null ? JSONObject.NULL : castigo)
                    .put("apelo", pedidoDeRevisao == null ? JSONObject.NULL
                            : new JSONObject().put("pedido", pedidoDeRevisao).put("resultado", resultado).put("quando", System.currentTimeMillis()))
                    .put("respostas", respostas).toString();
        } catch (JSONException e) { throw new AssertionError(e); }
    }

    /** {@code textos}: "eu|hora|texto" ou "equipe|hora|texto". */
    public static JSONObject conversa(String id, String assunto, String categoria, String estado, String... textos) {
        try {
            JSONArray m = new JSONArray();
            for (String t : textos) {
                String[] p = t.split("\\|", 3);
                m.put(new JSONObject().put("equipe", p[0].equals("equipe")).put("hora", p[1]).put("texto", p[2]));
            }
            JSONObject c = new JSONObject().put("id", id).put("assunto", assunto).put("categoria", categoria).put("rotulo", assunto)
                    .put("estado", estado).put("hora", "hoje, 14h20").put("contesta", JSONObject.NULL).put("total", m.length()).put("mensagens", m);
            conversas.add(c);
            return c;
        } catch (JSONException e) { throw new AssertionError(e); }
    }

    public static JSONArray opcoes(String... idERotulo) {
        try {
            JSONArray a = new JSONArray();
            for (int i = 0; i < idERotulo.length; i += 2) a.put(new JSONObject().put("id", idERotulo[i]).put("rotulo", idERotulo[i + 1]));
            return a;
        } catch (JSONException e) { throw new AssertionError(e); }
    }

    /** O corpo do último POST. */
    public static JSONObject mandado() {
        for (int i = pedidos.size() - 1; i >= 0; i--) if (pedidos.get(i).startsWith("POST")) {
            try { return new JSONObject(corpos.get(i)); } catch (JSONException e) { throw new AssertionError(e); }
        }
        return null;
    }

    public static int quantos(String pedido) {
        int n = 0;
        for (String p : pedidos) if (p.equals(pedido)) n++;
        return n;
    }

    // ------------------------------------------------------------------ o servidor

    static PedidoBr.Resposta responder(String metodo, String caminho, String json) throws Exception {
        pedidos.add(metodo + " " + caminho);
        corpos.add(json == null ? "" : json);
        if (caminho.equals("/api/mod/conta/situacao")) return new PedidoBr.Resposta(statusDaSituacao, statusDaSituacao == 200 ? situacao : "");
        if (!caminho.startsWith("/api/mod/suporte")) return new PedidoBr.Resposta(401, "");   // com a conta suspensa, todas as outras são assim
        if (semInternetAoMandar && metodo.equals("POST")) throw new java.io.IOException("sem internet");
        if (problema != null && metodo.equals("POST")) return new PedidoBr.Resposta(400, new JSONObject().put("problema", problema).toString());
        if (status != 200) return new PedidoBr.Resposta(status, "");
        String resto = caminho.substring("/api/mod/suporte".length());
        if (resto.isEmpty() && metodo.equals("GET")) return ok(lista());
        if (resto.isEmpty()) {
            JSONObject j = new JSONObject(json);
            // o pedido de revisão passa a aparecer na situação, como no servidor
            if (j.getString("categoria").equals("punicao")) situacao = new JSONObject(situacao).put("apelo", new JSONObject()
                    .put("pedido", "P" + (900 + conversas.size())).put("resultado", "esperando").put("quando", System.currentTimeMillis())).toString();
            return ok(conversa("P" + (900 + conversas.size()), j.getString("assunto"), j.getString("categoria"), "aberto", "eu|agora|" + j.getString("texto")));
        }
        String[] p = resto.substring(1).split("/");
        for (JSONObject c : conversas) if (c.getString("id").equals(p[0])) {
            if (p.length > 1 && p[1].equals("fechar")) c.put("estado", "fechado");
            if (p.length > 1 && p[1].equals("responder")) {
                c.getJSONArray("mensagens").put(new JSONObject().put("equipe", false).put("hora", "agora").put("texto", new JSONObject(json).getString("texto")));
                c.put("total", c.getInt("total") + 1).put("estado", "aberto");
            }
            return ok(c);
        }
        return new PedidoBr.Resposta(404, "");
    }

    private static JSONObject lista() throws JSONException {
        JSONArray a = new JSONArray();
        for (JSONObject c : conversas) a.put(new JSONObject().put("id", c.get("id")).put("assunto", c.get("assunto")).put("categoria", c.get("categoria"))
                .put("rotulo", c.get("rotulo")).put("estado", c.get("estado")).put("hora", c.get("hora")).put("mensagens", c.get("total")));
        return new JSONObject().put("gravando", gravando).put("pedidos", a).put("categorias", new JSONArray()).put("sugestoes", sugestoes)
                .put("contestaveis", contestaveis).put("podeAbrir", podeAbrir);
    }

    private static PedidoBr.Resposta ok(JSONObject j) { return new PedidoBr.Resposta(200, j.toString()); }

    @Implements(PedidoBr.class)
    public static class Servidor {
        @Implementation protected static PedidoBr.Resposta pedir(Context app, String metodo, String caminho) throws java.io.IOException {
            return pedir(app, metodo, caminho, null);
        }

        @Implementation protected static PedidoBr.Resposta pedir(Context app, String metodo, String caminho, String json) throws java.io.IOException {
            if (ChaveBr.ler(app) == null) return null;
            try {
                return responder(metodo, caminho, json);
            } catch (java.io.IOException e) {
                throw e;
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }
    }
}
