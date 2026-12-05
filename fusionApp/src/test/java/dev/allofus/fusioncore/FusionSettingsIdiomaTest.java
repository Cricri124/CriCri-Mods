package dev.allofus.fusioncore;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class FusionSettingsIdiomaTest {
    @Test public void automaticoAntigoContinuaAutomaticoDepoisDaTraducao() {
        Context c=ApplicationProvider.getApplicationContext();
        for(String valor:new String[]{"Automatic","自动","自動"}) {
            FusionSettings.setActivityOverrideForGame(c,"jogo",valor);
            assertEquals(c.getString(R.string.settings_automatic),FusionSettings.getActivityOverrideForGame(c,"jogo"));
        }
        FusionSettings.setActivityOverrideForGame(c,"jogo","com.exemplo.Tela");
        assertEquals("com.exemplo.Tela",FusionSettings.getActivityOverrideForGame(c,"jogo"));
    }
}
