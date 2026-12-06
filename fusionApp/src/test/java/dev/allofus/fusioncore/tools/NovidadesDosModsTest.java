package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

/**
 * CriCri Mods (13/11, ele: "faça as atualizações quando forem publicadas nos mods, aparece uma notificação no mod atualizado e
 * quando eu clico no mod aparece, quando foi atualizado, o que chegou"). What must hold:
 *  - the catalog's "novidades" and "atualizado" reach the mod, also from what ferramentas/publicar-mods.js signs;
 *  - a catalog without them (every one up to n 7) and a malformed one keep working: the mod is never dropped for it;
 *  - "Atualizado" lights only when a mod's version goes up after the person saw it, and goes away when it is opened;
 *  - a new install (no catalog yet) or the first app with this does not light every mod up.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35)
public class NovidadesDosModsTest {
    private Context ctx;
    private CatalogoDeTeste site;

    @Before
    public void preparar() throws Exception {
        ctx = ApplicationProvider.getApplicationContext();
        org.junit.Assume.assumeTrue("canal sem catálogo do site (stable/Play)", dev.allofus.fusioncore.tools.ModsRemotos.ligado());
        site = new CatalogoDeTeste();
    }

    @After
    public void limpar() {
        CatalogoDeTeste.limpar();
    }

    // ---------- reading the fields ----------

    /** What publicar-mods.js (Node) signs with "novidades" and "atualizado" is what the app reads (a throwaway key made for this test). */
    @Test
    public void catalogoDaFerramentaComNovidades_chegaNoMod() throws Exception {
        ModsRemotos.chaveParaTeste = new String(recurso("mods-site/chave-de-teste-publica.txt"), StandardCharsets.US_ASCII).trim();
        byte[] json = recurso("mods-site/catalogo-novidades.json");
        byte[] sig = recurso("mods-site/catalogo-novidades.json.sig");
        ModsRemotos.Catalogo c = ModsRemotos.conferir(json, sig, 0);

        ModsManager.Mod replay = new ModsManager.Mod(c.mods.get(0), true);
        assertEquals(Arrays.asList("Botão de pular a reunião no replay.", "Os nomes ficam em cima dos bonecos, como no jogo."), replay.novidades);
        assertTrue(replay.atualizado, replay.atualizado.matches("\\d{4}-\\d{2}-\\d{2}"));
        ModsManager.Mod servidor = new ModsManager.Mod(c.mods.get(1), true);
        assertTrue("sem o campo: lista vazia", servidor.novidades.isEmpty());
        assertFalse("o dia vem mesmo sem novidades", servidor.atualizado.isEmpty());

        // the conference is the same as ever: the APK's own key does not take this test key's catalog
        ModsRemotos.chaveParaTeste = null;
        try {
            ModsRemotos.conferir(json, sig, 0);
            fail("a chave do app aceitou o catalogo da chave de teste");
        } catch (ModsRemotos.Recusado r) {
            assertTrue(r.getMessage().contains("assinatura"));
        }
    }

    /** The catalogs already on the phones have neither field: the mod is used as always, with nothing extra to show. */
    @Test
    public void catalogoAntigoSemOCampo_continuaValendo() throws Exception {
        ModsRemotos.chaveParaTeste = null;   // the real key: catalogo-node.json was signed by the real tool before this field existed
        ModsRemotos.Catalogo antigo = ModsRemotos.conferir(recurso("mods-site/catalogo-node.json"), recurso("mods-site/catalogo-node.json.sig"), 0);
        for (JSONObject entrada : antigo.mods) {
            if (entrada.optBoolean("retirado", false)) continue;
            ModsManager.Mod m = new ModsManager.Mod(entrada, true);
            assertTrue(m.novidades.isEmpty());
            assertEquals("", m.atualizado);
        }

        site = new CatalogoDeTeste();
        byte[] dll = "replay 9".getBytes(StandardCharsets.UTF_8);
        site.guardar(ctx, CatalogoDeTeste.catalogo(2, CatalogoDeTeste.mod("com.cricri.replay", "9.0.0", "CriCriReplay.dll", "CriCriReplay-9.0.0.dll", dll)),
                "CriCriReplay-9.0.0.dll", dll);
        ModsManager.Mod usado = acharMod(ModsManager.catalog(ctx), "com.cricri.replay");
        assertTrue(usado.remoto);
        assertEquals("9.0.0", usado.version);
        assertTrue(usado.novidades.isEmpty());
        assertEquals("", usado.atualizado);
    }

    /** Malformed fields are ignored, never a reason to fall back to the APK's version. */
    @Test
    public void camposMalFormados_naoDerrubamOMod() throws Exception {
        byte[] dll = "replay 9".getBytes(StandardCharsets.UTF_8);
        JSONObject texto = CatalogoDeTeste.mod("com.cricri.replay", "9.0.0", "CriCriReplay.dll", "CriCriReplay-9.0.0.dll", dll)
                .put("novidades", "uma frase solta, sem lista").put("atualizado", "2026-13-45");
        site.guardar(ctx, CatalogoDeTeste.catalogo(2, texto), "CriCriReplay-9.0.0.dll", dll);
        ModsManager.Mod usado = acharMod(ModsManager.catalog(ctx), "com.cricri.replay");
        assertTrue(usado.remoto);
        assertEquals("9.0.0", usado.version);
        assertTrue(usado.novidades.isEmpty());
        assertEquals("dia que não existe", "", usado.atualizado);

        // a list with things that are not sentences keeps only the sentences, at most 8
        JSONArray mistura = new JSONArray().put("  Uma.  ").put(7).put("").put(JSONObject.NULL).put(new JSONObject()).put("Duas.");
        for (int i = 3; i <= 12; i++) mistura.put("Frase " + i + ".");
        JSONObject lista = CatalogoDeTeste.mod("com.cricri.replay", "9.0.0", "CriCriReplay.dll", "CriCriReplay-9.0.0.dll", dll)
                .put("novidades", mistura).put("atualizado", "ontem");
        site.guardar(ctx, CatalogoDeTeste.catalogo(3, lista), null, null);
        usado = acharMod(ModsManager.catalog(ctx), "com.cricri.replay");
        assertTrue(usado.remoto);
        assertEquals(8, usado.novidades.size());
        assertEquals("Uma.", usado.novidades.get(0));
        assertEquals("Duas.", usado.novidades.get(1));
        assertEquals("Frase 8.", usado.novidades.get(7));
        assertEquals("", usado.atualizado);
    }

    // ---------- the "Atualizado" notice ----------

    /** A new install: no notice before the first catalog, and the catalog's versions count as seen when it arrives. */
    @Test
    public void instalacaoNova_naoAcendeNada() throws Exception {
        CatalogoDeTeste.limpar();
        List<ModsManager.Mod> doApk = ModsManager.catalog(ctx);
        ModsManager.conhecer(ctx, doApk);
        for (ModsManager.Mod m : doApk) assertFalse(m.name, ModsManager.temNovidade(ctx, m));

        // the first catalog arrives with a Replay newer than the APK's: seen as it is, nothing lit
        site = new CatalogoDeTeste();
        byte[] dll = "replay 9".getBytes(StandardCharsets.UTF_8);
        site.guardar(ctx, CatalogoDeTeste.catalogo(1, CatalogoDeTeste.mod("com.cricri.replay", "9.0.0", "CriCriReplay.dll", "CriCriReplay-9.0.0.dll", dll)),
                "CriCriReplay-9.0.0.dll", dll);
        List<ModsManager.Mod> comSite = ModsManager.catalog(ctx);
        assertEquals("9.0.0", acharMod(comSite, "com.cricri.replay").version);
        ModsManager.conhecer(ctx, comSite);
        for (ModsManager.Mod m : comSite) assertFalse(m.name, ModsManager.temNovidade(ctx, m));
    }

    /** The version goes up: lit on that mod only; opening it puts it out; and an older copy coming back does not light it again. */
    @Test
    public void versaoNova_acendeSoAquele_eAbrirApaga() throws Exception {
        site.guardar(ctx, CatalogoDeTeste.catalogo(7), null, null);   // the phone already had a catalog
        List<ModsManager.Mod> antes = ModsManager.catalog(ctx);
        ModsManager.conhecer(ctx, antes);
        for (ModsManager.Mod m : antes) assertFalse(m.name, ModsManager.temNovidade(ctx, m));

        byte[] dll = "replay 9".getBytes(StandardCharsets.UTF_8);
        site.guardar(ctx, CatalogoDeTeste.catalogo(8, CatalogoDeTeste.mod("com.cricri.replay", "9.0.0", "CriCriReplay.dll", "CriCriReplay-9.0.0.dll", dll)),
                "CriCriReplay-9.0.0.dll", dll);
        List<ModsManager.Mod> depois = ModsManager.catalog(ctx);
        ModsManager.conhecer(ctx, depois);   // drawing the list again does not count as seeing it
        ModsManager.Mod replay = acharMod(depois, "com.cricri.replay");
        assertTrue(ModsManager.temNovidade(ctx, replay));
        for (ModsManager.Mod m : depois) if (m != replay) assertFalse(m.name, ModsManager.temNovidade(ctx, m));

        ModsManager.marcarVisto(ctx, replay);
        assertFalse(ModsManager.temNovidade(ctx, replay));

        // catalog 9 drops the site's Replay (the APK's 1.8.1 is back), catalog 10 brings 9.0.0 again: still seen
        site.guardar(ctx, CatalogoDeTeste.catalogo(9), null, null);
        ModsManager.Mod doApk = acharMod(ModsManager.catalog(ctx), "com.cricri.replay");
        assertFalse(doApk.remoto);
        assertFalse(ModsManager.temNovidade(ctx, doApk));
        ModsManager.marcarVisto(ctx, doApk);
        site.guardar(ctx, CatalogoDeTeste.catalogo(10, CatalogoDeTeste.mod("com.cricri.replay", "9.0.0", "CriCriReplay.dll", "CriCriReplay-9.0.0.dll", dll)),
                "CriCriReplay-9.0.0.dll", dll);
        assertFalse(ModsManager.temNovidade(ctx, acharMod(ModsManager.catalog(ctx), "com.cricri.replay")));
    }

    /** "hoje", "ontem", "em 13/11": the days counted on the phone's calendar. */
    @Test
    public void diasDesde() {
        Calendar hoje = Calendar.getInstance();
        hoje.clear();
        hoje.set(2026, Calendar.NOVEMBER, 13, 23, 50, 0);
        assertEquals(Integer.valueOf(0), ModsManager.diasDesde("2026-11-13", hoje));
        assertEquals(Integer.valueOf(1), ModsManager.diasDesde("2026-11-12", hoje));
        assertEquals(Integer.valueOf(13), ModsManager.diasDesde("2026-10-31", hoje));
        assertEquals(Integer.valueOf(-1), ModsManager.diasDesde("2026-11-14", hoje));
        hoje.set(2027, Calendar.JANUARY, 1, 0, 5, 0);
        assertEquals(Integer.valueOf(1), ModsManager.diasDesde("2026-12-31", hoje));
        for (String errado : new String[]{null, "", "ontem", "13/11/2026", "2026-11-31", "2026-13-01", "2026-1-5", "2026-11-13T10:00"}) {
            assertNull(errado, ModsManager.diasDesde(errado, hoje));
        }
    }

    // ---------- helpers ----------

    private static ModsManager.Mod acharMod(List<ModsManager.Mod> mods, String id) {
        for (ModsManager.Mod m : mods) if (m.id.equals(id)) return m;
        return null;
    }

    private byte[] recurso(String nome) throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(nome)) {
            assertNotNull("recurso " + nome, in);
            return in.readAllBytes();
        }
    }
}
