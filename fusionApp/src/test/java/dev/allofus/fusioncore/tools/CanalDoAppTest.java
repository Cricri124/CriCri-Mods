package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.util.Base64;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.HashMap;
import java.util.Map;

/**
 * (06/12/2026) O canal BETA do app: um segundo catálogo assinado em /mods/beta/. O que precisa valer para os jogadores: quem não escolhe
 * nada continua no estável de sempre; o catálogo de um canal nunca é aceito no outro; o beta tem pasta e número próprios (voltar para o
 * estável não esbarra no número do beta); sem o catálogo beta ainda baixado, valem os mods do estável; o APK beta só é oferecido no beta.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35)
public class CanalDoAppTest {
    private Context ctx;
    private KeyPair chaves;

    @Before
    public void preparar() throws Exception {
        ctx = ApplicationProvider.getApplicationContext();
        org.junit.Assume.assumeTrue("só no APK do site do pacote principal (sabor site)", "app".equals(ModsRemotos.CAMPO_APP));   // (06/12, sabores)
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        chaves = g.generateKeyPair();
        ModsRemotos.chaveParaTeste = Base64.encodeToString(chaves.getPublic().getEncoded(), Base64.NO_WRAP);
    }

    @After
    public void limpar() {
        ModsRemotos.chaveParaTeste = null;
    }

    @Test
    public void semEscolher_ficaNoBeta_eTrocarGuardaOCanal() {
        // (08/12) o APK do site é o CriCri Mods BETA: sem escolher, beta; voltar para o Estável fica guardado
        assertEquals(CanalDoApp.BETA, CanalDoApp.padrao(ctx));
        assertEquals(CanalDoApp.BETA, CanalDoApp.atual(ctx));
        assertTrue(CanalDoApp.podeTrocar(ctx));
        assertFalse("mesmo canal não muda nada", CanalDoApp.trocar(ctx, CanalDoApp.BETA));
        assertTrue(CanalDoApp.trocar(ctx, CanalDoApp.ESTAVEL));
        assertFalse(CanalDoApp.beta(ctx));
        assertTrue(CanalDoApp.trocar(ctx, CanalDoApp.BETA));
        assertTrue(CanalDoApp.beta(ctx));
        assertEquals(CanalDoApp.ESTAVEL, CanalDoApp.normalizar("qualquer coisa"));
        assertTrue(CanalDoApp.urlDosMods(CanalDoApp.BETA).endsWith("/mods/beta/"));
        assertTrue(CanalDoApp.urlDosMods(CanalDoApp.ESTAVEL).endsWith("/mods/"));
    }

    @Test
    public void catalogoDeUmCanal_nuncaEAceitoNoOutro() throws Exception {
        byte[] estavel = json(catalogo(5, null));
        byte[] beta = json(catalogo(5, "beta"));
        assertEquals(5, ModsRemotos.conferir(estavel, assinar(estavel), 0).numero);
        assertEquals(5, ModsRemotos.conferir(beta, assinar(beta), 0, CanalDoApp.BETA).numero);
        recusado(beta, CanalDoApp.ESTAVEL, "canal beta");
        recusado(estavel, CanalDoApp.BETA, "canal estavel");
        byte[] outro = json(catalogo(5, "alpha"));
        recusado(outro, CanalDoApp.ESTAVEL, "canal alpha");
        recusado(outro, CanalDoApp.BETA, "canal alpha");
    }

    /** O que ferramentas/publicar-mods.js --canal beta (Node) assina é o que o app (Java) aceita no beta, e só no beta. A chave do
     *  exemplo é de teste (gerada para isto), nunca a real. */
    @Test
    public void catalogoBetaDaFerramenta_confereSoNoBeta() throws Exception {
        ModsRemotos.chaveParaTeste = new String(recurso("mods-site/chave-de-teste-beta-publica.txt"), StandardCharsets.US_ASCII).trim();
        byte[] json = recurso("mods-site/catalogo-beta-node.json");
        byte[] sig = recurso("mods-site/catalogo-beta-node.json.sig");
        ModsRemotos.Catalogo c = ModsRemotos.conferir(json, sig, 0, CanalDoApp.BETA);
        assertEquals(1, c.numero);
        assertEquals("CriCriReplay-1.10.0-beta1.dll", c.mods.get(0).getString("url"));
        try {
            ModsRemotos.conferir(json, sig, 0, CanalDoApp.ESTAVEL);
            fail("o catálogo beta não pode valer no estável");
        } catch (ModsRemotos.Recusado r) {
            assertTrue(r.getMessage(), r.getMessage().contains("canal beta"));
        }
    }

    /** (08/12) O BETA do site sem /mods/beta/ no site (hoje a produção dá 404): confere o estável também, e ninguém fica sem mods nem
     *  preso num catálogo velho. Quando o catálogo beta aparece, ele passa a valer e o estável deixa de ser baixado. */
    @Test
    public void betaSemCatalogoBetaNoSite_continuaRecebendoOEstavel() throws Exception {
        assertTrue(CanalDoApp.beta(ctx));
        byte[] dll7 = "replay 1.9.0".getBytes(StandardCharsets.UTF_8);
        byte[] dll8 = "replay 1.9.1".getBytes(StandardCharsets.UTF_8);
        byte[] dllBeta = "replay 1.10.0-beta1".getBytes(StandardCharsets.UTF_8);
        Site semNada = new Site();
        Site estavel7 = new Site(catalogo(7, null, mod("com.cricri.replay", "1.9.0", "CriCriReplay.dll", "CriCriReplay-1.9.0.dll", dll7)))
                .com("CriCriReplay-1.9.0.dll", dll7);
        java.util.List<String> pedidos = new java.util.ArrayList<>();
        Map<String, ModsRemotos.Fonte> site = new HashMap<>();
        site.put(CanalDoApp.BETA, semNada);
        site.put(CanalDoApp.ESTAVEL, estavel7);
        ModsRemotos.FonteDoCanal fontes = c -> { pedidos.add(c); return site.get(c); };

        assertTrue("o estável desce mesmo no canal beta", ModsRemotos.verificarAgora(ctx, CanalDoApp.BETA, fontes));
        assertEquals(java.util.Arrays.asList(CanalDoApp.BETA, CanalDoApp.ESTAVEL), pedidos);
        assertNull(ModsRemotos.guardado(ctx, CanalDoApp.BETA));
        assertEquals(7, ModsRemotos.atual(ctx).numero);
        assertEquals("1.9.0", acharMod("com.cricri.replay").version);

        // o estável muda no site: o BETA acompanha (antes do conserto ficava parado no 7 para sempre)
        site.put(CanalDoApp.ESTAVEL, new Site(catalogo(8, null, mod("com.cricri.replay", "1.9.1", "CriCriReplay.dll", "CriCriReplay-1.9.1.dll", dll8)))
                .com("CriCriReplay-1.9.1.dll", dll8));
        assertTrue(ModsRemotos.verificarAgora(ctx, CanalDoApp.BETA, fontes));
        assertEquals(8, ModsRemotos.atual(ctx).numero);
        assertEquals("1.9.1", acharMod("com.cricri.replay").version);

        // o site ganha o /mods/beta/: vale o beta, e o estável não é mais pedido
        site.put(CanalDoApp.BETA, new Site(catalogo(1, "beta", mod("com.cricri.replay", "1.10.0-beta1", "CriCriReplay.dll", "CriCriReplay-1.10.0-beta1.dll", dllBeta)))
                .com("CriCriReplay-1.10.0-beta1.dll", dllBeta));
        pedidos.clear();
        assertTrue(ModsRemotos.verificarAgora(ctx, CanalDoApp.BETA, fontes));
        assertEquals(java.util.Collections.singletonList(CanalDoApp.BETA), pedidos);
        assertEquals("1.10.0-beta1", acharMod("com.cricri.replay").version);

        // quem voltou para o Estável: só o estável é pedido (nada muda para ele)
        pedidos.clear();
        assertTrue(CanalDoApp.trocar(ctx, CanalDoApp.ESTAVEL));
        assertFalse(ModsRemotos.verificarAgora(ctx, CanalDoApp.ESTAVEL, fontes));
        assertEquals(java.util.Collections.singletonList(CanalDoApp.ESTAVEL), pedidos);
        assertEquals("1.9.1", acharMod("com.cricri.replay").version);
    }

    @Test
    public void betaTemPastaENumeroProprios_eVoltarParaOEstavelFunciona() throws Exception {
        assertTrue(CanalDoApp.trocar(ctx, CanalDoApp.ESTAVEL));   // (08/12) o APK do site começa no beta; aqui a história começa no Estável
        byte[] dllEstavel = "replay 1.9.0".getBytes(StandardCharsets.UTF_8);
        byte[] dllBeta = "replay 1.10.0-beta1".getBytes(StandardCharsets.UTF_8);
        JSONObject cEstavel = catalogo(7, null, mod("com.cricri.replay", "1.9.0", "CriCriReplay.dll", "CriCriReplay-1.9.0.dll", dllEstavel));
        JSONObject cBeta = catalogo(40, "beta", mod("com.cricri.replay", "1.10.0-beta1", "CriCriReplay.dll", "CriCriReplay-1.10.0-beta1.dll", dllBeta));
        Site estavel = new Site(cEstavel).com("CriCriReplay-1.9.0.dll", dllEstavel);
        Site beta = new Site(cBeta).com("CriCriReplay-1.10.0-beta1.dll", dllBeta);

        // estável de sempre
        assertTrue(ModsRemotos.atualizar(ctx, ModsRemotos.prefs(ctx, CanalDoApp.ESTAVEL), estavel, CanalDoApp.ESTAVEL));
        assertEquals(7, ModsRemotos.atual(ctx).numero);

        // entra no beta: até o catálogo beta descer, valem os mods do estável
        assertTrue(CanalDoApp.trocar(ctx, CanalDoApp.BETA));
        assertEquals("sem o beta baixado, fica o estável", 7, ModsRemotos.atual(ctx).numero);
        assertTrue(ModsRemotos.atualizar(ctx, ModsRemotos.prefs(ctx, CanalDoApp.BETA), beta, CanalDoApp.BETA));
        ModsRemotos.Catalogo agora = ModsRemotos.atual(ctx);
        assertEquals(40, agora.numero);
        assertTrue(new File(ModsRemotos.pasta(ctx, CanalDoApp.BETA), "CriCriReplay-1.10.0-beta1.dll").isFile());
        assertNotNull(ModsRemotos.baixado(ctx, "CriCriReplay-1.10.0-beta1.dll", ModsRemotos.sha256(dllBeta)));
        // a pasta do estável ficou intacta (nada a migrar, nada perdido)
        assertTrue(new File(ModsRemotos.pasta(ctx), "CriCriReplay-1.9.0.dll").isFile());
        ModsManager.Mod usado = acharMod("com.cricri.replay");
        assertNotNull(usado);
        assertEquals("1.10.0-beta1", usado.version);

        // volta para o estável: o número 40 do beta não barra o 8 do estável
        assertTrue(CanalDoApp.trocar(ctx, CanalDoApp.ESTAVEL));
        assertEquals(7, ModsRemotos.atual(ctx).numero);
        JSONObject cEstavel8 = catalogo(8, null, mod("com.cricri.replay", "1.9.0", "CriCriReplay.dll", "CriCriReplay-1.9.0.dll", dllEstavel));
        assertTrue(ModsRemotos.atualizar(ctx, ModsRemotos.prefs(ctx, CanalDoApp.ESTAVEL),
                new Site(cEstavel8).com("CriCriReplay-1.9.0.dll", dllEstavel), CanalDoApp.ESTAVEL));
        assertEquals(8, ModsRemotos.atual(ctx).numero);
        assertEquals("1.9.0", acharMod("com.cricri.replay").version);
        assertNull("no estável, o DLL beta não é usado", ModsRemotos.baixado(ctx, "CriCriReplay-1.10.0-beta1.dll", ModsRemotos.sha256(dllBeta)));
    }

    @Test
    public void catalogoEstavelServidoNoEnderecoDoBeta_eRecusado_eNadaMuda() throws Exception {
        CanalDoApp.trocar(ctx, CanalDoApp.BETA);
        Site errado = new Site(catalogo(99, null));
        assertFalse(ModsRemotos.atualizar(ctx, ModsRemotos.prefs(ctx, CanalDoApp.BETA), errado, CanalDoApp.BETA));
        assertNull(ModsRemotos.guardado(ctx, CanalDoApp.BETA));
        assertEquals(0, ModsRemotos.prefs(ctx, CanalDoApp.BETA).getInt("ultimo_numero", 0));
    }

    @Test
    public void apkBeta_soEOferecidoNoCanalBeta() throws Exception {
        byte[] beta = json(catalogo(3, "beta").put("app", new JSONObject().put("versionCode", 12).put("versao", "0.3.8-beta1")
                .put("url", "https://cricribr.com.br/mods/beta/CriCri-Mods-0.3.8-beta1.apk").put("sha256", ModsRemotos.sha256(new byte[] {1}))
                .put("tamanho", 1234)));
        Site site = new Site(new JSONObject(new String(beta, StandardCharsets.UTF_8)));
        CanalDoApp.trocar(ctx, CanalDoApp.BETA);
        ModsRemotos.atualizar(ctx, ModsRemotos.prefs(ctx, CanalDoApp.BETA), site, CanalDoApp.BETA);
        AtualizacaoDoApp.Oferta o = AtualizacaoDoApp.disponivel(ctx, 11);
        assertNotNull(o);
        assertEquals("0.3.8-beta1", o.versao);
        CanalDoApp.trocar(ctx, CanalDoApp.ESTAVEL);
        assertNull("no estável, o APK beta some", AtualizacaoDoApp.disponivel(ctx, 11));
    }

    // ---------- ajudantes ----------

    /** O site de mentira: o catálogo assinado e os DLLs. */
    private final class Site implements ModsRemotos.Fonte {
        private final Map<String, byte[]> arquivos = new HashMap<>();

        /** Um site sem nada nesse endereço (404 em tudo), como o /mods/beta/ da produção hoje. */
        Site() {
        }

        Site(JSONObject catalogo) throws Exception {
            byte[] j = json(catalogo);
            arquivos.put("catalogo.json", j);
            arquivos.put("catalogo.json.sig", assinar(j));
        }

        Site com(String nome, byte[] dados) {
            arquivos.put(nome, dados);
            return this;
        }

        @Override
        public byte[] baixar(String nome, int limite) throws IOException {
            byte[] d = arquivos.get(nome);
            if (d == null) throw new IOException("HTTP 404 em " + nome);
            return d;
        }
    }

    private static JSONObject catalogo(int numero, String canal, JSONObject... mods) throws Exception {
        JSONArray lista = new JSONArray();
        for (JSONObject m : mods) lista.put(m);
        JSONObject c = new JSONObject().put("formato", 1).put("numero", numero).put("emitido", "2026-12-06T05:00:00Z").put("mods", lista);
        if (canal != null) c.put("canal", canal);
        return c;
    }

    private static JSONObject mod(String id, String versao, String arquivo, String url, byte[] dll) throws Exception {
        return new JSONObject().put("id", id).put("name", id).put("version", versao).put("file", arquivo)
                .put("url", url).put("sha256", ModsRemotos.sha256(dll)).put("description", "teste");
    }

    private static byte[] json(JSONObject o) {
        return o.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] assinar(byte[] dados) throws Exception {
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(chaves.getPrivate());
        s.update(dados);
        return Base64.encodeToString(s.sign(), Base64.NO_WRAP).getBytes(StandardCharsets.US_ASCII);
    }

    private void recusado(byte[] json, String canal, String parteDoMotivo) throws Exception {
        try {
            ModsRemotos.conferir(json, assinar(json), 0, canal);
            fail("devia recusar (" + parteDoMotivo + ")");
        } catch (ModsRemotos.Recusado r) {
            assertTrue(r.getMessage(), r.getMessage().contains(parteDoMotivo));
        }
    }

    private byte[] recurso(String nome) throws Exception {
        try (java.io.InputStream in = getClass().getClassLoader().getResourceAsStream(nome)) {
            assertNotNull("recurso " + nome, in);
            return in.readAllBytes();
        }
    }

    private ModsManager.Mod acharMod(String id) {
        for (ModsManager.Mod m : ModsManager.catalog(ctx)) if (m.id.equals(id)) return m;
        return null;
    }
}
