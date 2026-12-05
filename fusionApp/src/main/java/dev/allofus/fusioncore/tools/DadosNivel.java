package dev.allofus.fusioncore.tools;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Somente o contrato já entregue pelo servidor. Ausência é null, nunca zero. */
public final class DadosNivel {
    public final JSONObject conta;
    public final Long nivel, xp, xpDoNivel, xpDoProximo;
    public final Long rankingGeral, rankingDoMes;

    public DadosNivel(String json) throws JSONException {
        conta = new JSONObject(json);
        nivel = positivo(conta, "nivel");
        xp = inteiro(conta, "xp");
        xpDoNivel = inteiro(conta, "xpDoNivel");
        xpDoProximo = inteiro(conta, "xpDoProximo");
        JSONObject ranking = conta.optJSONObject("ranking");
        rankingGeral = positivo(ranking, "deSempre");
        // SiteDaApiDoModConta.ContaNoMod: daSemana = s.PosicaoDoMes.
        rankingDoMes = positivo(ranking, "daSemana");
    }

    public boolean temProgresso() {
        return xp != null && xpDoNivel != null && xpDoProximo != null && xpDoProximo > xpDoNivel && xp >= xpDoNivel;
    }

    public long xpNesteNivel() { return temProgresso() ? Math.min(xp - xpDoNivel, xpDoProximo - xpDoNivel) : 0; }
    public long tamanhoDoNivel() { return temProgresso() ? xpDoProximo - xpDoNivel : 0; }
    public int progresso() { return temProgresso() ? (int) Math.round(1000.0 * xpNesteNivel() / tamanhoDoNivel()) : 0; }

    public static Long inteiro(JSONObject objeto, String campo) {
        Object v = objeto == null ? null : objeto.opt(campo);
        if (!(v instanceof Number)) return null;
        double d = ((Number) v).doubleValue();
        // Limite exato de JSON/IEEE-754: rejeita overflow, frações e números negativos.
        if (!Double.isFinite(d) || d < 0 || d > 9007199254740991d || d != Math.floor(d)) return null;
        return ((Number) v).longValue();
    }

    public static Long positivo(JSONObject objeto, String campo) {
        Long n = inteiro(objeto, campo);
        return n != null && n > 0 ? n : null;
    }

    public static Double numero(JSONObject objeto, String campo) {
        Object v = objeto == null ? null : objeto.opt(campo);
        if (!(v instanceof Number)) return null;
        double n = ((Number) v).doubleValue();
        return Double.isFinite(n) && n >= 0 ? n : null;
    }

    public static String texto(JSONObject objeto, String campo) {
        Object v = objeto == null ? null : objeto.opt(campo);
        return v instanceof String ? limpo((String) v) : "";
    }

    public static String limpo(String texto) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < texto.length() && b.length() < 300; i++) {
            char c = texto.charAt(i);
            b.append(Character.isISOControl(c) || Character.getType(c) == Character.FORMAT ? ' ' : c);
        }
        return b.toString().trim();
    }

    public static String textos(JSONArray lista) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; lista != null && i < Math.min(20, lista.length()); i++) {
            Object v = lista.opt(i);
            if (!(v instanceof String)) continue;
            String s = limpo((String) v);
            if (s.isEmpty()) continue;
            if (b.length() > 0) b.append(", ");
            b.append(s);
        }
        return b.toString();
    }
}
