package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import dev.allofus.fusioncore.proto.TombstoneProtos;

/** (06/12) A queda dos jogadores de 3,6 GB: "Aborting process." com libcoreclr, e o e-mail cortado pelos mapas de memória. */
public class ResumoDaQuedaTest {
    @Rule public TemporaryFolder pasta = new TemporaryFolder();

    @Test
    public void tombstone_mostraAbortPilhaLibsELogSemMapas() {
        TombstoneProtos.Tombstone.Builder t = TombstoneProtos.Tombstone.newBuilder()
                .setTid(77)
                .setAbortMessage("Aborting process.")
                .setSignalInfo(TombstoneProtos.Signal.newBuilder().setNumber(6).setName("SIGABRT").build());
        TombstoneProtos.Thread.Builder th = TombstoneProtos.Thread.newBuilder().setId(77).setName("UnityMain");
        th.addCurrentBacktrace(TombstoneProtos.BacktraceFrame.newBuilder().setRelPc(0x5e3a0).setFileName("/apex/com.android.runtime/lib64/bionic/libc.so")
                .setFunctionName("abort").setFunctionOffset(164).setBuildId("aaa111"));
        th.addCurrentBacktrace(TombstoneProtos.BacktraceFrame.newBuilder().setRelPc(0x41c2f0).setFileName("/data/user/0/x/files/dotnet/libcoreclr.so")
                .setFunctionName("PROCAbort").setFunctionOffset(40).setBuildId("bbb222"));
        t.putThreads(77, th.build());
        t.putThreads(78, TombstoneProtos.Thread.newBuilder().setId(78).setName("outra thread").build());
        for (int i = 0; i < 3000; i++) {
            t.addMemoryMappings(TombstoneProtos.MemoryMapping.newBuilder().setMappingName("/dev/ashmem/lixo" + i).setBuildId(""));
        }
        t.addMemoryMappings(TombstoneProtos.MemoryMapping.newBuilder().setMappingName("/data/app/x/lib/arm64/libil2cpp.so").setBuildId("ccc333"));
        TombstoneProtos.LogBuffer.Builder log = TombstoneProtos.LogBuffer.newBuilder().setName("main");
        log.addLogs(TombstoneProtos.LogMessage.newBuilder().setTag("Fusion.NET").setMessage("[Info   :BepInEx] Loading [CriCri Replay 1.9.0]"));
        log.addLogs(TombstoneProtos.LogMessage.newBuilder().setTag("Fusion.NET").setMessage("[Info   :Chat] Fulano: oi gente"));
        log.addLogs(TombstoneProtos.LogMessage.newBuilder().setTag("DOTNET").setMessage("Unhandled exception. System.OutOfMemoryException"));
        t.addLogBuffers(log);

        String r = ResumoDaQueda.doTombstone(t.build());
        assertTrue(r, r.contains("Abort: Aborting process."));
        assertTrue(r, r.contains("SIGABRT"));
        assertTrue(r, r.contains("libcoreclr.so (PROCAbort+40)"));
        assertTrue(r, r.contains("libcoreclr.so bbb222"));
        assertTrue("a lib do jogo vem dos mapas, mesmo fora da pilha", r.contains("libil2cpp.so ccc333"));
        assertTrue(r, r.contains("System.OutOfMemoryException"));
        assertFalse("o chat não entra", r.contains("oi gente"));
        assertFalse("os mapas não entram", r.contains("ashmem"));
        assertFalse("só a thread que caiu", r.contains("outra thread"));
        assertTrue("curto: " + r.length(), r.length() < 2000);
    }

    @Test
    public void relatorioAntigo_perdeOsMapasEFicaOResto() {
        String antigo = "FusionCore Exit Log:\nreason=5 (CRASH_NATIVE)\nabort_message: \"Aborting process.\"\n"
                + "memory_mappings {\n  begin_address: 1\n  mapping_name: \"/dev/ashmem\"\n}\n"
                + "memory_mappings {\n  begin_address: 2\n}\n"
                + "open_fds {\n  fd: 3\n  path: \"/data/x\"\n}\n"
                + "log_buffers {\n  name: \"main\"\n}\n";
        String r = ResumoDaQueda.semMapas(antigo);
        assertTrue(r, r.contains("Aborting process."));
        assertTrue(r, r.contains("log_buffers {"));
        assertFalse(r, r.contains("ashmem"));
        assertFalse(r, r.contains("/data/x"));
        assertTrue(r, r.contains("linhas de mapa de memória"));
    }

    @Test
    public void tombstoneEmTexto_cortaOMapaAteALinhaEmBranco() {
        String texto = "Abort message: 'Aborting process.'\nbacktrace:\n  #00 pc 1 libc.so (abort)\n\nmemory map (3 entries):\n"
                + "  0000-1000 r-- /system/lib64/a.so\n  1000-2000 r-x /system/lib64/b.so\n\n--- --- ---\nfim\n";
        String r = ResumoDaQueda.semMapas(texto);
        assertTrue(r, r.contains("#00 pc 1 libc.so (abort)"));
        assertTrue(r, r.contains("fim"));
        assertFalse(r, r.contains("/system/lib64/a.so"));
    }

    @Test
    public void logDoBepInEx_ultimasLinhasSemDadoPessoal() throws Exception {
        File log = pasta.newFile("LogOutput.log");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 200; i++) sb.append("[Info   :BepInEx] linha ").append(i).append('\n');
        sb.append("[Message:CriCri] nick: Fulano\n");
        sb.append("[Error  :Il2CppInteropGen] System.OutOfMemoryException: Array dimensions exceeded supported range.\n");
        Files.write(log.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        List<String> fim = ResumoDaQueda.ultimasDoArquivo(log, 50);
        assertEquals(50, fim.size());
        assertTrue(fim.get(49), fim.get(49).contains("OutOfMemoryException"));
        for (String l : fim) assertFalse(l, l.contains("Fulano"));
        assertTrue(ResumoDaQueda.ultimasDoArquivo(new File(pasta.getRoot(), "nao-existe.log"), 50).isEmpty());
    }
}
