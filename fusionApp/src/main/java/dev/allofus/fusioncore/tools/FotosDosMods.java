package dev.allofus.fusioncore.tools;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Decodificação fora da UI. Sem Activity no cache, no máximo 8 MiB de pixels. */
public final class FotosDosMods {
    private static final ExecutorService FILA = Executors.newSingleThreadExecutor();
    private static final Handler TELA = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String chave, Bitmap imagem) { return imagem.getAllocationByteCount(); }
    };
    private FotosDosMods() { }
    public static void carregar(ImageView view, int recurso, int largura) {
        String chave = recurso + ":" + largura;
        view.setTag(chave);
        Bitmap pronto = CACHE.get(chave);
        if (pronto != null) { view.setImageBitmap(pronto); return; }
        // Reserva a proporção 16:9 enquanto decodifica; não pula a posição da lista.
        view.setImageDrawable(new android.graphics.drawable.ColorDrawable(
                view.getContext().getColor(dev.allofus.fusioncore.R.color.cricri_tile)) {
            @Override public int getIntrinsicWidth() { return 640; }
            @Override public int getIntrinsicHeight() { return 360; }
        });
        WeakReference<ImageView> alvo = new WeakReference<>(view);
        Resources recursos = view.getResources();
        FILA.execute(() -> {
            Bitmap bitmap = CACHE.get(chave);
            if (bitmap == null) {
                BitmapFactory.Options op = new BitmapFactory.Options();
                op.inJustDecodeBounds = true;
                BitmapFactory.decodeResource(recursos, recurso, op);
                op.inSampleSize = amostra(op.outWidth, largura);
                op.inJustDecodeBounds = false;
                op.inScaled = false;
                bitmap = BitmapFactory.decodeResource(recursos, recurso, op);
                if (bitmap != null) CACHE.put(chave, bitmap);
            }
            Bitmap resultado = bitmap;
            TELA.post(() -> {
                ImageView atual = alvo.get();
                if (atual != null && chave.equals(atual.getTag()) && resultado != null) atual.setImageBitmap(resultado);
            });
        });
    }
    static int amostra(int origem, int destino) {
        int n = 1;
        while (destino > 0 && origem / (n * 2) >= destino && n < 128) n *= 2;
        return n;
    }
}
