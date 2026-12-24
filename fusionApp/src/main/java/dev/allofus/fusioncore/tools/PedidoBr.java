package dev.allofus.fusioncore.tools;

import android.content.Context;


import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import dev.allofus.fusioncore.BuildConfig;

/**
 * Um pedido ao servidor do CRICRI BR com a chave do mod guardada pelo {@link ChaveBr}. Só HTTPS; a chave só no cabeçalho, nunca no endereço nem
 * no log. (23/12, o dono: "pode tirar o login da twitch as lives nao vao mais usar isso": o que ligava a Twitch saiu daqui.)
 */
final class PedidoBr {
    private static final String BASE = BuildConfig.SITE_URL;
    /** (24/12) Uma conversa do suporte tem até 30 mensagens de 2.000 letras, e cada letra com acento chega em 6. */
    private static final int LIMITE_RESPOSTA = 512 * 1024;

    private PedidoBr() {
    }

    static final class Resposta {
        final int status;
        final String corpo;

        Resposta(int status, String corpo) {
            this.status = status;
            this.corpo = corpo;
        }
    }

    static Resposta pedir(Context app, String metodo, String caminho) throws IOException { return pedir(app, metodo, caminho, null); }

    /** {@code json}: o corpo do POST; null manda "{}". */
    static Resposta pedir(Context app, String metodo, String caminho, String json) throws IOException {
        String chave = ChaveBr.ler(app);
        if (chave == null) return null;
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + caminho).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setRequestMethod(metodo);
            c.setRequestProperty("Authorization", "Bearer " + chave);
            c.setRequestProperty("Accept", "application/json");
            if ("POST".equals(metodo)) {
                byte[] corpo = (json == null ? "{}" : json).getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setFixedLengthStreamingMode(corpo.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(corpo);
                }
            }
            int status = c.getResponseCode();
            InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            String texto = "";
            if (in != null) {
                try (InputStream fechar = in) {
                    texto = new String(ler(fechar), StandardCharsets.UTF_8);
                }
            }
            return new Resposta(status, texto);
        } finally {
            c.disconnect();
        }
    }

    private static byte[] ler(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > LIMITE_RESPOSTA) break;
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

}
