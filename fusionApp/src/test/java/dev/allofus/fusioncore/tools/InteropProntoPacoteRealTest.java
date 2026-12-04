package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.util.Base64;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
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
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;

/**
 * (13/11) O pacote DE VERDADE, antes de assinar e subir: o código do app (InteropPronto) com os arquivos que vão para o site. Só roda com a
 * pasta do pacote em INTEROP_PACOTE (senão é pulado); com INTEROP_ORIGINAL = a pasta BepInEx/interop puxada do celular, confere cada arquivo
 * aberto contra ela. A assinatura é feita aqui com uma chave de teste (a do CriCri não sai da pasta dele): o que se prova é o resto, o
 * manifesto, o zip, a abertura e a opção do BepInEx.
 *
 *   set INTEROP_PACOTE=C:\Users\chris\Downloads\CriCri-Mods-interop-2026.11.3
 *   set INTEROP_ORIGINAL=<pasta do interop puxada do celular>
 *   gradlew :fusionApp:testDebugUnitTest --tests dev.allofus.fusioncore.tools.InteropProntoPacoteRealTest
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class InteropProntoPacoteRealTest {
    private static final String JOGO = "com.innersloth.spacemafia";

    @Rule public TemporaryFolder pasta = new TemporaryFolder();

    @After
    public void limpar() {
        ModsRemotos.chaveParaTeste = null;
    }

    @Test
    public void oPacoteDoSiteViraOInteropDoCelular() throws Exception {
        String caminho = System.getenv("INTEROP_PACOTE");
        assumeTrue("sem INTEROP_PACOTE: pulado", caminho != null && new File(caminho).isDirectory());
        File pacote = new File(caminho);
        Context ctx = ApplicationProvider.getApplicationContext();

        // o manifesto do pacote; o código do jogo vem do nome que a ferramenta gravou ("interop-7616-cde9352c.json")
        File[] jsons = pacote.listFiles((d, n) -> n.matches("interop-\\d+-[0-9a-f]{8}\\.json"));
        assertTrue(jsons != null && jsons.length == 1);
        long codigo = Long.parseLong(jsons[0].getName().split("-")[1]);
        String bepinex = InteropPronto.sha256(ctx.getAssets().open(InteropPronto.ZIP_DO_BEPINEX));
        assertEquals("o pacote foi feito para outro BepInEx", jsons[0].getName(), InteropPronto.nomeDoManifesto(codigo, bepinex));

        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair chaves = g.generateKeyPair();
        ModsRemotos.chaveParaTeste = Base64.encodeToString(chaves.getPublic().getEncoded(), Base64.NO_WRAP);
        byte[] json = Files.readAllBytes(jsons[0].toPath());
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(chaves.getPrivate());
        s.update(json);
        byte[] sig = Base64.encode(s.sign(), Base64.NO_WRAP);

        PackageInfo pi = new PackageInfo();
        pi.packageName = JOGO;
        pi.versionName = "2026.11.3";
        pi.setLongVersionCode(codigo);
        pi.lastUpdateTime = 1_000L;
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = JOGO;
        ai.sourceDir = "/nao/existe.apk";
        pi.applicationInfo = ai;
        ((ShadowPackageManager) Shadow.extract(ctx.getPackageManager())).installPackage(pi);
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getNoBackupFilesDir(), InteropPronto.MARCA).delete();
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt").delete();

        File bepInExDir = pasta.newFolder("BepInEx");
        File cfg = new File(bepInExDir, "config/BepInEx.cfg");
        //noinspection ResultOfMethodCallIgnored
        cfg.getParentFile().mkdirs();
        // o BepInEx.cfg de verdade, de dentro do zip do BepInEx do APK
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(ctx.getAssets().open(InteropPronto.ZIP_DO_BEPINEX))) {
            java.util.zip.ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (!"config/BepInEx.cfg".equals(e.getName())) continue;
                try (OutputStream out = new FileOutputStream(cfg)) {
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = z.read(b)) != -1) out.write(b, 0, n);
                }
            }
        }
        assertEquals("true", opcao(cfg));

        InteropPronto.Fonte fonte = new InteropPronto.Fonte() {
            @Override
            public byte[] ler(String nome, int limite) throws IOException {
                if (nome.equals(jsons[0].getName() + ".sig")) return sig;
                File f = new File(pacote, nome);
                return f.isFile() ? Files.readAllBytes(f.toPath()) : null;
            }

            @Override
            public long baixar(String nome, File destino, long limite, InteropPronto.Andamento andamento) throws IOException {
                Files.copy(new File(pacote, nome).toPath(), destino.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                return destino.length();
            }
        };

        long inicio = System.currentTimeMillis();
        assertTrue("o app recusou o pacote", InteropPronto.preparar(ctx, bepInExDir, JOGO, fonte, null));
        long ms = System.currentTimeMillis() - inicio;
        File interop = new File(bepInExDir, "interop");
        File[] abertos = interop.listFiles();
        assertTrue(abertos != null);
        assertEquals("false", opcao(cfg));
        assertFalse("a integridade apagaria o interop", Integridade.conferirInterop(interop,
                new File(ctx.getNoBackupFilesDir(), "interop-conferido.txt"), codigo + "|" + 1_000L));

        String original = System.getenv("INTEROP_ORIGINAL");
        int iguais = 0;
        if (original != null && new File(original).isDirectory()) {
            File[] doCelular = new File(original).listFiles();
            assertTrue(doCelular != null);
            assertEquals("quantidade de arquivos", doCelular.length, abertos.length);
            for (File f : doCelular) {
                assertEquals("diferente: " + f.getName(), sha256(f), sha256(new File(interop, f.getName())));
                iguais++;
            }
        }
        System.out.println("PACOTE REAL OK: " + abertos.length + " arquivos abertos em " + ms + " ms; " + iguais
                + " conferidos byte a byte com o celular; UpdateInteropAssemblies = " + opcao(cfg));
    }

    private static String opcao(File cfg) throws IOException {
        for (String linha : new String(Files.readAllBytes(cfg.toPath()), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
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
