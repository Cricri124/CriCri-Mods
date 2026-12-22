package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowPackageManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

import dev.allofus.fusioncore.BuildConfig;
import dev.allofus.fusioncore.EsperaDoJogo;

/**
 * (06/12, Play Store) O interop do Among Us 2026.12.1 (7794) DENTRO do APK: a primeira abertura no Stable não gera nada no celular. E o
 * "reabre sozinho" de quando o jogo atualiza antes do app. Usa o pacote de verdade de assets/interop (src/interopEmbutido).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class InteropEmbutidoTest {
    private static final String JOGO = "com.innersloth.spacemafia";
    private static final long CODIGO = 7794;

    @Rule public TemporaryFolder pasta = new TemporaryFolder();

    private Context ctx;
    private File bepInExDir;
    private File cfg;

    @Before
    public void preparar() throws Exception {
        ctx = ApplicationProvider.getApplicationContext();
        bepInExDir = pasta.newFolder("BepInEx");
        cfg = new File(bepInExDir, "config/BepInEx.cfg");
        //noinspection ResultOfMethodCallIgnored
        cfg.getParentFile().mkdirs();
        Files.write(cfg.toPath(), "[IL2CPP]\nUpdateInteropAssemblies = true\n".getBytes());
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getNoBackupFilesDir(), InteropPronto.MARCA).delete();
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt").delete();
    }

    private static long semHash(File[] arquivos) {
        return java.util.Arrays.stream(arquivos).filter(f -> !f.getName().equals(InteropPronto.HASH)).count();
    }

    @Test
    public void oStableAbreOInteropDeDentroDoAppSemGerar() throws Exception {
        assumeTrue("só nos builds sem download", !BuildConfig.ALLOW_RUNTIME_DOWNLOADS);
        instalarJogo(CODIGO);
        assertTrue("o app não usou o interop de dentro dele", InteropPronto.preparar(ctx, bepInExDir, JOGO, null));
        File interop = new File(bepInExDir, "interop");
        File[] abertos = interop.listFiles();
        assertTrue(abertos != null);
        assertEquals(118, abertos.length);
        assertTrue(Integridade.interopTerminado(interop));
        assertEquals("false", opcao());
        assertFalse("a integridade apagaria o interop", Integridade.conferirInterop(interop,
                new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt"), CODIGO + "|1000"));

        // o que veio do celular (scratchpad da sessão), quando existe: byte a byte
        File original = new File(System.getProperty("java.io.tmpdir"), "claude/s/479016320406/scratchpad/interop-7794/interop");
        if (original.isDirectory()) {
            File[] doCelular = original.listFiles();
            assertTrue(doCelular != null);
            // (22/12) a marca do app (HASH) só existe do lado do app: a cópia do celular pode vir com ou sem ela; conta o resto
            assertEquals(semHash(doCelular), semHash(abertos));
            for (File f : doCelular) {
                if (f.getName().equals(InteropPronto.HASH)) continue;
                assertEquals("diferente: " + f.getName(), sha256(f), sha256(new File(interop, f.getName())));
            }
        }

        // a abertura seguinte não abre de novo
        long hora = new File(interop, InteropPronto.HASH).lastModified();
        assertTrue(InteropPronto.preparar(ctx, bepInExDir, JOGO, null));
        assertEquals(hora, new File(interop, InteropPronto.HASH).lastModified());
    }

    @Test
    public void jogoMaisNovoQueOAppGeraComoAntes() throws Exception {
        assumeTrue(!BuildConfig.ALLOW_RUNTIME_DOWNLOADS);
        instalarJogo(CODIGO + 1);
        assertFalse(InteropPronto.preparar(ctx, bepInExDir, JOGO, null));
        assertEquals("true", opcao());
        assertFalse(new File(bepInExDir, "interop").exists());
    }

    @Test
    public void oManifestoDeDentroDoAppNaoPrecisaDeAssinaturaMasConfereOResto() throws Exception {
        InteropPronto.DoApp doApp = new InteropPronto.DoApp(ctx);
        String bepinex = InteropPronto.sha256(ctx.getAssets().open(InteropPronto.ZIP_DO_BEPINEX));
        byte[] json = doApp.ler(InteropPronto.nomeDoManifesto(CODIGO, bepinex), InteropPronto.LIMITE_MANIFESTO);
        assumeTrue("este build não traz o interop", json != null);
        assertEquals(118, InteropPronto.campos(json, JOGO, CODIGO, bepinex).arquivos);
        try {
            InteropPronto.campos(json, JOGO, CODIGO + 1, bepinex);
            throw new AssertionError("aceitou outra versão do jogo");
        } catch (InteropPronto.Recusado esperado) {
            // certo
        }
        try {
            InteropPronto.campos(json, JOGO, CODIGO, "0".repeat(64));
            throw new AssertionError("aceitou outro BepInEx");
        } catch (InteropPronto.Recusado esperado) {
            // certo
        }
        assertEquals(null, doApp.ler(InteropPronto.nomeDoManifesto(CODIGO + 1, bepinex), InteropPronto.LIMITE_MANIFESTO));
    }

    // ---------------- reabrir depois de gerar ----------------

    @Test
    public void reabreSoQuandoGerouNestaAbertura() {
        long inicio = 1_000_000L, agora = 2_000_000L;
        assertTrue(Reabrir.deveReabrir(true, inicio + 60_000L, inicio, 0L, agora));
        assertFalse("interop pela metade", Reabrir.deveReabrir(false, inicio + 60_000L, inicio, 0L, agora));
        assertFalse("sem interop", Reabrir.deveReabrir(true, 0L, inicio, 0L, agora));
        assertFalse("interop de antes desta abertura", Reabrir.deveReabrir(true, inicio - 60_000L, inicio, 0L, agora));
        assertFalse("reabriu há pouco", Reabrir.deveReabrir(true, inicio + 60_000L, inicio, agora - 60_000L, agora));
        assertTrue("reabriu há mais de 15 min", Reabrir.deveReabrir(true, inicio + 60_000L, inicio, agora - Reabrir.INTERVALO_MS, agora));
    }

    @Test
    public void oFimDaGeracaoEAPassagemParaOChainloader() {
        assertFalse(EsperaDoJogo.terminouDeGerar("Running Preloader..."));
        assertFalse("abertura normal", EsperaDoJogo.terminouDeGerar("Running Chainloader..."));
        assertFalse(EsperaDoJogo.terminouDeGerar("Running Cpp2IL..."));
        assertFalse(EsperaDoJogo.terminouDeGerar("Generating IL2CPP Interop files..."));
        assertTrue(EsperaDoJogo.terminouDeGerar("Initialized Chainloader..."));
        assertFalse("uma vez só", EsperaDoJogo.terminouDeGerar("Running Chainloader..."));
    }

    private void instalarJogo(long codigo) {
        PackageInfo pi = new PackageInfo();
        pi.packageName = JOGO;
        pi.versionName = "2026.12.1";
        pi.setLongVersionCode(codigo);
        pi.lastUpdateTime = 1_000L;
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = JOGO;
        ai.sourceDir = "/nao/existe.apk";
        pi.applicationInfo = ai;
        ((ShadowPackageManager) Shadow.extract(ctx.getPackageManager())).installPackage(pi);
    }

    private String opcao() throws IOException {
        for (String linha : new String(Files.readAllBytes(cfg.toPath())).split("\n")) {
            if (linha.startsWith(InteropPronto.OPCAO)) return linha.substring(linha.indexOf('=') + 1).trim();
        }
        return null;
    }

    private static String sha256(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return InteropPronto.sha256(in);
        }
    }
}
