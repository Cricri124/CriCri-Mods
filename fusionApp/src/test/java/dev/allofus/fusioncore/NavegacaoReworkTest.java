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
        // (06/12) poucos mods: sem a caixa de busca nem o Procurar
        assertTrue(lista.getChildCount()<SelectorActivity.MODS_PARA_BUSCA);
        assertEquals(View.GONE,a.findViewById(R.id.mods_busca_caixa).getVisibility());
        assertEquals(View.GONE,a.findViewById(R.id.mods_procurar).getVisibility());
        ((TextView)a.findViewById(R.id.mods_busca)).setText("mod que nao existe 123");
        assertEquals(a.getString(R.string.mods_sem_resultado),((TextView)a.findViewById(R.id.mods_resultado)).getText().toString());
        ((TextView)a.findViewById(R.id.mods_busca)).setText("");
        assertEquals(View.VISIBLE,lista.getChildAt(0).getVisibility());
        a.getOnBackPressedDispatcher().onBackPressed();
        assertEquals(View.VISIBLE,a.findViewById(R.id.painel_inicio).getVisibility());
        assertFalse(a.isFinishing());
    }
    /** (22/12) A primeira tela nova só mostra o estado: a conta e a Twitch moram na Conta, os mods nos Mods, e nada é uma segunda cópia. */
    @Test public void contaETwitchNaConta_modsNosMods() {
        Context c=ApplicationProvider.getApplicationContext();
        android.content.pm.PackageInfo jogo=new android.content.pm.PackageInfo();
        jogo.packageName="com.innersloth.spacemafia"; jogo.versionName="2026.11.3";
        jogo.applicationInfo=new android.content.pm.ApplicationInfo();
        jogo.applicationInfo.packageName=jogo.packageName; jogo.applicationInfo.sourceDir="/nao/existe.apk";
        ((org.robolectric.shadows.ShadowPackageManager)org.robolectric.shadow.api.Shadow.extract(c.getPackageManager())).installPackage(jogo);
        SelectorActivity a=Robolectric.buildActivity(SelectorActivity.class).setup().get();
        View inicio=a.findViewById(R.id.painel_inicio), conta=a.findViewById(R.id.secao_conta);
        for(int id:new int[]{R.id.conta_entrar,R.id.bloco_twitch,R.id.chave_br_status}){
            assertNull(inicio.findViewById(id));
            assertNotNull(conta.findViewById(id));
        }
        assertEquals("falta entrar",((TextView)a.findViewById(R.id.inicio_conta_sub)).getText().toString());
        // desligar um mod na tela Mods muda o número da primeira tela
        String antes=((TextView)a.findViewById(R.id.inicio_mods_sub)).getText().toString();
        a.findViewById(R.id.inicio_mods).performClick();
        LinearLayout lista=a.findViewById(R.id.mods_list);
        assertTrue(lista.getChildCount()>0);
        android.widget.CompoundButton chave=null;
        for(int i=0;i<lista.getChildCount()&&chave==null;i++){
            android.widget.CompoundButton x=lista.getChildAt(i).findViewById(R.id.mod_switch);
            if(x!=null&&x.getVisibility()==View.VISIBLE&&x.isChecked()) chave=x;
        }
        assertNotNull(chave);
        chave.setChecked(false);
        a.getOnBackPressedDispatcher().onBackPressed();
        assertNotEquals(antes,((TextView)a.findViewById(R.id.inicio_mods_sub)).getText().toString());
        a.findViewById(R.id.inicio_conta).performClick();
        assertEquals(View.VISIBLE,conta.getVisibility());
        assertEquals(View.VISIBLE,a.findViewById(R.id.conta_entrar).getVisibility());
        // (21/12, folha 01) o CRICRI BR liga sozinho: o botão só existe com um link do site esperando; o outro jeito é um link
        assertEquals(View.GONE,a.findViewById(R.id.chave_br_botao).getVisibility());
        assertEquals(View.VISIBLE,a.findViewById(R.id.chave_br_colar_link).getVisibility());
    }
    @Test public void semJogoOInicioSoPedeParaInstalar() {
        SelectorActivity a=Robolectric.buildActivity(SelectorActivity.class).setup().get();
        assertEquals("INSTALAR O AMONG US",((TextView)a.findViewById(R.id.inicio_jogar_outra)).getText().toString());
        assertEquals(View.VISIBLE,a.findViewById(R.id.install_game_button).getVisibility());
    }
    @Test public void contaEstaAUmToqueMesmoSemJogo() {
        SelectorActivity a=Robolectric.buildActivity(SelectorActivity.class).setup().get();
        a.findViewById(R.id.nav_conta).performClick();
        assertEquals(View.VISIBLE,a.findViewById(R.id.secao_conta).getVisibility());
        assertEquals(View.VISIBLE,a.findViewById(R.id.chave_br_ajuda_link).getVisibility());
        assertEquals(View.VISIBLE,a.findViewById(R.id.install_game_button).getVisibility());
    }
}
