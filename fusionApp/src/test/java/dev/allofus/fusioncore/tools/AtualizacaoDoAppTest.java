package dev.allofus.fusioncore.tools;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

import dev.allofus.fusioncore.BuildConfig;
import dev.allofus.fusioncore.R;

@RunWith(AndroidJUnit4.class)
@Config(sdk = 35)
public class AtualizacaoDoAppTest {
    private Context ctx;
    private SharedPreferences prefs;
    private static final byte[] APK = "apk de teste, sem instalar".getBytes(StandardCharsets.UTF_8);

    @Before public void preparar() {
        org.junit.Assume.assumeFalse("canal sem atualização pelo site (stable/Play)", dev.allofus.fusioncore.tools.ModsRemotos.CAMPO_APP.isEmpty());
        ctx = ApplicationProvider.getApplicationContext();
        prefs = AtualizacaoDoApp.prefs(ctx);
        prefs.edit().clear().commit();
        CatalogoDeTeste.limpar();
        AtualizacaoDoApp.apagarBaixados(ctx, null);
    }

    @After public void limpar() { CatalogoDeTeste.limpar(); }

    private JSONObject app() throws Exception {
        return new JSONObject().put("versionCode", BuildConfig.VERSION_CODE + 1).put("versao", "0.3.7")
                .put("url", "https://cricribr.com.br/mods/CriCri-Mods-0.3.7.apk")
                .put("sha256", ModsRemotos.sha256(APK)).put("tamanho", APK.length);
    }

    private ModsRemotos.Catalogo catalogo(JSONObject app) throws Exception {
        CatalogoDeTeste site = new CatalogoDeTeste();
        site.guardar(ctx, CatalogoDeTeste.catalogo(1).put(dev.allofus.fusioncore.tools.ModsRemotos.CAMPO_APP, app), null, null);
        return ModsRemotos.atual(ctx);
    }

    @Test public void ler_aceitaSomenteOfertaCompleta() throws Exception {
        AtualizacaoDoApp.Oferta o = AtualizacaoDoApp.ler(app().put("versao", " 0.3.7 ")
                .put("sha256", ModsRemotos.sha256(APK).toUpperCase(Locale.ROOT)));
        assertNotNull(o);
        assertEquals(BuildConfig.VERSION_CODE + 1, o.versionCode);
        assertEquals("0.3.7", o.versao);
        assertEquals(ModsRemotos.sha256(APK), o.sha256);
        assertEquals(APK.length, o.tamanho);
        assertNull(AtualizacaoDoApp.ler(null));
        assertNull(AtualizacaoDoApp.ler(new JSONObject()));
        for (String campo : new String[] {"versionCode", "versao", "url", "sha256", "tamanho"}) {
            JSONObject incompleto = app();
            incompleto.remove(campo);
            assertNull(campo, AtualizacaoDoApp.ler(incompleto));
        }
    }

    @Test public void ler_recusaValoresForaDosLimites() throws Exception {
        assertNull(AtualizacaoDoApp.ler(app().put("versionCode", 0)));
        assertNull(AtualizacaoDoApp.ler(app().put("versionCode", -1)));
        assertNull(AtualizacaoDoApp.ler(app().put("versionCode", 1.5)));
        assertNull(AtualizacaoDoApp.ler(app().put("versionCode", 4294967307L)));
        assertNull(AtualizacaoDoApp.ler(app().put("versionCode", "11")));
        assertNull(AtualizacaoDoApp.ler(app().put("versao", JSONObject.NULL)));
        assertNull(AtualizacaoDoApp.ler(app().put("versao", 37)));
        assertNull(AtualizacaoDoApp.ler(app().put("versao", " ")));
        assertNull(AtualizacaoDoApp.ler(app().put("versao", "123456789012345678901")));
        assertNull(AtualizacaoDoApp.ler(app().put("sha256", "x".repeat(64))));
        assertNull(AtualizacaoDoApp.ler(app().put("sha256", "a".repeat(63))));
        assertNull(AtualizacaoDoApp.ler(app().put("tamanho", 0)));
        assertNull(AtualizacaoDoApp.ler(app().put("tamanho", -1)));
        assertNull(AtualizacaoDoApp.ler(app().put("tamanho", 1.5)));
        assertNull(AtualizacaoDoApp.ler(app().put("tamanho", "1234")));
        assertNull(AtualizacaoDoApp.ler(app().put("tamanho", AtualizacaoDoApp.LIMITE_APK + 1)));
        assertNotNull(AtualizacaoDoApp.ler(app().put("tamanho", AtualizacaoDoApp.LIMITE_APK)));
    }

    @Test public void urlPermitida_soHttpsDoSiteSemDesvios() {
        assertTrue(AtualizacaoDoApp.urlPermitida("https://cricribr.com.br/mods/CriCri-Mods-0.3.7.apk"));
        assertTrue(AtualizacaoDoApp.urlPermitida("https://cricribr.com.br:443/app.apk"));
        String[] recusadas = {null, "", "http://cricribr.com.br/app.apk", "file:///app.apk",
                "https://outro.site/app.apk", "https://cricribr.com.br.outro.site/app.apk",
                "https://usuario@cricribr.com.br/app.apk", "https://cricribr.com.br:444/app.apk",
                "https://cricribr.com.br/app.apk?x=1", "https://cricribr.com.br/app.apk#parte",
                "https://cricribr.com.br/mods/../app.apk", "https://cricribr.com.br/app.zip",
                "https://cricribr.com.br/" + "a".repeat(300) + ".apk", "https://cricribr.com.br/a b.apk"};
        for (String url : recusadas) assertFalse(String.valueOf(url), AtualizacaoDoApp.urlPermitida(url));
        assertNull(AtualizacaoDoApp.ler(new JSONObject()));
    }

    @Test public void escolher_soOfereceCodigoMaior_eIgnoraCatalogoSemApp() throws Exception {
        ModsRemotos.Catalogo c = catalogo(app());
        assertNotNull(c);
        int novo = BuildConfig.VERSION_CODE + 1;
        assertNotNull(AtualizacaoDoApp.escolher(c, novo - 1, prefs, 1000));
        assertNull(AtualizacaoDoApp.escolher(c, novo, prefs, 1000));
        assertNull(AtualizacaoDoApp.escolher(c, novo + 1, prefs, 1000));
        assertNull(AtualizacaoDoApp.escolher(null, 1, prefs, 1000));
        assertNull(AtualizacaoDoApp.escolher(catalogo(null), 1, prefs, 1000));
        assertNull(AtualizacaoDoApp.escolher(catalogo(app().put("tamanho", -1)), 1, prefs, 1000));
    }

    @Test public void adiada_dura24Horas_soParaAquelaVersao() throws Exception {
        int novo = BuildConfig.VERSION_CODE + 1;
        long agora = 123456;
        ModsRemotos.Catalogo c = catalogo(app());
        AtualizacaoDoApp.adiar(prefs, novo, agora);
        assertTrue(AtualizacaoDoApp.adiada(prefs, novo, agora));
        assertTrue(AtualizacaoDoApp.adiada(prefs, novo, agora + AtualizacaoDoApp.ADIAR_MS - 1));
        assertFalse(AtualizacaoDoApp.adiada(prefs, novo, agora + AtualizacaoDoApp.ADIAR_MS));
        assertFalse(AtualizacaoDoApp.adiada(prefs, novo + 1, agora));
        assertNull(AtualizacaoDoApp.escolher(c, novo - 1, prefs, agora));
        assertNotNull(AtualizacaoDoApp.escolher(c, novo - 1, prefs, agora + AtualizacaoDoApp.ADIAR_MS));
        assertNotNull(AtualizacaoDoApp.escolher(catalogo(app().put("versionCode", novo + 1)), novo - 1, prefs, agora));
    }

    @Test public void conferir_exigeTamanhoEHashExatos() throws Exception {
        AtualizacaoDoApp.Oferta o = AtualizacaoDoApp.ler(app());
        File arquivo = new File(ctx.getCacheDir(), "conferir.apk");
        Files.write(arquivo.toPath(), APK);
        AtualizacaoDoApp.conferir(arquivo, o);
        byte[] adulterado = APK.clone();
        adulterado[0] ^= 1;
        Files.write(arquivo.toPath(), adulterado);
        recusarArquivo(arquivo, o);
        Files.write(arquivo.toPath(), new byte[APK.length - 1]);
        recusarArquivo(arquivo, o);
        Files.write(arquivo.toPath(), new byte[APK.length + 1]);
        recusarArquivo(arquivo, o);
        assertTrue(arquivo.delete());
        recusarArquivo(arquivo, o);
    }

    private static void recusarArquivo(File arquivo, AtualizacaoDoApp.Oferta o) throws Exception {
        try { AtualizacaoDoApp.conferir(arquivo, o); fail("aceitou arquivo diferente do catálogo"); }
        catch (AtualizacaoDoApp.Falha f) { assertEquals(R.string.atualizacao_erro_hash, f.mensagem); }
    }

    @Test public void copiar_recusaByteExtraMesmoDepoisDeUmBlocoCompleto() throws Exception {
        AtualizacaoDoApp.Oferta o = AtualizacaoDoApp.ler(app().put("tamanho", 64 * 1024));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            AtualizacaoDoApp.copiar(new ByteArrayInputStream(new byte[64 * 1024 + 1]), out, o, null);
            fail("descartou o byte extra e aceitou o prefixo do download");
        } catch (AtualizacaoDoApp.Falha f) { assertEquals(R.string.atualizacao_erro_hash, f.mensagem); }
        assertEquals(64 * 1024, out.size());
    }

    @Test public void copiar_informaProgresso_eBaixarReaproveitaArquivoConferidoSemRede() throws Exception {
        AtualizacaoDoApp.Oferta o = AtualizacaoDoApp.ler(app());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        long[] progresso = {0};
        AtualizacaoDoApp.copiar(new ByteArrayInputStream(APK), out, o, (feito, total) -> {
            assertEquals(APK.length, total);
            assertTrue(feito <= total);
            progresso[0] = feito;
        });
        assertArrayEquals(APK, out.toByteArray());
        assertEquals(APK.length, progresso[0]);
        File pasta = AtualizacaoDoApp.pasta(ctx);
        assertTrue(pasta.mkdirs() || pasta.isDirectory());
        File pronto = new File(pasta, "CriCri-Mods-" + o.versionCode + ".apk");
        Files.write(pronto.toPath(), APK);
        File velho = new File(pasta, "velho.apk.parte");
        Files.write(velho.toPath(), APK);
        assertEquals(pronto, AtualizacaoDoApp.baixar(ctx, o, null));
        assertFalse(velho.exists());
    }

    @Test public void appAdulteradoSemNovaAssinatura_naoViraOferta() throws Exception {
        JSONObject raiz = CatalogoDeTeste.catalogo(2).put(ModsRemotos.CAMPO_APP, app());
        new CatalogoDeTeste().guardar(ctx, raiz, null, null);
        assertNotNull(AtualizacaoDoApp.disponivel(ctx, BuildConfig.VERSION_CODE));
        raiz.getJSONObject(ModsRemotos.CAMPO_APP).put("versao", "0.3.9");
        Files.write(new File(ModsRemotos.pasta(ctx), "catalogo.json").toPath(), raiz.toString().getBytes(StandardCharsets.UTF_8));
        assertNull(ModsRemotos.atual(ctx));
        assertNull(AtualizacaoDoApp.disponivel(ctx, BuildConfig.VERSION_CODE));
    }

    @Test public void versaoJaInstalada_apagaApk_ePermissaoApontaParaOProprioApp() throws Exception {
        catalogo(app().put("versionCode", BuildConfig.VERSION_CODE));
        File pasta = AtualizacaoDoApp.pasta(ctx);
        assertTrue(pasta.mkdirs() || pasta.isDirectory());
        File velho = new File(pasta, "velho.apk");
        Files.write(velho.toPath(), APK);
        assertNull(AtualizacaoDoApp.disponivel(ctx, BuildConfig.VERSION_CODE));
        assertFalse(velho.exists());
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, AtualizacaoDoApp.telaDaPermissao(ctx).getAction());
        assertEquals("package:" + ctx.getPackageName(), AtualizacaoDoApp.telaDaPermissao(ctx).getDataString());
        assertTrue(java.util.Arrays.asList(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),
                android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions)
                .contains("android.permission.REQUEST_INSTALL_PACKAGES"));
    }

    @Test public void statusDoInstalador_temMensagemSimples_eExplicaAssinatura() {
        assertEquals(R.string.atualizacao_erro_espaco, AtualizacaoDoApp.mensagemDoStatus(PackageInstaller.STATUS_FAILURE_STORAGE));
        for (int status : new int[] {PackageInstaller.STATUS_FAILURE, PackageInstaller.STATUS_FAILURE_BLOCKED,
                PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
                PackageInstaller.STATUS_FAILURE_INVALID})
            assertEquals(R.string.atualizacao_erro_instalar, AtualizacaoDoApp.mensagemDoStatus(status));
        assertEquals(0, AtualizacaoDoApp.mensagemDoStatus(PackageInstaller.STATUS_SUCCESS));
        assertEquals(0, AtualizacaoDoApp.mensagemDoStatus(PackageInstaller.STATUS_PENDING_USER_ACTION));
        assertEquals(0, AtualizacaoDoApp.mensagemDoStatus(PackageInstaller.STATUS_FAILURE_ABORTED));
        assertTrue(ctx.getString(R.string.atualizacao_erro_instalar).contains("mesma assinatura"));
    }
}
