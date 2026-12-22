package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;

/**
 * Quem abre o jogo não pode sair dos "apps recentes": a primeira tela decide isso pela tarefa inteira, e o Android destrói a tarefa fora dos
 * recentes 3 s depois de a pessoa ir para outro app, com o jogo dentro (visto no Redmi em 22/12).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class JogoNosRecentesTest {
    @Test
    public void nenhumaTelaQueAbreOJogoFicaForaDosRecentes() throws Exception {
        for (Class<? extends Activity> tela : java.util.List.of(SelectorActivity.class, EntradaRapidaActivity.class, LinkDaFilaActivity.class,
                LinkDoReplayActivity.class, LinkDaContaActivity.class, ReabrirActivity.class, BootstrapActivity.class, StubActivity.class)) {
            ActivityInfo i = RuntimeEnvironment.getApplication().getPackageManager().getActivityInfo(
                    new ComponentName(RuntimeEnvironment.getApplication(), tela), 0);
            assertEquals(tela.getSimpleName(), 0, i.flags & ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS);
        }
    }

    /** O cartão dos recentes reenvia o link: ele só abre o app, sem entrar na fila nem abrir replay sozinho. */
    @Test
    public void oLinkReabertoPelosRecentesSoAbreOApp() {
        abre(LinkDaFilaActivity.class, "cricrimods://fila/ABCD2345");
        abre(LinkDoReplayActivity.class, "cricrimods://replay?t=0123456789abcdef0123456789abcdef&s=10");
        abre(LinkDaContaActivity.class, "cricrimods://conta");
    }

    private void abre(Class<? extends Activity> tela, String link) {
        Activity a = Robolectric.buildActivity(tela, new Intent(Intent.ACTION_VIEW, Uri.parse(link))
                .addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)).create().get();
        Intent depois = ((ShadowActivity) Shadow.extract(a)).getNextStartedActivity();
        assertEquals(tela.getSimpleName(), SelectorActivity.class.getName(), depois.getComponent().getClassName());
        assertNull(tela.getSimpleName() + ": nada do link vai junto", depois.getExtras());
        assertTrue(a.isFinishing());
    }
}
