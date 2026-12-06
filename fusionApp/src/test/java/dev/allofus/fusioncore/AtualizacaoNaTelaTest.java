package dev.allofus.fusioncore;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.Arrays;

import dev.allofus.fusioncore.hooks.GameRuntime;
import dev.allofus.fusioncore.tools.Atalho;
import dev.allofus.fusioncore.tools.AtualizacaoDoApp;
import dev.allofus.fusioncore.tools.CatalogoDeTeste;
import dev.allofus.fusioncore.tools.Guia;

@RunWith(AndroidJUnit4.class)
@Config(sdk = {28, 35})
public class AtualizacaoNaTelaTest {
    private Context ctx;
    private ActivityController<SelectorActivity> controle;
    private SelectorActivity tela;
    private Field jogoAtividades;

    @Before public void preparar() throws Exception {
        org.junit.Assume.assumeFalse("canal sem atualização pelo site (stable/Play)", dev.allofus.fusioncore.tools.ModsRemotos.CAMPO_APP.isEmpty());
        ctx = ApplicationProvider.getApplicationContext();
        // Antes da API 33, o AndroidX protege RECEIVER_NOT_EXPORTED com esta permissão
        // de assinatura. Ela já vem no manifesto mesclado, mas o Robolectric não a concede.
        String permissaoReceiver = ctx.getPackageName() + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION";
        assertTrue("O manifesto deve solicitar a permissão do receptor privado",
                Arrays.asList(ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),
                        PackageManager.GET_PERMISSIONS).requestedPermissions).contains(permissaoReceiver));
        ((org.robolectric.shadows.ShadowApplication) org.robolectric.shadow.api.Shadow.extract((Application) ctx)).grantPermissions(permissaoReceiver);
        Guia.marcarVisto(ctx);
        Atalho.marcarOferecido(ctx);
        ctx.getSharedPreferences("cricri_mods_remotos", Context.MODE_PRIVATE).edit()
                .putLong("ultima_verificacao", System.currentTimeMillis()).commit();
        ctx.getSharedPreferences("cricri_atualizacao_app", Context.MODE_PRIVATE).edit().clear().commit();
        jogoAtividades = GameRuntime.class.getDeclaredField("jogoAtividades");
        jogoAtividades.setAccessible(true);
        jogoAtividades.setInt(null, 0);
        JSONObject app = new JSONObject().put("versionCode", BuildConfig.VERSION_CODE + 1).put("versao", "0.3.7")
                .put("url", "https://cricribr.com.br/mods/CriCri-Mods-0.3.7.apk")
                .put("sha256", "a".repeat(64)).put("tamanho", 1234);
        new CatalogoDeTeste().guardar(ctx, CatalogoDeTeste.catalogo(1).put(dev.allofus.fusioncore.tools.ModsRemotos.CAMPO_APP, app), null, null);
    }

    @After public void limpar() throws Exception {
        if (controle != null) controle.pause().stop().destroy();
        if (jogoAtividades != null) jogoAtividades.setInt(null, 0);
        CatalogoDeTeste.limpar();
    }

    private void abrir() {
        controle = Robolectric.buildActivity(SelectorActivity.class).setup().visible();
        tela = controle.get();
        assertSame("O estado deve usar o Application e o cache deste teste", ctx, estado().getApplication());
    }

    private SelectorActivity.AtualizacaoNaTela estado() {
        return new ViewModelProvider(tela).get(SelectorActivity.AtualizacaoNaTela.class);
    }

    private String texto(int id) { return ((TextView) tela.findViewById(id)).getText().toString(); }

    @Test public void depoisOcultaAquelaVersaoInclusiveAoVoltar() {
        abrir();
        assertEquals(View.VISIBLE, tela.findViewById(R.id.bloco_atualizacao).getVisibility());
        assertEquals("ATUALIZAR", texto(R.id.atualizacao_atualizar));
        tela.findViewById(R.id.atualizacao_depois).performClick();
        assertEquals(View.GONE, tela.findViewById(R.id.bloco_atualizacao).getVisibility());
        controle.pause().resume();
        assertEquals(View.GONE, tela.findViewById(R.id.bloco_atualizacao).getVisibility());
    }

    @Test public void jogoAbertoEscondeAviso_semAdiarAVersao() throws Exception {
        jogoAtividades.setInt(null, 1);
        abrir();
        assertEquals(View.GONE, tela.findViewById(R.id.bloco_atualizacao).getVisibility());
        jogoAtividades.setInt(null, 0);
        controle.pause().resume();
        assertEquals(View.VISIBLE, tela.findViewById(R.id.bloco_atualizacao).getVisibility());
    }

    @Test public void semPermissao_explicaEAbreConfiguracoes_semBaixar() {
        abrir();
        assertFalse(AtualizacaoDoApp.podeInstalar(ctx));
        tela.findViewById(R.id.atualizacao_atualizar).performClick();
        Intent proxima = ((org.robolectric.shadows.ShadowActivity) org.robolectric.shadow.api.Shadow.extract(tela)).getNextStartedActivity();
        assertNotNull(proxima);
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, proxima.getAction());
        assertEquals("package:" + ctx.getPackageName(), proxima.getDataString());
        assertEquals(ctx.getString(R.string.atualizacao_permissao), ShadowToast.getTextOfLatestToast());
        assertFalse(estado().ocupada());
    }

    private File prepararInstalacao() throws Exception {
        SelectorActivity.AtualizacaoNaTela estado = estado();
        File pasta = new File(ctx.getCacheDir(), "atualizacao");
        assertTrue(pasta.mkdirs() || pasta.isDirectory());
        File apk = new File(pasta, "teste.apk");
        Files.write(apk.toPath(), new byte[] {1, 2, 3});
        estado.apk = apk;
        estado.instalando = true;
        estado.mudancas.setValue(estado.mudancas.getValue() + 1);
        return apk;
    }

    private void receber(int status, Intent confirmacao) {
        Intent resultado = new Intent(AtualizacaoDoApp.ACAO_RESULTADO).setPackage(ctx.getPackageName())
                .putExtra(PackageInstaller.EXTRA_STATUS, status);
        if (confirmacao != null) resultado.putExtra(Intent.EXTRA_INTENT, confirmacao);
        ctx.sendBroadcast(resultado);
        ShadowLooper.idleMainLooper();
    }

    @Test public void erroDoInstalador_mostraMensagemApagaApkEHabilitaNovaTentativa() throws Exception {
        abrir();
        File apk = prepararInstalacao();
        assertFalse(tela.findViewById(R.id.atualizacao_atualizar).isEnabled());
        assertFalse(tela.findViewById(R.id.atualizacao_depois).isEnabled());
        assertEquals(View.VISIBLE, tela.findViewById(R.id.atualizacao_progresso).getVisibility());
        receber(PackageInstaller.STATUS_FAILURE_STORAGE, null);
        assertFalse(apk.exists());
        assertEquals(ctx.getString(R.string.atualizacao_erro_espaco), texto(R.id.atualizacao_texto));
        assertEquals("Tentar de novo", texto(R.id.atualizacao_atualizar));
        assertTrue(tela.findViewById(R.id.atualizacao_atualizar).isEnabled());
        assertEquals(View.GONE, tela.findViewById(R.id.atualizacao_progresso).getVisibility());
        controle.pause().resume();
        assertEquals("Tentar de novo", texto(R.id.atualizacao_atualizar));
    }

    @Test public void confirmacaoDoAndroid_abreExtraIntent() throws Exception {
        abrir();
        File apk = prepararInstalacao();
        receber(PackageInstaller.STATUS_PENDING_USER_ACTION, new Intent(Settings.ACTION_SETTINGS));
        Intent proxima = ((org.robolectric.shadows.ShadowActivity) org.robolectric.shadow.api.Shadow.extract(tela)).getNextStartedActivity();
        assertNotNull(proxima);
        assertEquals(Settings.ACTION_SETTINGS, proxima.getAction());
        assertTrue(apk.exists());
        receber(PackageInstaller.STATUS_FAILURE_ABORTED, null);
        assertFalse(apk.exists());
        assertFalse(estado().ocupada());
    }

    @Test public void confirmacaoSemIntent_viraErro_eSucessoLimpaAviso() throws Exception {
        abrir();
        File apk = prepararInstalacao();
        receber(PackageInstaller.STATUS_PENDING_USER_ACTION, null);
        assertFalse(apk.exists());
        assertEquals(ctx.getString(R.string.atualizacao_erro_instalar), texto(R.id.atualizacao_texto));
        apk = prepararInstalacao();
        receber(PackageInstaller.STATUS_SUCCESS, null);
        assertFalse(apk.exists());
        assertEquals(View.GONE, tela.findViewById(R.id.bloco_atualizacao).getVisibility());
    }

    @Test public void recriarTela_preservaOperacao_eRecebeResultado() throws Exception {
        abrir();
        File apk = prepararInstalacao();
        SelectorActivity.AtualizacaoNaTela antes = estado();
        controle.recreate();
        tela = controle.get();
        assertSame(antes, estado());
        assertFalse(tela.findViewById(R.id.atualizacao_atualizar).isEnabled());
        receber(PackageInstaller.STATUS_FAILURE_CONFLICT, null);
        assertFalse(apk.exists());
        assertEquals("Tentar de novo", texto(R.id.atualizacao_atualizar));
    }
}
