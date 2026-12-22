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
    /** 0.3.7: com o jogo, o Início traz a conta, a Twitch com a fila e os mods com a chave; nada disso é uma segunda cópia. */
    @Test public void inicioTemContaTwitchFilaEModsSemDuplicar() {
        Context c=ApplicationProvider.getApplicationContext();
        android.content.pm.PackageInfo jogo=new android.content.pm.PackageInfo();
        jogo.packageName="com.innersloth.spacemafia"; jogo.versionName="2026.11.3";
        jogo.applicationInfo=new android.content.pm.ApplicationInfo();
        jogo.applicationInfo.packageName=jogo.packageName; jogo.applicationInfo.sourceDir="/nao/existe.apk";
        ((org.robolectric.shadows.ShadowPackageManager)org.robolectric.shadow.api.Shadow.extract(c.getPackageManager())).installPackage(jogo);
        SelectorActivity a=Robolectric.buildActivity(SelectorActivity.class).setup().get();
        View inicio=a.findViewById(R.id.painel_inicio);
        assertEquals(View.VISIBLE,a.findViewById(R.id.inicio_essencial).getVisibility());
        // a conta do Among Us e o botão Entrar estão no Início
        assertSame(a.findViewById(R.id.conta_entrar),inicio.findViewById(R.id.conta_entrar));
        assertEquals(View.VISIBLE,a.findViewById(R.id.conta_entrar).getVisibility());
        assertEquals("Convidado",((TextView)a.findViewById(R.id.conta_nome)).getText().toString());
        // sem o CRICRI BR, a Twitch diz o que falta e o botão leva a esse passo
        assertNotNull(inicio.findViewById(R.id.bloco_twitch));
        TextView conectar=a.findViewById(R.id.twitch_br_conectar);
        assertEquals(View.VISIBLE,conectar.getVisibility());
        assertEquals(a.getString(R.string.twitch_conectar_br),conectar.getText().toString());
        assertEquals(View.GONE,a.findViewById(R.id.twitch_br_ligar).getVisibility());
        assertEquals(a.getString(R.string.live_fila_aqui),((TextView)a.findViewById(R.id.live_estado)).getText().toString());
        assertEquals(View.VISIBLE,a.findViewById(R.id.live_estado).getVisibility());
        // os mods de ligar e desligar, em linha curta: sem foto e sem descrição
        LinearLayout curtos=a.findViewById(R.id.inicio_mods_lista);
        assertTrue(curtos.getChildCount()>0);
        for(int i=0;i<curtos.getChildCount();i++){
            View linha=curtos.getChildAt(i);
            assertEquals(View.GONE,linha.findViewById(R.id.mod_foto).getVisibility());
            assertEquals(View.GONE,linha.findViewById(R.id.mod_description).getVisibility());
            assertEquals(View.VISIBLE,linha.findViewById(R.id.mod_switch).getVisibility());
            assertTrue(linha.findViewById(R.id.mod_switch).getMinimumHeight()>=48*c.getResources().getDisplayMetrics().density-1);
        }
        // a chave do Início vale para a aba Mods
        android.widget.CompoundButton chave=curtos.getChildAt(0).findViewById(R.id.mod_switch);
        String nome=((TextView)curtos.getChildAt(0).findViewById(R.id.mod_name)).getText().toString();
        boolean antes=chave.isChecked();
        chave.setChecked(!antes);
        a.findViewById(R.id.nav_mods).performClick();
        LinearLayout lista=a.findViewById(R.id.mods_list);
        boolean achou=false;
        for(int i=0;i<lista.getChildCount();i++){
            View linha=lista.getChildAt(i);
            if(!nome.equals(((TextView)linha.findViewById(R.id.mod_name)).getText().toString())) continue;
            achou=true;
            assertEquals(!antes,((android.widget.CompoundButton)linha.findViewById(R.id.mod_switch)).isChecked());
            ((android.widget.CompoundButton)linha.findViewById(R.id.mod_switch)).setChecked(antes);
        }
        assertTrue(achou);
        // tocar na linha curta abre os detalhes, como na aba Mods
        a.findViewById(R.id.nav_inicio).performClick();
        curtos=a.findViewById(R.id.inicio_mods_lista);
        assertEquals(antes,((android.widget.CompoundButton)curtos.getChildAt(0).findViewById(R.id.mod_switch)).isChecked());
        curtos.getChildAt(0).performClick();
        assertNotNull(a.ultimaFolha);
        assertTrue(a.ultimaFolha.isShowing());
        a.ultimaFolha.dismiss();
        // na aba Conta é o mesmo bloco (uma view só), e lá o Conectar é o da conta do CRICRI BR
        View entrar=a.findViewById(R.id.conta_entrar);
        a.findViewById(R.id.nav_conta).performClick();
        assertSame(entrar,a.findViewById(R.id.secao_conta).findViewById(R.id.conta_entrar));
        assertNull(inicio.findViewById(R.id.conta_entrar));
        assertNotNull(a.findViewById(R.id.secao_conta).findViewById(R.id.bloco_twitch));
        assertEquals(View.GONE,a.findViewById(R.id.twitch_br_conectar).getVisibility());
        // (21/12, folha 01) o CRICRI BR liga sozinho: o botão só existe com um link do site esperando; o outro jeito é um link
        assertEquals(View.GONE,a.findViewById(R.id.chave_br_botao).getVisibility());
        assertEquals(View.VISIBLE,a.findViewById(R.id.chave_br_colar_link).getVisibility());
        assertEquals("no cartão, a linha da conta vira o título",View.GONE,a.findViewById(R.id.conta_linha).getVisibility());
        a.getOnBackPressedDispatcher().onBackPressed();
        assertEquals(View.VISIBLE,a.findViewById(R.id.conta_linha).getVisibility());
        assertSame(entrar,inicio.findViewById(R.id.conta_entrar));
        assertEquals(View.VISIBLE,a.findViewById(R.id.twitch_br_conectar).getVisibility());
    }
    @Test public void semJogoOInicioSoPedeParaInstalar() {
        SelectorActivity a=Robolectric.buildActivity(SelectorActivity.class).setup().get();
        assertEquals(View.GONE,a.findViewById(R.id.inicio_essencial).getVisibility());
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
