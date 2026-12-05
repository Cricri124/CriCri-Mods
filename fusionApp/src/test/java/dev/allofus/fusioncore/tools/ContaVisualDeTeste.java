package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import javax.crypto.KeyGenerator;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Conta fictícia dos testes de tela: armazenamento real de teste e serviços remotos sem rede. */
public final class ContaVisualDeTeste {
    private ContaVisualDeTeste() { }

    public static void guardar(Context contexto) {
        try {
            KeyGenerator gerador = KeyGenerator.getInstance("AES");
            gerador.init(256);
            ChaveBr.chaveParaTeste = gerador.generateKey();
            ChaveBr.salvar(contexto, "cbr_conta_visual_de_teste");
        } catch (Exception e) { throw new AssertionError("Não criou a conta fictícia", e); }
    }

    public static void limpar() { ChaveBr.chaveParaTeste = null; }

    @Implements(FilaBr.class)
    public static class FilaSemRede {
        @Implementation protected static void consultarAoVivo(Context c, FilaBr.Fim<FilaBr.Consulta> fim) {
            new Handler(Looper.getMainLooper()).post(() -> fim.pronto(new FilaBr.Consulta(null, 200)));
        }
    }

    @Implements(TwitchBr.class)
    public static class TwitchSemRede {
        @Implementation protected static void estado(Context c, TwitchBr.Fim<TwitchBr.Estado> fim) {
            new Handler(Looper.getMainLooper()).post(() -> fim.pronto(new TwitchBr.Estado(false, false, "")));
        }
    }
}
