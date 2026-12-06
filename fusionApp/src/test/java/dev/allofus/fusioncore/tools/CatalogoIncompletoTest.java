package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * (03/12, 0.3.5) When a mod of a new catalog does not come down, the app must not go back, without a word, to the old DLL inside the APK:
 * the last whole catalog keeps working, and the next check finishes the job. "retirado" never waits.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35)
public class CatalogoIncompletoTest {
    private Context ctx;
    private SharedPreferences prefs;
    private KeyPair chaves;
    private final Map<String, byte[]> site = new HashMap<>();
    private final Set<String> semRede = new HashSet<>();
    private final ModsRemotos.Fonte fonte = (nome, limite) -> {
        byte[] b = semRede.contains(nome) ? null : site.get(nome);
        if (b == null) throw new IOException("caiu " + nome);
        return b;
    };

    @Before
    public void preparar() throws Exception {
        org.junit.Assume.assumeTrue("canal sem catálogo do site (stable/Play)", ModsRemotos.ligado());
        ctx = ApplicationProvider.getApplicationContext();
        prefs = ctx.getSharedPreferences("teste_catalogo", Context.MODE_PRIVATE);
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        chaves = g.generateKeyPair();
        ModsRemotos.chaveParaTeste = Base64.encodeToString(chaves.getPublic().getEncoded(), Base64.NO_WRAP);
        publicar(17, mod("1.0.0", "um"));
        assertTrue(ModsRemotos.atualizar(ctx, prefs, fonte));
        assertEquals(17, ModsRemotos.atual(ctx).numero);
    }

    @After
    public void limpar() {
        ModsRemotos.chaveParaTeste = null;
    }

    @Test
    public void downloadQueFalhaMantemOCatalogoAnteriorInteiro() throws Exception {
        publicar(18, mod("1.1.0", "dois"));
        semRede.add("A-1.1.0.dll");
        assertFalse(ModsRemotos.atualizar(ctx, prefs, fonte));
        assertEquals("fica o anterior", 17, ModsRemotos.atual(ctx).numero);
        assertNotNull("e a DLL dele", ModsRemotos.baixado(ctx, "A-1.0.0.dll", ModsRemotos.sha256("um".getBytes())));
        assertEquals("o aviso", 1, prefs.getInt("faltaram", 0));
        assertEquals("tenta de novo na proxima abertura", 0, prefs.getLong("ultima_verificacao", -1));

        semRede.clear();
        assertTrue(ModsRemotos.atualizar(ctx, prefs, fonte));
        assertEquals(18, ModsRemotos.atual(ctx).numero);
        assertEquals(0, prefs.getInt("faltaram", -1));
        assertNotNull(ModsRemotos.baixado(ctx, "A-1.1.0.dll", ModsRemotos.sha256("dois".getBytes())));
        assertNull("a versao velha sai", ModsRemotos.baixado(ctx, "A-1.0.0.dll", ModsRemotos.sha256("um".getBytes())));
    }

    @Test
    public void dllQueNaoConfereTambemMantemOAnterior() throws Exception {
        publicar(18, mod("1.1.0", "dois"));
        site.put("A-1.1.0.dll", "trocada".getBytes(StandardCharsets.UTF_8));
        assertFalse(ModsRemotos.atualizar(ctx, prefs, fonte));
        assertEquals(17, ModsRemotos.atual(ctx).numero);
    }

    @Test
    public void retiradoNaoEsperaDownload() throws Exception {
        publicar(18, mod("1.1.0", "dois"), new JSONObject().put("id", "b.mod").put("retirado", true));
        semRede.add("A-1.1.0.dll");
        ModsRemotos.atualizar(ctx, prefs, fonte);
        assertEquals("a emergencia vale na hora", 18, ModsRemotos.atual(ctx).numero);
    }

    private JSONObject mod(String versao, String conteudo) throws Exception {
        byte[] dll = conteudo.getBytes(StandardCharsets.UTF_8);
        site.put("A-" + versao + ".dll", dll);
        return CatalogoDeTeste.mod("a.mod", versao, "A.dll", "A-" + versao + ".dll", dll);
    }

    private void publicar(int numero, JSONObject... mods) throws Exception {
        byte[] json = CatalogoDeTeste.catalogo(numero, mods).toString().getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(chaves.getPrivate());
        s.update(json);
        site.put("catalogo.json", json);
        site.put("catalogo.json.sig", Base64.encodeToString(s.sign(), Base64.NO_WRAP).getBytes(StandardCharsets.US_ASCII));
    }
}
