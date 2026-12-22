package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * (05/12) Among Us 2026.12.1: the game's own libunity lost the internal call BepInEx asks for when it starts, and a build that used it
 * opened the game with no mod and no message. These tests check the question the app now asks before opening: can BepInEx start on it?
 */
public class LibUnityDoJogoTest {
    @Rule
    public TemporaryFolder pasta = new TemporaryFolder();

    private File arquivo(String nome, int antes, String texto, int depois) throws IOException {
        File f = pasta.newFile(nome);
        try (FileOutputStream out = new FileOutputStream(f)) {
            byte[] lixo = new byte[antes];
            for (int i = 0; i < lixo.length; i++) lixo[i] = (byte) ('U' + (i % 3));   // has "U" in it: a false start must not lose the real one
            out.write(lixo);
            out.write(texto.getBytes(StandardCharsets.US_ASCII));
            out.write(new byte[depois]);
        }
        return f;
    }

    @Test
    public void comAChamadaOBepInExLiga() throws IOException {
        assertTrue(LibUnityDownloader.jogoAbreModsSemTroca(arquivo("a.so", 1000, LibUnityDownloader.ICALL_DO_BEPINEX, 1000)));
    }

    @Test
    public void semAChamadaNaoLiga() throws IOException {
        // what 2026.12.1 has: other calls of the same class, not this one
        assertFalse(LibUnityDownloader.jogoAbreModsSemTroca(
                arquivo("b.so", 300000, "UnityEngine.Application::get_unityVersion\0UnityEngine.Application::SetLogCallback", 300000)));
    }

    @Test
    public void achaONomePartidoEntreDoisBlocos() throws IOException {
        int bloco = 256 * 1024;
        for (int recuo = 1; recuo < LibUnityDownloader.ICALL_DO_BEPINEX.length(); recuo += 7) {
            File f = arquivo("c" + recuo + ".so", bloco - recuo, LibUnityDownloader.ICALL_DO_BEPINEX, 5000);
            assertTrue("recuo " + recuo, LibUnityDownloader.jogoAbreModsSemTroca(f));
        }
        // and across the second boundary too (the carried bytes shift where the blocks end)
        assertTrue(LibUnityDownloader.jogoAbreModsSemTroca(arquivo("d.so", 2 * bloco - 60, LibUnityDownloader.ICALL_DO_BEPINEX, 10)));
        assertTrue(LibUnityDownloader.jogoAbreModsSemTroca(arquivo("e.so", 3 * bloco + 17, LibUnityDownloader.ICALL_DO_BEPINEX, 0)));
    }

    @Test
    public void naDuvidaNaoSegura() {
        assertTrue(LibUnityDownloader.jogoAbreModsSemTroca(null));
        assertTrue(LibUnityDownloader.jogoAbreModsSemTroca(new File(pasta.getRoot(), "nao-existe.so")));
    }

    @Test
    public void sabeQualUnityTemPecaFixa() {
        assertTrue(LibUnityDownloader.temFixo("2022.3.62f3", "arm64"));
        assertTrue(LibUnityDownloader.temFixo("2022.3.62f3", "/data/app/x/lib/arm64"));
        assertFalse(LibUnityDownloader.temFixo("6000.0.1f1", "arm64"));
        assertFalse(LibUnityDownloader.temFixo(null, "arm64"));
        assertFalse(LibUnityDownloader.temFixo("2022.3.62f3", "mips"));
    }

    /** (21/12) the answer is remembered for THIS file only: another size or date is searched again. */
    @Test
    public void aRespostaFicaGuardada_eOArquivoNovoEProcuradoDeNovo() throws Exception {
        File sem = arquivo("guardada.so", 3000, "UnityEngine.Application::get_unityVersion", 100), onde = sem.getParentFile(), lembrado = new File(onde, "libunity.do-jogo.txt");
        long tamanho = sem.length();
        assertFalse(LibUnityDownloader.jogoAbreModsSemTroca(sem, onde));
        assertTrue(lembrado.isFile());
        long data = sem.lastModified();
        File com = arquivo("outra.so", (int) tamanho - LibUnityDownloader.ICALL_DO_BEPINEX.length(), LibUnityDownloader.ICALL_DO_BEPINEX, 0);
        assertTrue(sem.delete() && com.renameTo(sem));
        com = sem;
        assertTrue(com.setLastModified(data));
        assertFalse("mesmo tamanho e data: vale a resposta guardada", LibUnityDownloader.jogoAbreModsSemTroca(com, onde));
        assertTrue(com.setLastModified(data + 60_000));
        assertTrue("o jogo atualizou: procura de novo", LibUnityDownloader.jogoAbreModsSemTroca(com, onde));
        assertTrue("e guarda a nova", LibUnityDownloader.jogoAbreModsSemTroca(com, onde));
        assertTrue("sem arquivo nunca trava", LibUnityDownloader.jogoAbreModsSemTroca(new File(onde, "nao-existe.so"), onde));
    }
}
