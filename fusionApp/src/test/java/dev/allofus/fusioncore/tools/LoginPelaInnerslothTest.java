package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import dev.allofus.fusioncore.BuildConfig;
import dev.allofus.fusioncore.R;

/**
 * (07/12, decisão do CriCri: "Pela página da innersloth") Na Play o app não monta link do Google com o cliente da Innersloth: abre a
 * página oficial accounts.innersloth.com. No site, no Beta e no .teste continua o link de 1 toque com login_hint.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LoginPelaInnerslothTest {

    @After
    public void limpar() {
        Conta.pelaInnerslothParaTeste = null;
    }

    @Test
    public void oStableAbreAPaginaDaInnerslothEOsOutrosOLinkDoGoogle() {
        assertEquals("só o Stable (e o .teste com -PcricriLoginPlay) usa a página",
                "stable".equals(BuildConfig.CANAL), BuildConfig.LOGIN_PELA_INNERSLOTH);
    }

    @Test
    public void naPlayNenhumLinkDoGoogleMesmoComContaLembrada() throws Exception {
        Context ctx = ApplicationProvider.getApplicationContext();
        Conta.pelaInnerslothParaTeste = true;
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token()));
        String link = Conta.linkLogin(ctx);
        assertEquals(Conta.PAGINA_DA_INNERSLOTH, link);
        assertFalse(link.contains("accounts.google.com"));
        assertFalse(link.contains("client_id"));
    }

    @Test
    public void foraDaPlayOLinkDeUmToqueContinua() throws Exception {
        Context ctx = ApplicationProvider.getApplicationContext();
        Conta.pelaInnerslothParaTeste = false;
        Conta.salvar(ctx, Conta.extrair("https://accounts.innersloth.com/?store=google&token=" + token()));
        String link = Conta.linkLogin(ctx);
        assertTrue(link.startsWith("https://accounts.google.com/o/oauth2/v2/auth?client_id="));
        assertTrue(link.contains("login_hint=123"));
    }

    @Test
    public void oPassoAPassoDaPlayFalaDoBotaoDaInnersloth() {
        Context ctx = ApplicationProvider.getApplicationContext();
        String texto = ctx.getString(R.string.login_como_texto);
        if (BuildConfig.LOGIN_PELA_INNERSLOTH) {
            assertTrue(texto, texto.contains("Merge Google Play"));
            assertEquals("Abrir a página da Innersloth", ctx.getString(R.string.login_abrir));
        } else {
            assertTrue(texto, texto.startsWith("Escolha sua conta do Google"));
        }
    }

    /** Um token falso no formato do Google (só o que o app lê: aud, sub, name, exp). */
    private static String token() throws Exception {
        org.json.JSONObject corpo = new org.json.JSONObject().put("iss", "https://accounts.google.com").put("aud", Conta.CLIENTE_GOOGLE)
                .put("sub", "123").put("name", "Fulano").put("exp", System.currentTimeMillis() / 1000 + 3600);
        String b64 = android.util.Base64.encodeToString(corpo.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        return "eyJhbGciOiJSUzI1NiJ9." + b64 + ".assinatura";
    }
}
