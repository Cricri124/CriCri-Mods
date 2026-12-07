package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/**
 * (07/12, achado na v6 do celular dele, deitado: 2409BRN2CL em paisagem) A 1ª página das boas-vindas mostrava só a imagem e o selo;
 * o título e o texto ficavam embaixo da barra dos botões. Deitado, a imagem encolhe (values-land) e o título aparece sem rolar.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w800dp-h360dp-land-xhdpi")
public class BoasVindasDeitadoTest {

    @Test
    public void deitadoOTituloApareceSemRolar() {
        BoasVindasActivity a = Robolectric.buildActivity(BoasVindasActivity.class).setup().visible().get();
        ShadowLooper.idleMainLooper();
        View imagem = a.findViewById(R.id.bv_imagem);
        View titulo = a.findViewById(R.id.bv_titulo);
        View rolagem = a.findViewById(R.id.bv_rolagem);
        float dp = a.getResources().getDisplayMetrics().density;
        assertEquals("a imagem encolhe deitado", Math.round(56 * dp), imagem.getLayoutParams().height);

        int[] t = new int[2];
        int[] r = new int[2];
        titulo.getLocationInWindow(t);
        rolagem.getLocationInWindow(r);
        int fimDoTitulo = t[1] + titulo.getHeight();
        int fimDaRolagem = r[1] + rolagem.getHeight();
        assertTrue("o título cabe na área visível (fim " + fimDoTitulo + " x " + fimDaRolagem + ")", fimDoTitulo <= fimDaRolagem);
    }
}
