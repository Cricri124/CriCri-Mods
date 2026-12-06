package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CriCri Mods (06/12/2026, canal STABLE / Google Play): as peças da Unity que o build do site BAIXA (libunity desestripada + símbolos e
 * as bibliotecas base) vindo DE DENTRO do próprio app, para a versão da loja não baixar código nenhum (política "Device and Network
 * Abuse"). Sem os arquivos no app, nada muda: devolve false e o Bootstrap segue como antes (a falha honesta "este build não tem a peça").
 *
 * Onde ficam no app (assets do sabor stable, colocados por quem monta o build, com licença para distribuir):
 * <pre>
 *   assets/pecas-da-unity/&lt;versão da Unity, ex. 2022.3.62f3&gt;/&lt;abi&gt;/libunity.so
 *   assets/pecas-da-unity/&lt;versão da Unity&gt;/&lt;abi&gt;/libunity.sym.so
 *   assets/pecas-da-unity/&lt;X.Y.Z, ex. 2022.3.62&gt;/base-libraries.zip
 * </pre>
 * São copiados uma vez por versão do app (carimbo com versionCode + data da atualização) para os MESMOS lugares onde o download do site
 * os deixaria, então o resto do Bootstrap e o BepInEx não sabem a diferença.
 */
public final class PecasDaUnityEmbutidas {
    private static final String TAG = "PecasEmbutidas";
    static final String PASTA = "pecas-da-unity";
    private static final String CARIMBO = ".pecas-embutidas";

    /** De onde vêm os arquivos (no app: os assets; nos testes: uma pasta). */
    public interface Fonte {
        /** null quando o arquivo não existe. */
        InputStream abrir(String caminho) throws IOException;
    }

    private PecasDaUnityEmbutidas() {}

    static Fonte dosAssets(Context context) {
        return caminho -> {
            try {
                return context.getAssets().open(caminho);
            } catch (java.io.FileNotFoundException e) {
                return null;
            }
        };
    }

    static String carimboDoApp(Context context) {
        try {
            PackageInfo p = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(p) + "|" + p.lastUpdateTime;
        } catch (Exception e) {
            return "?";
        }
    }

    /** A libunity embutida para esta versão da Unity e ABI, no lugar onde o download a deixaria. */
    public static boolean libunity(Context context, File destino, String versaoUnity, String abi) {
        return libunity(dosAssets(context), carimboDoApp(context), destino, versaoUnity, abi);
    }

    static boolean libunity(Fonte fonte, String carimbo, File destino, String versaoUnity, String abi) {
        if (versaoUnity == null || abi == null) return false;
        String base = PASTA + "/" + versaoUnity.trim() + "/" + abi + "/";
        return copiar(fonte, carimbo, base + "libunity.so", new File(destino, "libunity.so"))
                && copiar(fonte, carimbo, base + "libunity.sym.so", new File(destino, "libunity.sym.so"));
    }

    /**
     * As bibliotecas base da Unity embutidas, como {@code <bepInExDir>/unity-libs/<X.Y.Z>.zip} (onde {@link UnityBaseLibraries} as
     * deixaria). Quem chama aponta o BepInEx para elas ({@link Utilities#setUnityBaseLibrariesSource}); o arquivo já estando lá, nada
     * é baixado.
     */
    public static boolean bibliotecasBase(Context context, File bepInExDir, String versaoUnity) {
        return bibliotecasBase(dosAssets(context), carimboDoApp(context), bepInExDir, versaoUnity);
    }

    static boolean bibliotecasBase(Fonte fonte, String carimbo, File bepInExDir, String versaoUnity) {
        String exata = versaoExata(versaoUnity);
        if (exata == null) return false;
        return copiar(fonte, carimbo, PASTA + "/" + exata + "/base-libraries.zip", new File(bepInExDir, "unity-libs/" + exata + ".zip"));
    }

    /** "2022.3.62f3" → "2022.3.62". */
    static String versaoExata(String versaoUnity) {
        if (versaoUnity == null) return null;
        Matcher m = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)").matcher(versaoUnity.trim());
        return m.find() ? m.group(1) + "." + m.group(2) + "." + m.group(3) : null;
    }

    /** Copia o asset para o destino, a não ser que a cópia desta mesma versão do app já esteja lá. */
    static boolean copiar(Fonte fonte, String carimbo, String caminho, File destino) {
        File marca = new File(destino.getParentFile(), destino.getName() + CARIMBO);
        String esperado = carimbo + "|" + caminho;
        if (destino.isFile() && destino.length() > 0 && esperado.equals(ler(marca))) return true;
        File parte = new File(destino.getPath() + ".parte");
        try (InputStream in = fonte.abrir(caminho)) {
            if (in == null) return false;
            File pai = destino.getParentFile();
            if (pai != null && !pai.isDirectory() && !pai.mkdirs()) throw new IOException("sem pasta " + pai);
            long total = 0;
            try (OutputStream out = new FileOutputStream(parte, false)) {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) != -1) {
                    out.write(b, 0, n);
                    total += n;
                }
            }
            if (total == 0) throw new IOException("vazio: " + caminho);
            if (destino.exists() && !destino.delete()) throw new IOException("não apaguei " + destino);
            if (!parte.renameTo(destino)) throw new IOException("não movi " + parte);
            escrever(marca, esperado);
            Log.i(TAG, "Copiado de dentro do app: " + caminho + " (" + total + " bytes)");
            return true;
        } catch (IOException e) {
            Log.w(TAG, "Não deu para copiar " + caminho, e);
            //noinspection ResultOfMethodCallIgnored
            parte.delete();
            return false;
        }
    }

    private static String ler(File f) {
        if (!f.isFile()) return null;
        try (InputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[(int) Math.min(f.length(), 4096)];
            int n = in.read(b);
            return n <= 0 ? "" : new String(b, 0, n, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private static void escrever(File f, String texto) throws IOException {
        try (OutputStream out = new FileOutputStream(f, false)) {
            out.write(texto.getBytes(StandardCharsets.UTF_8));
        }
    }
}
