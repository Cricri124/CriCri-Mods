package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.Base64;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import dev.allofus.fusioncore.BuildConfig;

/**
 * CriCri Mods (13/11/2026): o interop pronto, baixado do site em vez de gerado no celular.
 *
 * Por quê: na primeira abertura (e depois de cada atualização do Among Us) o BepInEx gera o interop no próprio celular (Cpp2IL + gerador
 * do Il2CppInterop). Medido no Redmi 14C do CriCri, que tem o mesmo chip do Moto g24 (MT6769): o app chegou a 3,0–3,1 GB nessa abertura e a
 * 1,0–1,4 GB nas seguintes. Num celular de 4 GB o Android mata o app no meio ("o mod fecha ao carregar"), e como o BepInEx recomeça do zero,
 * a pessoa nunca passa daí. O "modo de pouca memória" do Fusion já estava ligado (exports.cpp) e não bastava.
 *
 * Como: o pacote é gerado uma vez no celular do CriCri e sobe para o site junto com um manifesto ASSINADO com a mesma chave do catálogo de
 * mods (ferramentas/pacote-interop.js). Antes de abrir o jogo, o app procura "interop-&lt;versionCode do jogo&gt;-&lt;BepInEx&gt;.json" no site; se a assinatura,
 * o jogo, o BepInEx (sha256 do BepInEx-arm64.zip deste APK) e o sha256 do zip conferem, ele põe os arquivos em BepInEx/interop e escreve
 * UpdateInteropAssemblies = false no BepInEx.cfg. O BepInEx não gera de novo mesmo que o hash dele dê diferente neste celular (o MD5 dele
 * depende da ordem em que o sistema de arquivos lista as unity-libs). Quando o jogo ou o BepInEx mudam, a marca deixa de valer, a opção
 * volta a true e o BepInEx gera como antes, até sair um pacote novo.
 *
 * Sem pacote no site, sem internet, ou qualquer coisa que não confira: nada muda (o BepInEx gera, como antes desta classe).
 *
 * (06/12, Play Store) O Stable não baixa código: o pacote da versão atual do jogo vem DENTRO do APK (assets/interop/, o mesmo par
 * manifesto + zip do site, montado com ferramentas/pacote-interop.js). Medido no emulador de 2,5 GB: gerar no celular foi a 2,18 GB e
 * deixou o jogo com 1,66 GB; com o interop pronto a abertura fica em ~800 MB. O APK já é assinado, então o manifesto de dentro dele não
 * leva assinatura; o resto (jogo, versão, BepInEx, sha256, tamanhos, nomes) é conferido igual. Se o jogo atualizar antes do app, não há
 * pacote para ele: o BepInEx gera e o Reabrir reabre o jogo logo depois, para ele não seguir com a memória da geração.
 */
public final class InteropPronto {
    private static final String TAG = "InteropPronto";
    static final String OPCAO = "UpdateInteropAssemblies";
    /** Na pasta interna sem backup: "&lt;versionCode do jogo&gt;|&lt;sha256 do BepInEx&gt;|&lt;sha256 do zip&gt;" do pacote posto aqui. */
    static final String MARCA = "interop-pronto.txt";
    static final String ZIP_DO_BEPINEX = "BepInEx-arm64.zip";
    static final String HASH = "assembly-hash.txt";
    static final String[] OBRIGATORIOS = { HASH, UnityBaseLibraries.CORE, "Assembly-CSharp.dll" };
    /** O gerador escreve "__Generated.dll": o primeiro caractere pode ser "_" (nunca "." nem barra). */
    static final Pattern NOME_SEGURO = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9._-]{0,95}");
    static final int LIMITE_MANIFESTO = 16 * 1024;
    static final long LIMITE_ZIP = 64L * 1024 * 1024;
    static final long LIMITE_DESCOMPACTADO = 160L * 1024 * 1024;
    static final int MAX_ARQUIVOS = 400;
    static final int TENTATIVAS = 3;
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 30000;

    /** Só para testes (como ModsRemotos.chaveParaTeste): nada no app escreve aqui. */
    static Fonte fonteParaTeste;

    private InteropPronto() {}

    /** A tela de espera: o download começou (com o tamanho) e andou. */
    public interface Andamento {
        void comecou(long total);
        void andou(long feito, long total);
    }

    /** De onde vêm os arquivos: o site; os testes dão uma pasta. */
    interface Fonte {
        /** O arquivo inteiro, ou null se o site respondeu que ele não existe (404). */
        byte[] ler(String nome, int limite) throws IOException;
        /** Grava em destino; devolve quantos bytes. */
        long baixar(String nome, File destino, long limite, Andamento andamento) throws IOException;
        /** Os arquivos vêm do próprio APK (já assinado): o manifesto não precisa de assinatura. */
        default boolean doApp() { return false; }
    }

    static final class Manifesto {
        final long codigo;
        final String bepinex, arquivo, sha256;
        final long tamanho, descompactado;
        final int arquivos;

        Manifesto(long codigo, String bepinex, String arquivo, String sha256, long tamanho, int arquivos, long descompactado) {
            this.codigo = codigo;
            this.bepinex = bepinex;
            this.arquivo = arquivo;
            this.sha256 = sha256;
            this.tamanho = tamanho;
            this.arquivos = arquivos;
            this.descompactado = descompactado;
        }
    }

    static final class Recusado extends Exception {
        Recusado(String motivo) { super(motivo); }
    }

    /**
     * Antes de abrir o jogo. Nunca lança: qualquer falha deixa o BepInEx como era (gera o interop sozinho).
     *
     * @return true quando um interop pronto está no lugar e o BepInEx não vai gerar
     */
    public static boolean preparar(Context context, File bepInExDir, String pacoteDoJogo, Andamento andamento) {
        if (!BuildConfig.ALLOW_RUNTIME_DOWNLOADS || !BuildConfig.MODS_URL.startsWith("https://")) {
            // a versão sem downloads (Play): só o pacote que veio dentro do APK; sem ele para este jogo, o gerado aqui
            return preparar(context, bepInExDir, pacoteDoJogo, fonteParaTeste != null ? fonteParaTeste : new DoApp(context), null);
        }
        return preparar(context, bepInExDir, pacoteDoJogo, fonteParaTeste != null ? fonteParaTeste : new Site(BuildConfig.MODS_URL), andamento);
    }

    static boolean preparar(Context context, File bepInExDir, String pacoteDoJogo, Fonte fonte, Andamento andamento) {
        File interop = new File(bepInExDir, "interop");
        File novo = new File(bepInExDir, "interop.novo");
        File marca = new File(context.getNoBackupFilesDir(), MARCA);
        File zip = new File(context.getCacheDir(), "interop-pronto.zip");
        try {
            PackageInfo jogo = context.getPackageManager().getPackageInfo(pacoteDoJogo, 0);
            long codigo = codigoDe(jogo);
            String bepinex = sha256(context.getAssets().open(ZIP_DO_BEPINEX));
            String chave = codigo + "|" + bepinex + "|";

            String guardada = lerTexto(marca);
            if (guardada != null && guardada.startsWith(chave) && completo(interop)) {
                opcao(bepInExDir, false);
                return true;
            }
            // daqui em diante o BepInEx decide pelo próprio hash, como sem o pacote
            opcao(bepInExDir, true);
            //noinspection ResultOfMethodCallIgnored
            marca.delete();

            // gerado aqui depois da última atualização do jogo e do app: já é o desta versão, não há o que baixar
            PackageInfo app = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (completo(interop) && new File(interop, HASH).lastModified() > Math.max(jogo.lastUpdateTime, app.lastUpdateTime)) return false;

            Manifesto m;
            try {
                m = buscar(fonte, pacoteDoJogo, codigo, bepinex);
            } catch (Recusado r) {
                Log.w(TAG, "Pacote do interop recusado: " + r.getMessage());
                return false;
            }
            if (m == null) {
                Log.i(TAG, "Sem interop pronto " + (fonte.doApp() ? "dentro do app" : "no site") + " para o jogo " + codigo + ": o BepInEx gera");
                return false;
            }

            if (mesmoInterop(guardada, codigo, m.sha256) && completo(interop) && Integridade.interopAprovado(context, interop, pacoteDoJogo)) {
                escreverTexto(marca, chave + m.sha256);
                opcao(bepInExDir, false);
                Log.i(TAG, "O BepInEx mudou e o interop do jogo " + codigo + " e o mesmo que ja esta aqui: nada a abrir de novo");
                return true;
            }

            if (andamento != null) andamento.comecou(m.tamanho);
            if (fonte.doApp()) Log.i(TAG, "Interop do jogo " + codigo + " de dentro do app: nada a gerar");
            long baixados = baixarComTentativas(fonte, m, zip, andamento);
            if (baixados != m.tamanho || !m.sha256.equals(sha256(new FileInputStream(zip)))) {
                Log.w(TAG, "O zip do interop nao confere (" + baixados + " bytes)");
                return false;
            }

            Integridade.apagar(novo);
            extrair(zip, novo, m);
            if (interop.exists() && !Integridade.apagar(interop)) {
                Log.w(TAG, "Nao consegui tirar o interop velho");
                return false;
            }
            if (!novo.renameTo(interop)) {
                Log.w(TAG, "Nao consegui por o interop no lugar");
                Integridade.apagar(interop);
                return false;
            }
            Integridade.lembrarInterop(context, interop, pacoteDoJogo);
            escreverTexto(marca, chave + m.sha256);
            opcao(bepInExDir, false);
            Log.i(TAG, "Interop pronto do jogo " + codigo + " no lugar (" + m.arquivos + " arquivos)");
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Interop pronto nao deu, o BepInEx gera: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            opcao(bepInExDir, true);
            //noinspection ResultOfMethodCallIgnored
            marca.delete();
            return false;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            zip.delete();
            if (novo.exists()) Integridade.apagar(novo);
        }
    }

    /**
     * O manifesto deste jogo e deste BepInEx no site, conferido; null se o site não tem. O nome leva os dois (arquivo publicado nunca muda
     * no site, e um app com outro BepInEx no mesmo jogo tem pacote próprio): "interop-7616-cde9352c.json".
     */
    static Manifesto buscar(Fonte fonte, String pacoteDoJogo, long codigo, String bepinex) throws IOException, Recusado {
        String nome = nomeDoManifesto(codigo, bepinex);
        byte[] json = fonte.ler(nome, LIMITE_MANIFESTO);
        if (json == null) return null;
        if (fonte.doApp()) return campos(json, pacoteDoJogo, codigo, bepinex);
        byte[] sig = fonte.ler(nome + ".sig", 1024);
        if (sig == null) throw new Recusado("manifesto sem assinatura");
        return conferir(json, sig, pacoteDoJogo, codigo, bepinex);
    }

    static String nomeDoManifesto(long codigo, String bepinex) {
        return "interop-" + codigo + "-" + bepinex.substring(0, 8) + ".json";
    }

    /** Puro (sem rede): assinatura com a chave do catálogo e cada campo. */
    static Manifesto conferir(byte[] json, byte[] assinaturaBase64, String pacoteDoJogo, long codigo, String bepinex) throws Recusado {
        if (json == null || json.length == 0 || json.length > LIMITE_MANIFESTO) throw new Recusado("manifesto vazio ou grande demais");
        byte[] assinatura;
        try {
            assinatura = Base64.decode(new String(assinaturaBase64, StandardCharsets.US_ASCII).trim(), Base64.DEFAULT);
        } catch (Exception e) {
            throw new Recusado("assinatura ilegivel");
        }
        if (!ModsRemotos.assinaturaValida(json, assinatura)) throw new Recusado("assinatura nao confere com a chave do app");
        return campos(json, pacoteDoJogo, codigo, bepinex);
    }

    /** Puro: cada campo do manifesto (assinado, do site, ou de dentro do APK). */
    static Manifesto campos(byte[] json, String pacoteDoJogo, long codigo, String bepinex) throws Recusado {
        if (json == null || json.length == 0 || json.length > LIMITE_MANIFESTO) throw new Recusado("manifesto vazio ou grande demais");
        try {
            JSONObject o = new JSONObject(new String(json, StandardCharsets.UTF_8));
            if (o.optInt("formato", 0) != 1) throw new Recusado("formato desconhecido");
            if (!pacoteDoJogo.equals(o.getString("jogo"))) throw new Recusado("outro jogo");
            if (o.getLong("codigoDoJogo") != codigo) throw new Recusado("outra versao do jogo");
            if (!"arm64-v8a".equals(o.getString("abi"))) throw new Recusado("outro processador");
            if (!bepinex.equals(o.getString("bepinex"))) throw new Recusado("feito com outro BepInEx");
            String arquivo = o.getString("arquivo"), sha = o.getString("sha256");
            if (!NOME_SEGURO.matcher(arquivo).matches() || !arquivo.endsWith(".zip")) throw new Recusado("nome do zip invalido");
            if (!sha.matches("[0-9a-f]{64}")) throw new Recusado("sha256 invalido");
            long tamanho = o.getLong("tamanho"), descompactado = o.getLong("descompactado");
            int arquivos = o.getInt("arquivos");
            if (tamanho <= 0 || tamanho > LIMITE_ZIP || descompactado <= 0 || descompactado > LIMITE_DESCOMPACTADO
                    || arquivos <= 0 || arquivos > MAX_ARQUIVOS) throw new Recusado("tamanhos fora do limite");
            return new Manifesto(codigo, bepinex, arquivo, sha, tamanho, arquivos, descompactado);
        } catch (Recusado r) {
            throw r;
        } catch (Exception e) {
            throw new Recusado("manifesto mal formado: " + e.getMessage());
        }
    }

    /**
     * Abre o zip em destino (uma pasta nova). Só arquivos soltos com nome seguro, sem repetir, dentro dos limites, e exatamente a
     * contagem e o tamanho do manifesto, com os obrigatórios. Nada fora de destino é tocado.
     */
    static void extrair(File zip, File destino, Manifesto m) throws IOException, Recusado {
        if (!destino.mkdirs() && !destino.isDirectory()) throw new IOException("sem " + destino);
        Set<String> vistos = new HashSet<>();
        long total = 0;
        byte[] buffer = new byte[64 * 1024];
        try (ZipFile arquivo = new ZipFile(zip)) {
            Enumeration<? extends ZipEntry> entradas = arquivo.entries();
            while (entradas.hasMoreElements()) {
                ZipEntry e = entradas.nextElement();
                String nome = e.getName();
                if (e.isDirectory() || !NOME_SEGURO.matcher(nome).matches()) throw new Recusado("nome invalido no zip: " + nome);
                if (!vistos.add(nome.toLowerCase(Locale.ROOT))) throw new Recusado("nome repetido no zip: " + nome);
                if (vistos.size() > MAX_ARQUIVOS) throw new Recusado("arquivos demais");
                try (InputStream in = arquivo.getInputStream(e); OutputStream out = new FileOutputStream(new File(destino, nome))) {
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        total += n;
                        if (total > m.descompactado || total > LIMITE_DESCOMPACTADO) throw new Recusado("maior que o manifesto");
                        out.write(buffer, 0, n);
                    }
                }
            }
        }
        if (vistos.size() != m.arquivos || total != m.descompactado) throw new Recusado("contagem ou tamanho diferente do manifesto");
        for (String o : OBRIGATORIOS) if (!new File(destino, o).isFile()) throw new Recusado("faltou " + o);
        // como o BepInEx deixa: o hash é o arquivo mais novo da pasta (ver Integridade.interopTerminado)
        File hash = new File(destino, HASH);
        String texto = lerTexto(hash);
        if (texto == null) throw new IOException("nao li " + HASH);
        escreverTexto(hash, texto);
    }

    /** Internet de celular cai no meio: até 3 tentativas. Num celular de pouca memória, sem o pacote o jogo não abre. */
    static long baixarComTentativas(Fonte fonte, Manifesto m, File zip, Andamento andamento) throws IOException {
        for (int vez = 1; ; vez++) {
            try {
                return fonte.baixar(m.arquivo, zip, Math.min(m.tamanho, LIMITE_ZIP), andamento);
            } catch (IOException e) {
                if (vez >= TENTATIVAS) throw e;
                Log.w(TAG, "Download do interop, tentativa " + vez + ": " + e.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
    }

    /**
     * (22/12) Uma atualização do app que só troca uma DLL do BepInEx (o conserto do MonoMod) muda o sha256 dele, mas o manifesto novo aponta
     * o MESMO zip do interop que a marca diz que está aqui. Abrir de novo pediria ~60 MB livres e, sem espaço, o celular geraria o interop
     * (2 a 3 GB de memória). A marca sozinha não basta: quem chama exige que TODO arquivo do interop confira agora com o que a
     * Integridade lembra (sha256 de cada um). Faltou ou mudou um arquivo = abre o zip, como antes.
     */
    static boolean mesmoInterop(String marca, long codigo, String sha256DoZip) {
        if (marca == null) return false;
        String[] p = marca.trim().split("\\|", -1);
        return p.length == 3 && p[0].equals(String.valueOf(codigo)) && p[1].matches("[0-9a-f]{64}") && p[2].equals(sha256DoZip);
    }

    /** O interop tem o que um BepInEx que terminou de gerar deixa (o hash é escrito por último). */
    static boolean completo(File interop) {
        for (String o : OBRIGATORIOS) if (!new File(interop, o).isFile()) return false;
        return true;
    }

    static void opcao(File bepInExDir, boolean gerar) {
        Utilities.setBepInExOption(bepInExDir, OPCAO, gerar ? "true" : "false");
    }

    @SuppressWarnings("deprecation")
    static long codigoDe(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    static String sha256(InputStream entrada) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IOException(e);
        }
        try (InputStream in = entrada) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format(Locale.ROOT, "%02x", b));
        return hex.toString();
    }

    private static String lerTexto(File f) {
        if (!f.isFile()) return null;
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[1024];
            int n;
            while ((n = in.read(b)) != -1) out.write(b, 0, n);
            return out.toString("UTF-8").trim();
        } catch (IOException e) {
            return null;
        }
    }

    private static void escreverTexto(File f, String texto) throws IOException {
        try (OutputStream out = new FileOutputStream(f, false)) {
            out.write(texto.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** (06/12) O pacote que veio dentro do APK: assets/interop/ (só existe nos builds sem download). */
    static final class DoApp implements Fonte {
        static final String PASTA = "interop/";
        private final android.content.res.AssetManager assets;

        DoApp(Context context) {
            this.assets = context.getAssets();
        }

        @Override
        public boolean doApp() { return true; }

        private InputStream abrir(String nome) throws IOException {
            if (!NOME_SEGURO.matcher(nome).matches()) throw new IOException("nome invalido: " + nome);
            return assets.open(PASTA + nome);
        }

        @Override
        public byte[] ler(String nome, int limite) throws IOException {
            InputStream entrada;
            try {
                entrada = abrir(nome);
            } catch (java.io.FileNotFoundException e) {
                return null;   // o APK não traz pacote para esta versão do jogo
            }
            try (InputStream in = entrada) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) != -1) {
                    if (out.size() + n > limite) throw new IOException(nome + " grande demais");
                    out.write(b, 0, n);
                }
                return out.toByteArray();
            }
        }

        @Override
        public long baixar(String nome, File destino, long limite, Andamento andamento) throws IOException {
            long feito = 0;
            try (InputStream in = abrir(nome); OutputStream out = new FileOutputStream(destino, false)) {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) != -1) {
                    feito += n;
                    if (feito > limite) throw new IOException(nome + " maior que o manifesto");
                    out.write(b, 0, n);
                }
            }
            return feito;
        }
    }

    /** O site do CRICRI BR (a mesma pasta /mods/ do catálogo). Só https. */
    static final class Site implements Fonte {
        private final String base;

        Site(String base) {
            this.base = base.endsWith("/") ? base : base + "/";
        }

        @Override
        public byte[] ler(String nome, int limite) throws IOException {
            HttpURLConnection c = abrir(nome);
            try {
                int codigo = c.getResponseCode();
                if (codigo == HttpURLConnection.HTTP_NOT_FOUND) return null;
                if (codigo != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + codigo + " em " + nome);
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) != -1) {
                        if (out.size() + n > limite) throw new IOException(nome + " grande demais");
                        out.write(b, 0, n);
                    }
                    return out.toByteArray();
                }
            } finally {
                c.disconnect();
            }
        }

        @Override
        public long baixar(String nome, File destino, long limite, Andamento andamento) throws IOException {
            HttpURLConnection c = abrir(nome);
            try {
                int codigo = c.getResponseCode();
                if (codigo != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + codigo + " em " + nome);
                long total = c.getContentLengthLong();
                if (total > limite) throw new IOException(nome + " grande demais");
                long feito = 0;
                long avisado = 0;
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(destino, false)) {
                    byte[] b = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(b)) != -1) {
                        feito += n;
                        if (feito > limite) throw new IOException(nome + " maior que o manifesto");
                        out.write(b, 0, n);
                        if (andamento != null && feito - avisado >= 256 * 1024) {
                            avisado = feito;
                            andamento.andou(feito, limite);
                        }
                    }
                }
                if (andamento != null) andamento.andou(feito, limite);
                return feito;
            } finally {
                c.disconnect();
            }
        }

        private HttpURLConnection abrir(String nome) throws IOException {
            if (!NOME_SEGURO.matcher(nome).matches()) throw new IOException("nome invalido: " + nome);
            HttpURLConnection c = (HttpURLConnection) new URL(base + nome).openConnection();
            c.setConnectTimeout(CONNECT_TIMEOUT_MS);
            c.setReadTimeout(READ_TIMEOUT_MS);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "CriCriMods/" + BuildConfig.VERSION_NAME);
            return c;
        }
    }
}
