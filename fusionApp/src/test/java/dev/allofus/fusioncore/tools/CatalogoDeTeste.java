package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;

/**
 * For the tests outside this package (the screen tests): a site catalog signed with a key made for the test and left on the
 * phone the way ModsRemotos.verificar leaves it. While one exists, the app accepts that key instead of the real one;
 * {@link #limpar()} puts the real one back.
 */
public final class CatalogoDeTeste {
    private final KeyPair chaves;

    public CatalogoDeTeste() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        chaves = g.generateKeyPair();
        ModsRemotos.chaveParaTeste = Base64.encodeToString(chaves.getPublic().getEncoded(), Base64.NO_WRAP);
    }

    public static void limpar() {
        ModsRemotos.chaveParaTeste = null;
    }

    public static JSONObject catalogo(int numero, JSONObject... mods) throws Exception {
        JSONArray lista = new JSONArray();
        for (JSONObject m : mods) lista.put(m);
        return new JSONObject().put("formato", 1).put("numero", numero).put("emitido", "2026-11-13T19:00:00Z").put("mods", lista);
    }

    /** An entry with what the catalog needs; the test adds name, details, "novidades", "atualizado"... */
    public static JSONObject mod(String id, String versao, String arquivo, String url, byte[] dll) throws Exception {
        return new JSONObject().put("id", id).put("name", id).put("version", versao).put("file", arquivo)
                .put("url", url).put("sha256", ModsRemotos.sha256(dll)).put("description", "teste");
    }

    /** The catalog, its signature and (when given) one downloaded DLL, in the app's folder. */
    public void guardar(Context ctx, JSONObject catalogo, String url, byte[] dll) throws Exception {
        File dir = ModsRemotos.pasta(ctx);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("sem " + dir);
        byte[] json = catalogo.toString().getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(chaves.getPrivate());
        s.update(json);
        escrever(new File(dir, "catalogo.json"), json);
        escrever(new File(dir, "catalogo.json.sig"), Base64.encodeToString(s.sign(), Base64.NO_WRAP).getBytes(StandardCharsets.US_ASCII));
        if (url != null) escrever(new File(dir, url), dll);
    }

    /** One more downloaded DLL next to the catalog already there. */
    public void guardarDll(Context ctx, String url, byte[] dll) throws Exception {
        escrever(new File(ModsRemotos.pasta(ctx), url), dll);
    }

    private static void escrever(File f, byte[] dados) throws Exception {
        try (FileOutputStream out = new FileOutputStream(f, false)) {
            out.write(dados);
        }
    }
}
