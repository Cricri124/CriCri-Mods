package dev.allofus.fusioncore;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;

import androidx.test.core.app.ApplicationProvider;

import dev.allofus.fusioncore.tools.AtualizacaoDoApp;
import dev.allofus.fusioncore.tools.ModsRemotos;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;

import static org.junit.Assert.*;

/**
 * (06/12/2026, Play Store) O que cada canal pode fazer, conferido no app montado de cada sabor:
 * - stable (Play): não baixa código, não confere o catálogo do site, não se atualiza sozinho e nem pede
 *   REQUEST_INSTALL_PACKAGES (regras "Device and Network Abuse" e "permissões restritas" da Play);
 * - beta (APK do site) e dev (app de teste): têm o seu próprio campo no catálogo, nunca o "app" que os
 *   0.3.x antigos leem, e podem pedir para instalar a atualização.
 * Os testes de atualização e do catálogo pulam no stable (Assume); este aqui prova o lado desligado.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class CanalDoAppNaLojaTest {

    private boolean pedeParaInstalarApps(Context ctx) throws Exception {
        String[] pedidas = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),
                PackageManager.GET_PERMISSIONS).requestedPermissions;
        return pedidas != null && Arrays.asList(pedidas).contains(Manifest.permission.REQUEST_INSTALL_PACKAGES);
    }

    @Test
    public void cadaCanalSoFazOQuePode() throws Exception {
        Context ctx = ApplicationProvider.getApplicationContext();
        switch (BuildConfig.CANAL) {
            case "stable":
                assertEquals("na Play o pacote é o novo (08/12)", "br.com.cricribr.cricrimods", ctx.getPackageName());
                assertFalse("stable não baixa nada em tempo de execução", BuildConfig.ALLOW_RUNTIME_DOWNLOADS);
                assertEquals("", BuildConfig.MODS_URL);
                assertFalse("stable não confere o catálogo do site", ModsRemotos.ligado());
                assertTrue("stable não lê oferta de APK no catálogo", ModsRemotos.CAMPO_APP.isEmpty());
                assertFalse("stable não pede REQUEST_INSTALL_PACKAGES", pedeParaInstalarApps(ctx));
                assertFalse(AtualizacaoDoApp.podeInstalar(ctx));
                assertEquals("", ctx.getString(R.string.bv_canal_selo));
                assertEquals("stable fica no Estável", dev.allofus.fusioncore.tools.CanalDoApp.ESTAVEL, dev.allofus.fusioncore.tools.CanalDoApp.atual(ctx));
                assertFalse("stable não mostra a escolha de canal", dev.allofus.fusioncore.tools.CanalDoApp.podeTrocar(ctx));
                // quem vem do APK antigo (mesmo pacote) tem um catálogo do site guardado: o stable não o lê
                dev.allofus.fusioncore.tools.CatalogoDeTeste site = new dev.allofus.fusioncore.tools.CatalogoDeTeste();
                try {
                    site.guardar(ctx, dev.allofus.fusioncore.tools.CatalogoDeTeste.catalogo(5), null, null);
                    assertNull("stable ignora o catálogo baixado antes", ModsRemotos.atual(ctx));
                    assertNull(ModsRemotos.baixado(ctx, "CriCriReplay-9.0.0.dll", "a".repeat(64)));
                } finally {
                    dev.allofus.fusioncore.tools.CatalogoDeTeste.limpar();
                }
                break;
            case "beta":
                assertEquals("app_beta", ModsRemotos.CAMPO_APP);
                assertTrue(pedeParaInstalarApps(ctx));
                assertEquals("BETA", ctx.getString(R.string.bv_canal_selo));
                assertEquals("o app beta lê o catálogo beta", dev.allofus.fusioncore.tools.CanalDoApp.BETA, dev.allofus.fusioncore.tools.CanalDoApp.atual(ctx));
                assertFalse(dev.allofus.fusioncore.tools.CanalDoApp.podeTrocar(ctx));
                assertTrue(BuildConfig.VERSION_NAME.endsWith("-beta"));
                break;
            case "dev":
                assertEquals("app_teste", ModsRemotos.CAMPO_APP);
                assertTrue(pedeParaInstalarApps(ctx));
                assertEquals("TESTE", ctx.getString(R.string.bv_canal_selo));
                assertTrue(BuildConfig.VERSION_NAME.endsWith("-dev"));
                break;
            case "site":
                // (08/12) o APK do site = CriCri Mods BETA, no pacote de sempre do site (por cima do 0.3.7), ao lado do da Play
                assertEquals("app", ModsRemotos.CAMPO_APP);
                assertEquals("br.com.cricribr.mods", ctx.getPackageName());
                assertNotEquals("nunca o pacote da Play", "br.com.cricribr.cricrimods", ctx.getPackageName());
                assertTrue(BuildConfig.VERSION_CODE > 11 && BuildConfig.VERSION_CODE < 40000);
                assertTrue(BuildConfig.VERSION_NAME.endsWith("-beta"));
                assertEquals("CriCri Mods BETA", ctx.getString(R.string.app_name));
                assertEquals("BETA", ctx.getString(R.string.bv_canal_selo));
                assertTrue("baixa mods do site", ModsRemotos.ligado());
                assertTrue(BuildConfig.ALLOW_RUNTIME_DOWNLOADS);
                assertFalse("login do V (link de 1 toque), não o da página da Innersloth", BuildConfig.LOGIN_PELA_INNERSLOTH);
                assertEquals("começa no beta", dev.allofus.fusioncore.tools.CanalDoApp.BETA, dev.allofus.fusioncore.tools.CanalDoApp.atual(ctx));
                assertTrue(pedeParaInstalarApps(ctx));
                assertTrue("dá para voltar para o Estável", dev.allofus.fusioncore.tools.CanalDoApp.podeTrocar(ctx));
                return;
            default:
                fail("canal desconhecido: " + BuildConfig.CANAL);
        }
        assertNotEquals("nenhum canal novo lê o campo \"app\" dos 0.3.x", "app", ModsRemotos.CAMPO_APP);
    }
}
