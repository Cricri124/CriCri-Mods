package dev.allofus.fusioncore.tools;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.allofus.fusioncore.proto.TombstoneProtos;

/**
 * CriCri Mods (06/12/2026, 3 relatórios de jogadores: "Aborting process." e milhares de linhas de memory_mappings, o e-mail chegava
 * cortado antes da parte que importa). O que vai no relatório de uma queda nativa: o sinal, a mensagem do abort, a causa, a pilha da
 * thread que caiu (biblioteca, função e build_id), as bibliotecas dessa pilha e as do jogo/.NET com o build_id, e as últimas linhas do
 * log do próprio processo (onde o .NET escreve a exceção antes do "Aborting process."). Fica de fora o resto: mapas de memória,
 * arquivos abertos, registradores, outras threads.
 *
 * Sem dado pessoal: linhas de log que falam de chat, nick, nome, código de sala ou e-mail não entram (o log do jogo pode ter o que a
 * pessoa digitou), e RelatorioDeErro.semSegredos ainda passa por cima de tudo.
 */
public final class ResumoDaQueda {
    static final int LINHAS_DE_LOG = 50;
    private static final int QUADROS = 40;
    private static final String[] LIBS_DO_JOGO = { "libcoreclr", "libil2cpp", "libunity", "libmain", "libfusion", "libSystem.Native",
            "libclrjit", "libhostfxr", "libhostpolicy", "libdobby" };
    private static final java.util.regex.Pattern PESSOAL = java.util.regex.Pattern.compile(
            "(?i)(chat|nick|name\\s*[=:]|nome|player ?name|friend ?code|c[oó]digo|room ?code|lobby ?code|e-?mail|@[a-z0-9-]+\\.)");

    private ResumoDaQueda() {}

    /** A queda nativa (tombstone do Android 12+) em poucas linhas. */
    public static String doTombstone(TombstoneProtos.Tombstone t) {
        StringBuilder sb = new StringBuilder();
        if (t.hasSignalInfo()) {
            TombstoneProtos.Signal s = t.getSignalInfo();
            sb.append("Sinal: ").append(s.getNumber()).append(' ').append(s.getName());
            if (!s.getCodeName().isEmpty()) sb.append(" (").append(s.getCodeName()).append(')');
            if (s.getHasFaultAddress()) sb.append(String.format(Locale.ROOT, " endereço 0x%x", s.getFaultAddress()));
            sb.append('\n');
        }
        if (!t.getAbortMessage().isEmpty()) sb.append("Abort: ").append(t.getAbortMessage()).append('\n');
        for (TombstoneProtos.Cause c : t.getCausesList()) {
            if (!c.getHumanReadable().isEmpty()) sb.append("Causa: ").append(c.getHumanReadable()).append('\n');
        }
        TombstoneProtos.Thread caiu = t.getThreadsMap().get(t.getTid());
        Map<String, String> libs = new LinkedHashMap<>();
        if (caiu != null) {
            sb.append("Thread que caiu: ").append(caiu.getName()).append('\n');
            int n = 0;
            for (TombstoneProtos.BacktraceFrame f : caiu.getCurrentBacktraceList()) {
                if (n++ >= QUADROS) { sb.append("  …\n"); break; }
                sb.append(String.format(Locale.ROOT, "  #%02d pc %08x  %s", n - 1, f.getRelPc(), nomeDoArquivo(f.getFileName())));
                if (!f.getFunctionName().isEmpty()) sb.append(" (").append(f.getFunctionName()).append('+').append(f.getFunctionOffset()).append(')');
                sb.append('\n');
                if (!f.getFileName().isEmpty() && !f.getBuildId().isEmpty()) libs.put(nomeDoArquivo(f.getFileName()), f.getBuildId());
            }
        }
        for (TombstoneProtos.MemoryMapping m : t.getMemoryMappingsList()) {
            String nome = nomeDoArquivo(m.getMappingName());
            if (m.getBuildId().isEmpty() || libs.containsKey(nome)) continue;
            for (String lib : LIBS_DO_JOGO) if (nome.startsWith(lib)) { libs.put(nome, m.getBuildId()); break; }
        }
        if (!libs.isEmpty()) {
            sb.append("Bibliotecas (build_id):\n");
            for (Map.Entry<String, String> e : libs.entrySet()) sb.append("  ").append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        }
        List<String> log = new ArrayList<>();
        for (TombstoneProtos.LogBuffer b : t.getLogBuffersList()) {
            for (TombstoneProtos.LogMessage m : b.getLogsList()) log.add(m.getTag() + ": " + m.getMessage());
        }
        List<String> fim = ultimas(log, LINHAS_DE_LOG);
        if (!fim.isEmpty()) {
            sb.append("Últimas linhas do log do jogo:\n");
            for (String l : fim) sb.append("  ").append(l).append('\n');
        }
        return sb.toString();
    }

    /**
     * Texto de queda já escrito (o tombstone em texto do Android 11, ou um relatório de uma versão antiga, que despejava a mensagem
     * inteira): tira os mapas de memória e os arquivos abertos, que eram milhares de linhas.
     */
    public static String semMapas(String texto) {
        if (texto == null) return "";
        StringBuilder sb = new StringBuilder();
        String[] linhas = texto.split("\n", -1);
        int profundidade = 0;   // dentro de um bloco "memory_mappings {" / "open_fds {" (formato da mensagem lite)
        boolean mapaDeTexto = false;   // "memory map (N entries):" do tombstone em texto, até a linha em branco
        int cortadas = 0;
        for (String l : linhas) {
            String t = l.trim();
            if (profundidade > 0) {
                profundidade += conta(t, '{') - conta(t, '}');
                cortadas++;
                continue;
            }
            if (t.startsWith("memory_mappings {") || t.startsWith("open_fds {")) {
                profundidade = conta(t, '{') - conta(t, '}');
                cortadas++;
                continue;
            }
            if (mapaDeTexto) {
                if (t.isEmpty()) mapaDeTexto = false; else { cortadas++; continue; }
            }
            if (t.startsWith("memory map (") || t.startsWith("open files:")) { mapaDeTexto = true; cortadas++; continue; }
            sb.append(l).append('\n');
        }
        if (cortadas > 0) sb.append("[").append(cortadas).append(" linhas de mapa de memória e arquivos abertos tiradas]\n");
        return sb.toString();
    }

    /** As últimas linhas de um log (o LogOutput.log do BepInEx), sem as que podem ter dado pessoal. */
    public static List<String> ultimasDoArquivo(File arquivo, int quantas) {
        if (arquivo == null || !arquivo.isFile()) return new ArrayList<>();
        try (RandomAccessFile f = new RandomAccessFile(arquivo, "r")) {
            long tamanho = f.length();
            int ler = (int) Math.min(tamanho, 64 * 1024);
            byte[] b = new byte[ler];
            f.seek(tamanho - ler);
            f.readFully(b);
            List<String> linhas = new ArrayList<>();
            for (String l : new String(b, StandardCharsets.UTF_8).split("\r?\n")) linhas.add(l);
            if (ler < tamanho && !linhas.isEmpty()) linhas.remove(0);   // a primeira pode ter vindo pela metade
            return ultimas(linhas, quantas);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    static List<String> ultimas(List<String> linhas, int quantas) {
        List<String> boas = new ArrayList<>();
        for (String l : linhas) {
            String t = l.trim();
            if (t.isEmpty() || PESSOAL.matcher(t).find()) continue;
            boas.add(t.length() > 300 ? t.substring(0, 300) + "…" : t);
        }
        return boas.size() <= quantas ? boas : new ArrayList<>(boas.subList(boas.size() - quantas, boas.size()));
    }

    private static String nomeDoArquivo(String caminho) {
        if (caminho == null) return "";
        int barra = caminho.lastIndexOf('/');
        return barra >= 0 ? caminho.substring(barra + 1) : caminho;
    }

    private static int conta(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }
}
