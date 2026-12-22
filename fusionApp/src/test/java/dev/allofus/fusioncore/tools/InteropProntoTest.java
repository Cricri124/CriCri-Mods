package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.util.Base64;

import androidx.test.core.app.ApplicationProvider;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowPackageManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * (13/11) "O mod fecha ao carregar" no Moto g24: gerar o interop no celular levou o app a 3 GB. Estes testes conferem, sem rede, o caminho
 * do interop pronto: o que é aceito (assinatura, jogo, BepInEx, zip), o que é recusado sem mexer em nada, e a opção do BepInEx que segue a
 * marca (false só com o pacote certo no lugar; true de volta quando o jogo muda).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class InteropProntoTest {
    private static final String JOGO = "com.innersloth.spacemafia";
    private static final long CODIGO = 7616;

    @Rule public TemporaryFolder pasta = new TemporaryFolder();

    private Context ctx;
    private KeyPair chaves;
    private String bepinex;
    private File bepInExDir;

    /** O site de mentira: nome → bytes; conta quantas vezes foi chamado. */
    private final Map<String, byte[]> site = new HashMap<>();
    private int chamadas;
    private final InteropPronto.Fonte fonte = new InteropPronto.Fonte() {
        @Override
        public byte[] ler(String nome, int limite) {
            chamadas++;
            return site.get(nome);
        }

        @Override
        public long baixar(String nome, File destino, long limite, InteropPronto.Andamento andamento) throws IOException {
            chamadas++;
            byte[] b = site.get(nome);
            if (b == null) throw new IOException("404 " + nome);
            try (OutputStream out = new FileOutputStream(destino)) {
                out.write(b);
            }
            return b.length;
        }
    };

    @Before
    public void preparar() throws Exception {
        ctx = ApplicationProvider.getApplicationContext();
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        chaves = g.generateKeyPair();
        ModsRemotos.chaveParaTeste = Base64.encodeToString(chaves.getPublic().getEncoded(), Base64.NO_WRAP);
        bepinex = InteropPronto.sha256(ctx.getAssets().open(InteropPronto.ZIP_DO_BEPINEX));
        instalarJogo(CODIGO, 1_000L);
        bepInExDir = pasta.newFolder("BepInEx");
        escrever(new File(bepInExDir, "config/BepInEx.cfg"),
                "[IL2CPP]\n\n## Se desligado...\n# Setting type: Boolean\n# Default value: true\nUpdateInteropAssemblies = true\n\nScanMethodRefs = false\n");
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getNoBackupFilesDir(), InteropPronto.MARCA).delete();
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt").delete();
    }

    @After
    public void limpar() {
        ModsRemotos.chaveParaTeste = null;
    }

    // ---------------- o fluxo inteiro ----------------

    @Test
    public void semPacoteNoSiteNadaMuda() throws Exception {
        assertFalse(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertEquals("true", opcao());
        assertFalse(new File(bepInExDir, "interop").exists());
    }

    @Test
    public void pacoteCertoFicaNoLugarEOBepInExNaoGera() throws Exception {
        publicar(pacote(arquivosDoInterop()), CODIGO, bepinex);
        long[] andou = { -1, -1 };
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, new InteropPronto.Andamento() {
            @Override public void comecou(long total) { andou[0] = total; }
            @Override public void andou(long feito, long total) { andou[1] = feito; }
        }));
        File interop = new File(bepInExDir, "interop");
        assertEquals("abc123", ler(new File(interop, "assembly-hash.txt")));
        assertTrue(new File(interop, "__Generated.dll").isFile());
        assertEquals("false", opcao());
        assertTrue(andou[0] > 0);
        assertFalse(new File(bepInExDir, "interop.novo").exists());
        // a conferência de integridade da mesma abertura não apaga o que acabou de chegar
        assertFalse(Integridade.conferirInterop(interop, new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt"), versaoDoJogo()));
        assertTrue(new File(interop, UnityBaseLibraries.CORE).isFile());

        // a próxima abertura nem vai ao site
        chamadas = 0;
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertEquals(0, chamadas);
        assertEquals("false", opcao());
    }

    @Test
    public void oPacoteTrocaUmInteropJaLembradoSemSerApagadoDepois() throws Exception {
        // um interop gerado pela metade e já lembrado pela integridade (o celular de 4 GB que caiu no meio)
        File interop = new File(bepInExDir, "interop");
        escrever(new File(interop, "Assembly-CSharp.dll"), "pela metade");
        Integridade.conferirInterop(interop, new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt"), versaoDoJogo());
        publicar(pacote(arquivosDoInterop()), CODIGO, bepinex);
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertFalse(Integridade.conferirInterop(interop, new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt"), versaoDoJogo()));
        assertEquals("abc123", ler(new File(interop, "assembly-hash.txt")));
    }

    @Test
    public void jogoAtualizadoVoltaAGerar() throws Exception {
        publicar(pacote(arquivosDoInterop()), CODIGO, bepinex);
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        instalarJogo(CODIGO + 1, 2_000L);
        assertFalse(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertEquals("true", opcao());
        assertFalse(new File(ctx.getNoBackupFilesDir(), InteropPronto.MARCA).exists());
    }

    @Test
    public void interopGeradoAquiDepoisDaAtualizacaoNaoBaixaNada() throws Exception {
        File interop = new File(bepInExDir, "interop");
        for (Map.Entry<String, byte[]> e : arquivosDoInterop().entrySet()) escrever(new File(interop, e.getKey()), e.getValue());
        assertTrue(new File(interop, "assembly-hash.txt").setLastModified(System.currentTimeMillis()));
        publicar(pacote(arquivosDoInterop()), CODIGO, bepinex);
        chamadas = 0;
        assertFalse(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertEquals(0, chamadas);
        assertEquals("true", opcao());
    }

    @Test
    public void zipQueNaoConfereNaoMexeNoInteropVelho() throws Exception {
        File interop = new File(bepInExDir, "interop");
        escrever(new File(interop, "Velho.dll"), "velho");
        byte[] zip = pacote(arquivosDoInterop());
        publicar(zip, CODIGO, bepinex);
        zip[zip.length / 2] ^= 1;   // um bit trocado no caminho
        site.put("interop-7616-teste.zip", zip);
        assertFalse(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertEquals("velho", ler(new File(interop, "Velho.dll")));
        assertEquals("true", opcao());
    }

    @Test
    public void pacoteDeOutroBepInExERecusado() throws Exception {
        publicar(pacote(arquivosDoInterop()), CODIGO, "0".repeat(64));
        assertFalse(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertFalse(new File(bepInExDir, "interop").exists());
        assertEquals("true", opcao());
    }

    @Test
    public void marcaVelhaComOpcaoFalseVoltaParaTrue() throws Exception {
        escrever(new File(ctx.getNoBackupFilesDir(), InteropPronto.MARCA), (CODIGO - 1) + "|" + bepinex + "|x");
        Utilities.setBepInExOption(bepInExDir, InteropPronto.OPCAO, "false");
        assertFalse(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertEquals("true", opcao());
    }

    @Test
    public void bepInExNovoComOMesmoInteropNaoAbreOZipDeNovo() throws Exception {
        // (22/12) o app 40206 deixou o interop e a marca com o sha do BepInEx antigo; o 40207 traz outro BepInEx e o mesmo zip do interop
        publicar(pacote(arquivosDoInterop()), CODIGO, bepinex);
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        File marca = new File(ctx.getNoBackupFilesDir(), InteropPronto.MARCA);
        String nova = ler(marca);
        String zip = nova.split("\\|")[2];
        File hash = new File(bepInExDir, "interop/assembly-hash.txt");
        assertTrue(hash.setLastModified(500L));   // aberto antes da atualização do app
        assertTrue(new File(bepInExDir, "interop/Assembly-CSharp.dll").setLastModified(500L));
        escrever(marca, CODIGO + "|" + "a".repeat(64) + "|" + zip);
        site.remove("interop-7616-teste.zip");   // se tentasse abrir de novo, falharia
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertEquals("false", opcao());
        assertEquals(nova, ler(marca));
        assertEquals(500L, hash.lastModified());
        // a integridade continua valendo: um arquivo trocado depois é apagado como hoje
        escrever(new File(bepInExDir, "interop/Assembly-CSharp.dll"), "trocado");
        assertTrue(Integridade.conferirInterop(new File(bepInExDir, "interop"), new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt"), versaoDoJogo()));
    }

    @Test
    public void marcaDeOutroZipOuInteropFaltandoAbreDeNovo() throws Exception {
        assertFalse(InteropPronto.mesmoInterop(null, CODIGO, "b".repeat(64)));
        assertFalse(InteropPronto.mesmoInterop("lixo", CODIGO, "b".repeat(64)));
        assertFalse(InteropPronto.mesmoInterop((CODIGO - 1) + "|" + "a".repeat(64) + "|" + "b".repeat(64), CODIGO, "b".repeat(64)));
        assertFalse(InteropPronto.mesmoInterop(CODIGO + "|" + "a".repeat(64) + "|" + "c".repeat(64), CODIGO, "b".repeat(64)));
        assertTrue(InteropPronto.mesmoInterop(CODIGO + "|" + "a".repeat(64) + "|" + "b".repeat(64), CODIGO, "b".repeat(64)));
        publicar(pacote(arquivosDoInterop()), CODIGO, bepinex);
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        File marca = new File(ctx.getNoBackupFilesDir(), InteropPronto.MARCA);
        String zip = ler(marca).split("\\|")[2];
        escrever(marca, CODIGO + "|" + "a".repeat(64) + "|" + zip);
        assertTrue(new File(bepInExDir, "interop/Assembly-CSharp.dll").delete());
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        assertTrue(new File(bepInExDir, "interop/Assembly-CSharp.dll").isFile());

        // faltou um arquivo que não é dos obrigatórios, ou um mudou de conteúdo: a marca não basta, o zip é aberto de novo
        for (String estrago : new String[] { "falta", "trocado", "memoria" }) {
            escrever(marca, CODIGO + "|" + "a".repeat(64) + "|" + zip);
            assertTrue(new File(bepInExDir, "interop/assembly-hash.txt").setLastModified(500L));
            File g = new File(bepInExDir, "interop/__Generated.dll");
            String certo = ler(g);
            if (estrago.equals("falta")) assertTrue(g.delete());
            else if (estrago.equals("trocado")) escrever(g, "outro conteúdo");
            else assertTrue(new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt").delete());
            chamadas = 0;
            assertTrue(estrago, InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
            assertEquals(estrago, certo, ler(g));
            assertEquals(estrago, 3, chamadas);   // manifesto, assinatura e o zip
        }
    }

    // ---------------- o manifesto ----------------

    @Test
    public void oNomeProcuradoEOQueAFerramentaGrava() {
        // ferramentas/pacote-interop.js gravou "interop-7616-5af623fb.json" para o Among Us 2026.11.3 e o BepInEx deste APK
        assertEquals("interop-7616-5af623fb.json",
                InteropPronto.nomeDoManifesto(7616, "5af623fb4bfcda4e1e80b382cfac405f7d787578c08a47777a8a212d10ff8574"));
        assertEquals("5af623fb4bfcda4e1e80b382cfac405f7d787578c08a47777a8a212d10ff8574", bepinex);
    }

    @Test
    public void manifestoComOutraChaveERecusado() throws Exception {
        byte[] json = manifesto(new byte[10], CODIGO, bepinex).toString().getBytes(StandardCharsets.UTF_8);
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        byte[] sig = assinar(json, g.generateKeyPair());
        recusado(json, sig, CODIGO);
    }

    @Test
    public void manifestoDeOutraVersaoOuComNomeRuimERecusado() throws Exception {
        recusado(manifesto(new byte[10], CODIGO + 1, bepinex), CODIGO);
        recusado(manifesto(new byte[10], CODIGO, bepinex).put("arquivo", "../interop.zip"), CODIGO);
        recusado(manifesto(new byte[10], CODIGO, bepinex).put("abi", "armeabi-v7a"), CODIGO);
        recusado(manifesto(new byte[10], CODIGO, bepinex).put("jogo", "outro.jogo"), CODIGO);
        recusado(manifesto(new byte[10], CODIGO, bepinex).put("tamanho", 65L * 1024 * 1024), CODIGO);
        recusado(manifesto(new byte[10], CODIGO, bepinex).put("sha256", "XYZ"), CODIGO);
    }

    @Test
    public void manifestoBomPassa() throws Exception {
        byte[] json = manifesto(new byte[10], CODIGO, bepinex).toString().getBytes(StandardCharsets.UTF_8);
        InteropPronto.Manifesto m = InteropPronto.conferir(json, Base64.encode(assinar(json, chaves), Base64.NO_WRAP), JOGO, CODIGO, bepinex);
        assertNotNull(m);
        assertEquals("interop-7616-teste.zip", m.arquivo);
    }

    // ---------------- o zip ----------------

    @Test
    public void zipComCaminhoParaForaERecusadoSemEscreverFora() throws Exception {
        Map<String, byte[]> arquivos = arquivosDoInterop();
        arquivos.put("../fora.dll", new byte[] { 1 });
        File zip = gravar(pacote(arquivos));
        File destino = new File(pasta.getRoot(), "dentro/interop.novo");
        try {
            InteropPronto.extrair(zip, destino, manifestoDe(arquivos));
            fail("devia recusar");
        } catch (InteropPronto.Recusado esperado) {
            assertFalse(new File(pasta.getRoot(), "dentro/fora.dll").exists());
        }
    }

    @Test
    public void zipSemOHashERecusado() throws Exception {
        Map<String, byte[]> arquivos = arquivosDoInterop();
        arquivos.remove("assembly-hash.txt");
        try {
            InteropPronto.extrair(gravar(pacote(arquivos)), new File(pasta.getRoot(), "x"), manifestoDe(arquivos));
            fail("devia recusar");
        } catch (InteropPronto.Recusado esperado) {
            // ok
        }
    }

    @Test
    public void zipMaiorQueOManifestoERecusado() throws Exception {
        Map<String, byte[]> arquivos = arquivosDoInterop();
        InteropPronto.Manifesto menor = new InteropPronto.Manifesto(CODIGO, bepinex, "a.zip", "0".repeat(64), 1, arquivos.size(), 5);
        try {
            InteropPronto.extrair(gravar(pacote(arquivos)), new File(pasta.getRoot(), "y"), menor);
            fail("devia recusar");
        } catch (InteropPronto.Recusado esperado) {
            // ok
        }
    }

    // ---------------- ajudantes ----------------

    private void instalarJogo(long codigo, long atualizado) {
        PackageInfo pi = new PackageInfo();
        pi.packageName = JOGO;
        pi.versionName = "2026.11.3";
        pi.setLongVersionCode(codigo);
        pi.lastUpdateTime = atualizado;
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = JOGO;
        ai.sourceDir = "/nao/existe.apk";
        pi.applicationInfo = ai;
        ((ShadowPackageManager) Shadow.extract(ctx.getPackageManager())).installPackage(pi);
    }

    private String versaoDoJogo() throws Exception {
        PackageInfo info = ctx.getPackageManager().getPackageInfo(JOGO, 0);
        return info.getLongVersionCode() + "|" + info.lastUpdateTime;
    }

    private static Map<String, byte[]> arquivosDoInterop() {
        Map<String, byte[]> m = new HashMap<>();
        m.put("assembly-hash.txt", "abc123".getBytes(StandardCharsets.UTF_8));
        m.put(UnityBaseLibraries.CORE, "core".getBytes(StandardCharsets.UTF_8));
        m.put("Assembly-CSharp.dll", "jogo".getBytes(StandardCharsets.UTF_8));
        m.put("__Generated.dll", "gerado".getBytes(StandardCharsets.UTF_8));
        m.put("MethodAddressToToken.db", new byte[] { 0, 1, 2, 3 });
        return m;
    }

    private static byte[] pacote(Map<String, byte[]> arquivos) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            for (Map.Entry<String, byte[]> e : arquivos.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        return b.toByteArray();
    }

    private InteropPronto.Manifesto manifestoDe(Map<String, byte[]> arquivos) {
        long total = 0;
        for (byte[] b : arquivos.values()) total += b.length;
        return new InteropPronto.Manifesto(CODIGO, bepinex, "interop-7616-teste.zip", "0".repeat(64), 100, arquivos.size(), total);
    }

    private JSONObject manifesto(byte[] zip, long codigo, String bep) throws Exception {
        long descompactado = 0;
        int quantos = 0;
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
            ZipEntry e;
            byte[] b = new byte[8192];
            while ((e = z.getNextEntry()) != null) {
                quantos++;
                int n;
                while ((n = z.read(b)) != -1) descompactado += n;
            }
        } catch (IOException ignorado) {
            // o manifesto de um zip qualquer, só para os testes do próprio manifesto
        }
        return new JSONObject().put("formato", 1).put("jogo", JOGO).put("codigoDoJogo", codigo).put("versaoDoJogo", "2026.11.3")
                .put("abi", "arm64-v8a").put("bepinex", bep).put("arquivo", "interop-7616-teste.zip")
                .put("sha256", InteropPronto.sha256(new java.io.ByteArrayInputStream(zip))).put("tamanho", (long) zip.length)
                .put("arquivos", Math.max(quantos, 1)).put("descompactado", Math.max(descompactado, 1));
    }

    /** Publica com o nome que o app procura (o BepInEx do app no nome; bep = o que vai DENTRO do manifesto). */
    private void publicar(byte[] zip, long codigo, String bep) throws Exception {
        byte[] json = manifesto(zip, codigo, bep).toString().getBytes(StandardCharsets.UTF_8);
        String nome = InteropPronto.nomeDoManifesto(codigo, bepinex);
        site.put(nome, json);
        site.put(nome + ".sig", Base64.encode(assinar(json, chaves), Base64.NO_WRAP));
        site.put("interop-7616-teste.zip", zip);
    }

    private void recusado(JSONObject manifesto, long codigo) throws Exception {
        byte[] json = manifesto.toString().getBytes(StandardCharsets.UTF_8);
        recusado(json, assinar(json, chaves), codigo);
    }

    private void recusado(byte[] json, byte[] sig, long codigo) throws Exception {
        try {
            InteropPronto.conferir(json, Base64.encode(sig, Base64.NO_WRAP), JOGO, codigo, bepinex);
            fail("devia recusar");
        } catch (InteropPronto.Recusado esperado) {
            // ok
        }
    }

    private static byte[] assinar(byte[] dados, KeyPair par) throws Exception {
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(par.getPrivate());
        s.update(dados);
        return s.sign();
    }

    private File gravar(byte[] zip) throws IOException {
        File f = pasta.newFile();
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(zip);
        }
        return f;
    }

    private String opcao() throws IOException {
        for (String linha : ler(new File(bepInExDir, "config/BepInEx.cfg")).split("\n")) {
            if (linha.startsWith(InteropPronto.OPCAO)) return linha.substring(linha.indexOf('=') + 1).trim();
        }
        return null;
    }

    private static void escrever(File f, String texto) throws IOException {
        escrever(f, texto.getBytes(StandardCharsets.UTF_8));
    }

    private static void escrever(File f, byte[] dados) throws IOException {
        File pai = f.getParentFile();
        if (pai != null) //noinspection ResultOfMethodCallIgnored
            pai.mkdirs();
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(dados);
        }
    }

    private static String ler(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) != -1) out.write(b, 0, n);
            return out.toString("UTF-8");
        }
    }
}
