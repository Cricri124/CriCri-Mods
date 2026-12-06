package dev.allofus.fusioncore.tools;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

/** (06/12/2026, Play Store) As peças da Unity de dentro do app vão para os mesmos lugares do download, uma vez por versão do app. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class PecasDaUnityEmbutidasTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private final Map<String, byte[]> assets = new HashMap<>();
    private int aberturas;

    private PecasDaUnityEmbutidas.Fonte fonte() {
        return caminho -> {
            byte[] b = assets.get(caminho);
            if (b == null) return null;
            aberturas++;
            return new ByteArrayInputStream(b);
        };
    }

    @Test
    public void semArquivosNoAppNadaMuda() throws Exception {
        File destino = tmp.newFolder("cache");
        assertFalse(PecasDaUnityEmbutidas.libunity(fonte(), "1|1", destino, "2022.3.62f3", "arm64-v8a"));
        assertFalse(PecasDaUnityEmbutidas.bibliotecasBase(fonte(), "1|1", tmp.newFolder("BepInEx"), "2022.3.62f3"));
        assertEquals(0, destino.list().length);
    }

    @Test
    public void libunityVaiParaOLugarDoDownloadEUmaVezPorVersaoDoApp() throws Exception {
        assets.put("pecas-da-unity/2022.3.62f3/arm64-v8a/libunity.so", "ELF libunity".getBytes(StandardCharsets.UTF_8));
        assets.put("pecas-da-unity/2022.3.62f3/arm64-v8a/libunity.sym.so", "ELF simbolos".getBytes(StandardCharsets.UTF_8));
        File destino = tmp.newFolder("cache");
        assertTrue(PecasDaUnityEmbutidas.libunity(fonte(), "40000|10", destino, "2022.3.62f3", "arm64-v8a"));
        assertEquals("ELF libunity", new String(Files.readAllBytes(new File(destino, "libunity.so").toPath()), StandardCharsets.UTF_8));
        assertEquals("ELF simbolos", new String(Files.readAllBytes(new File(destino, "libunity.sym.so").toPath()), StandardCharsets.UTF_8));
        assertEquals(2, aberturas);
        // segunda abertura, mesma versão do app: não copia de novo
        assertTrue(PecasDaUnityEmbutidas.libunity(fonte(), "40000|10", destino, "2022.3.62f3", "arm64-v8a"));
        assertEquals(2, aberturas);
        // app atualizado: copia de novo
        assertTrue(PecasDaUnityEmbutidas.libunity(fonte(), "40100|20", destino, "2022.3.62f3", "arm64-v8a"));
        assertEquals(4, aberturas);
        // outra versão da Unity (jogo atualizado) sem peça no app: false (o Bootstrap cai na libunity do jogo)
        assertFalse(PecasDaUnityEmbutidas.libunity(fonte(), "40100|20", destino, "2022.3.63f1", "arm64-v8a"));
    }

    @Test
    public void bibliotecasBaseVaoParaUnityLibsComAVersaoExata() throws Exception {
        assets.put("pecas-da-unity/2022.3.62/base-libraries.zip", new byte[] { 'P', 'K', 3, 4 });
        File bepinex = tmp.newFolder("BepInEx");
        assertTrue(PecasDaUnityEmbutidas.bibliotecasBase(fonte(), "1|1", bepinex, "2022.3.62f3"));
        assertEquals(4, new File(bepinex, "unity-libs/2022.3.62.zip").length());
        assertEquals("2022.3.62", PecasDaUnityEmbutidas.versaoExata("2022.3.62f3"));
        assertNull(PecasDaUnityEmbutidas.versaoExata("abc"));
    }

    @Test
    public void arquivoVazioNoAppNaoContaComoPeca() throws Exception {
        assets.put("pecas-da-unity/2022.3.62f3/arm64-v8a/libunity.so", new byte[0]);
        File destino = tmp.newFolder("cache");
        assertFalse(PecasDaUnityEmbutidas.libunity(fonte(), "1|1", destino, "2022.3.62f3", "arm64-v8a"));
        assertFalse(new File(destino, "libunity.so").exists());
    }
}
