package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.view.Display;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;

/**
 * CriCri Mods: the game's activity opens on Android 10 (API 29). A player's Redmi Note 8 (Android 10) crashed on every
 * start with "Cannot prepare activity" caused by "display must not be null": GameRuntime.prepare swaps the activity's base
 * context for a CustomContextWrapper and then asks for the DecorView, and on API 29 PhoneWindow builds its DecorContext
 * with createDisplayContext(activity.getDisplay()). CustomContextWrapper.getDisplay() returned null before Android 11.
 * Same steps as GameInstrumentation.prepare: activity attached, base context swapped, DecorView asked before onCreate.
 */
@RunWith(AndroidJUnit4.class)
public class TelaDoAndroid10Test {

    private static void trocaBase(Activity activity, Context novaBase) throws Exception {
        Field base = ContextWrapper.class.getDeclaredField("mBase");
        base.setAccessible(true);
        base.set(activity, novaBase);
    }

    /** The activity the way GameInstrumentation.prepare leaves it (attached, not created, base = CustomContextWrapper). */
    private static Activity atividadeDoJogo() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        Context fusionBase = activity.getBaseContext();
        Application app = ApplicationProvider.getApplicationContext();
        Context jogo = app.createPackageContext(app.getPackageName(), 0);
        trocaBase(activity, new CustomContextWrapper(jogo, fusionBase, app));
        return activity;
    }

    @Test
    @Config(sdk = 29)
    public void android10SemTelaEstouraComoNoCelularDoJogador() throws Exception {
        // The cause, on the real Android 10 framework: a base context without a display breaks the DecorView.
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        Context fusionBase = activity.getBaseContext();
        Application app = ApplicationProvider.getApplicationContext();
        trocaBase(activity, new ContextWrapper(fusionBase) {
            @Override public Display getDisplay() { return null; }
            @Override public Context getApplicationContext() { return app; }
        });
        try {
            activity.getWindow().getDecorView();
            fail("Android 10 should refuse a DecorView without a display");
        } catch (IllegalArgumentException e) {
            assertEquals("display must not be null", e.getMessage());
        }
    }

    @Test
    @Config(sdk = 29)
    public void android10AbreAJanelaDoJogo() throws Exception {
        Activity activity = atividadeDoJogo();
        Display tela = activity.getDisplay();
        assertNotNull("on Android 10 the game's context needs the phone's display", tela);
        assertEquals(Display.DEFAULT_DISPLAY, tela.getDisplayId());
        View decor = activity.getWindow().getDecorView();
        assertNotNull(decor);
    }

    @Test
    @Config(sdk = 35)
    public void android15ContinuaAbrindo() throws Exception {
        // From Android 11 on, getDisplay() is the unchanged fusionContext.getDisplay(). Robolectric attaches activities to
        // the application's (non-visual) context, where that call throws, so only the DecorView is checked here.
        Activity activity = atividadeDoJogo();
        assertNotNull(activity.getWindow().getDecorView());
    }
}
