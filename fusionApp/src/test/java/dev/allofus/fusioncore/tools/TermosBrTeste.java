package dev.allofus.fusioncore.tools;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;

/** (24/12) O que TermosNoAppTest faz no lugar do servidor e do jogo. */
public final class TermosBrTeste {
    private TermosBrTeste() {}

    public static void limpar(Context c) {
        TermosBr.esquecerTexto(c);
        TermosBr.apagarAceite(c);
        TermosBr.semChave(c);
        //noinspection ResultOfMethodCallIgnored
        new File(c.getNoBackupFilesDir(), "cricri-br-chave.bin").delete();
    }

    public static void receber(Context c, byte[] corpo) throws Exception { TermosBr.receber(c, corpo); }

    public static void esquecer(Context c) { TermosBr.esquecerTexto(c); }

    public static String paraOJogo(Context c) throws Exception { return TermosBr.paraOJogo(c); }

    public static void usado(Context c, String conta) throws Exception { TermosBr.usado(c, conta); }

    public static void salvarVencido(Context c, String token, String nome, String sub) throws Exception { Conta.salvar(c, new Conta.Login(token, nome, 0, sub)); }

    public static String idadeGuardada(Context c) throws Exception {
        try (java.io.FileInputStream in = new java.io.FileInputStream(new File(c.getNoBackupFilesDir(), "cricri-br-termos-aceite.json"))) {
            return new JSONObject(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getString("idade");
        }
    }

    /** Só a existência do arquivo importa aqui: nenhuma chave de verdade. */
    public static void comChave(Context c) throws Exception {
        try (FileOutputStream out = new FileOutputStream(new File(c.getNoBackupFilesDir(), "cricri-br-chave.bin"))) { out.write(1); }
        TermosBr.chaveNova(c);
    }

    /** A resposta do servidor para quem retirou o aceite, com a hora. */
    public static void retirouEm(Context c, long quando) throws Exception {
        TermosBr.guardarConta(c, new PedidoBr.Resposta(200, new JSONObject().put("emDia", false).put("retirado", true).put("retiradoEm", quando).put("aceitoEm", 1766500000000L).toString()));
    }

    public static void conta(Context c, boolean emDia, boolean retirado) throws Exception {
        TermosBr.guardarConta(c, new PedidoBr.Resposta(200, new JSONObject().put("emDia", emDia).put("retirado", retirado).put("aceitoEm", 1766500000000L).toString()));
    }
}
