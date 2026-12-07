package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.net.Uri;
import android.system.Os;
import android.util.Log;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * CriCri Mods (07/12/2026, pedido do CriCri): "Ver replay" da denúncia. O app da equipe abre {@code cricrimods://replay?t=TOKEN&s=SEGUNDO}
 * e o CriCri Mods abre o jogo no replay exato da partida denunciada.
 *
 * O app NUNCA decide o acesso: ele só confere o formato, exige a conta do CRICRI BR no aparelho e passa o pedido ao mod Replay. O mod
 * troca o token pelo filme no servidor (/api/mod/*, com a chave da conta), que confere token de uso único, de 5 min, da MESMA conta e
 * de cargo da equipe (Dono, Moderador, Ajudante). Copiado para outra pessoa, o link não abre nada.
 *
 * Como o pedido chega ao mod: um arquivo privado (no_backup) com 1 linha JSON {"v":1,"acao":"ver-denuncia","t":"…","s":N,"criadoEm":ms} (o
 * formato do PedidoDoApp do Replay, combinado com a sessão do Replay em 07/12). No JOGAR,
 * {@link #VARIAVEL} recebe o CAMINHO desse arquivo (o .NET só lê o ambiente quando o jogo abre; o arquivo pode ser escrito depois, com
 * o jogo aberto). O mod lê, apaga na hora e ignora pedido com mais de 5 min. O token nunca vai para o log.
 */
public final class LinkDoReplay {
    private static final String TAG = "LinkDoReplay";
    public static final String VARIAVEL = "CRICRI_REPLAY_DENUNCIA";
    static final String ARQUIVO = "replay-denuncia.json";
    static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{16,256}");
    static final int SEGUNDO_MAXIMO = 4 * 60 * 60;
    public static final long VALIDADE_MS = 5 * 60 * 1000L;

    private LinkDoReplay() {}

    /** O que o link pede. */
    public static final class Pedido {
        public final String token;
        public final int segundo;

        Pedido(String token, int segundo) {
            this.token = token;
            this.segundo = segundo;
        }
    }

    /** Puro: o pedido do link, ou null se não é um link de replay válido. Só t e s são lidos. */
    public static Pedido doLink(Uri link) {
        if (link == null || !"cricrimods".equals(link.getScheme()) || !"replay".equals(link.getHost())) return null;
        String t;
        String s;
        try {
            t = link.getQueryParameter("t");
            s = link.getQueryParameter("s");
        } catch (Exception e) {
            return null;
        }
        if (t == null || !TOKEN.matcher(t).matches()) return null;
        int segundo = 0;
        if (s != null && !s.isEmpty()) {
            if (!s.matches("\\d{1,5}")) return null;
            segundo = Integer.parseInt(s);
            if (segundo > SEGUNDO_MAXIMO) return null;
        }
        return new Pedido(t, segundo);
    }

    static File arquivo(Context context) {
        return new File(context.getNoBackupFilesDir(), ARQUIVO);
    }

    /** Grava o pedido para o mod (sobrescreve o anterior). Com o jogo aberto, o mod o pega no menu ou no lobby. */
    public static boolean guardar(Context context, Pedido pedido, long agora) {
        try {
            String json = new JSONObject().put("v", 1).put("acao", "ver-denuncia").put("t", pedido.token).put("s", pedido.segundo)
                    .put("criadoEm", agora)
                    .toString();
            File f = arquivo(context);
            File tmp = new File(f.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp, false)) {
                out.write(json.getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(f)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return false;
            }
            Log.i(TAG, "pedido de replay guardado (segundo " + pedido.segundo + ")");
            return true;
        } catch (Exception e) {
            Log.w(TAG, "nao guardei o pedido de replay: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * No JOGAR (BootstrapActivity, ao lado do ChaveBr.prepararJogo): o mod recebe o caminho do arquivo. Pedido velho (mais de 5 min) é
     * apagado aqui, para nunca abrir um replay que a pessoa nem lembra.
     */
    public static void prepararJogo(Context context) {
        File f = arquivo(context);
        if (f.isFile() && System.currentTimeMillis() - f.lastModified() > VALIDADE_MS) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
        try {
            Os.setenv(VARIAVEL, f.getAbsolutePath(), true);
        } catch (Exception e) {
            Log.w(TAG, "setenv " + VARIAVEL + ": " + e.getClass().getSimpleName());
        }
    }

    /** "Sair" da conta do CRICRI BR: o pedido pendente sai junto. */
    public static void esquecer(Context context) {
        //noinspection ResultOfMethodCallIgnored
        arquivo(context).delete();
    }

    static String ler(Context context) throws IOException {
        return new String(java.nio.file.Files.readAllBytes(arquivo(context).toPath()), StandardCharsets.UTF_8);
    }
}
