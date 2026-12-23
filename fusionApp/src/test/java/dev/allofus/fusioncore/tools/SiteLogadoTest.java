package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import dev.allofus.fusioncore.BuildConfig;

/** O link do "Abrir o site já logado": só o do próprio site. */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35)
public class SiteLogadoTest {
    private static final String SITE = BuildConfig.SITE_URL;

    @Test public void oLinkDoSite() {
        assertEquals(SITE + "/l/ABCD2345", SiteLogado.seguro(SITE + "/l/ABCD2345"));
        assertEquals(SITE + "/v/ABCD2345", SiteLogado.seguro(SITE + "/v/ABCD2345"));
    }

    @Test public void oResto_nao() {
        for (String ruim : new String[] { null, "", SITE, SITE + "/conta", SITE + "/l/", SITE + "/l/a b", SITE + "/l/../vip", SITE + "/l/ABCD?x=1",
                "https://outro.com/l/ABCD2345", SITE + ".outro.com/l/ABCD2345", SITE + "@outro.com/l/ABCD2345", "javascript:alert(1)", "intent://x" }) {
            assertNull(ruim, SiteLogado.seguro(ruim));
        }
    }
}
