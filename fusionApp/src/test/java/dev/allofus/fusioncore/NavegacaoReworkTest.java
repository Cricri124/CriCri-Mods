package dev.allofus.fusioncore;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import dev.allofus.fusioncore.tools.Guia;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w320dp-h640dp-port")
public class NavegacaoReworkTest {
    @Before public void preparar() {
        Context c=ApplicationProvider.getApplicationContext(); Guia.marcarVisto(c);
        c.getSharedPreferences("cricri_mods_remotos",Context.MODE_PRIVATE).edit().putLong("ultima_verificacao",System.currentTimeMillis()).commit();
    }
    @Test public void inicioNaoInflaFotosModsAbremEmUmToqueEVoltarRetornaAoInicio() {
        SelectorActivity a=Robolectric.buildActivity(SelectorActivity.class).setup().get();
        LinearLayout lista=a.findViewById(R.id.mods_list);
        assertEquals(0,lista.getChildCount());
        a.findViewById(R.id.nav_mods).performClick();
        assertTrue(lista.getChildCount()>0);
        assertEquals(View.VISIBLE,a.findViewById(R.id.painel_mods).getVisibility());
        ((TextView)a.findViewById(R.id.mods_busca)).setText("mod que nao existe 123");
        assertEquals(a.getString(R.string.mods_sem_resultado),((TextView)a.findViewById(R.id.mods_resultado)).getText().toString());
        ((TextView)a.findViewById(R.id.mods_busca)).setText("");
        assertEquals(View.VISIBLE,lista.getChildAt(0).getVisibility());
        a.getOnBackPressedDispatcher().onBackPressed();
        assertEquals(View.VISIBLE,a.findViewById(R.id.painel_inicio).getVisibility());
        assertFalse(a.isFinishing());
    }
    @Test public void contaEstaAUmToqueMesmoSemJogo() {
        SelectorActivity a=Robolectric.buildActivity(SelectorActivity.class).setup().get();
        a.findViewById(R.id.nav_conta).performClick();
        assertEquals(View.VISIBLE,a.findViewById(R.id.secao_conta).getVisibility());
        assertEquals(View.VISIBLE,a.findViewById(R.id.chave_br_botao).getVisibility());
        assertEquals(View.VISIBLE,a.findViewById(R.id.install_game_button).getVisibility());
    }
}
