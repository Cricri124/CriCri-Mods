package dev.allofus.fusioncore.inicio;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.xmlpull.v1.XmlPullParser;

/**
 * (23/12) As peças da tela inicial ({@link DesenhoDoMenu}) para usar em res/drawable, com {@code <drawable class="...">}: as outras telas
 * ganham a mesma parede e os mesmos botões sem repetir o desenho. Botão desligado fica apagado.
 */
public abstract class PecaDoMenu extends Drawable {
    private Drawable peca;
    private boolean apagada;

    abstract Drawable criar(float dp);

    @Override public void inflate(@NonNull Resources r, @NonNull XmlPullParser x, @NonNull AttributeSet a, @Nullable Resources.Theme t) {
        peca = criar(r.getDisplayMetrics().density);
    }

    @Override public void draw(@NonNull Canvas c) {
        if (peca == null) return;
        peca.setBounds(getBounds());
        int salvo = apagada ? c.saveLayerAlpha(getBounds().left, getBounds().top, getBounds().right, getBounds().bottom, 115) : c.save();
        peca.draw(c);
        c.restoreToCount(salvo);
    }

    @Override public boolean isStateful() { return true; }

    @Override protected boolean onStateChange(@NonNull int[] estado) {
        boolean ligada = false;
        for (int e : estado) if (e == android.R.attr.state_enabled) ligada = true;
        if (apagada == !ligada) return false;
        apagada = !ligada;
        invalidateSelf();
        return true;
    }

    @Override protected void onBoundsChange(@NonNull Rect limites) { invalidateSelf(); }
    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(@Nullable ColorFilter filtro) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    public static final class Parede extends PecaDoMenu {
        @Override Drawable criar(float dp) { return new DesenhoDoMenu.Parede(dp, false); }
        @Override public boolean isStateful() { return false; }
    }

    public static final class Pe extends PecaDoMenu {
        @Override Drawable criar(float dp) { return new DesenhoDoMenu.Pe(dp); }
        @Override public boolean isStateful() { return false; }
    }

    public static final class Agua extends PecaDoMenu {
        @Override Drawable criar(float dp) { return new DesenhoDoMenu.Botao(dp, DesenhoDoMenu.Cor.AGUA, false); }
    }

    public static final class Cinza extends PecaDoMenu {
        @Override Drawable criar(float dp) { return new DesenhoDoMenu.Botao(dp, DesenhoDoMenu.Cor.CINZA, false); }
    }

    public static final class Escuro extends PecaDoMenu {
        @Override Drawable criar(float dp) { return new DesenhoDoMenu.Botao(dp, DesenhoDoMenu.Cor.ESCURO, false); }
    }

    public static final class Amarelo extends PecaDoMenu {
        @Override Drawable criar(float dp) { return new DesenhoDoMenu.Botao(dp, DesenhoDoMenu.Cor.AMARELO, false); }
    }

    public static final class Teal extends PecaDoMenu {
        @Override Drawable criar(float dp) { return new DesenhoDoMenu.Botao(dp, DesenhoDoMenu.Cor.TEAL, false); }
    }
}
