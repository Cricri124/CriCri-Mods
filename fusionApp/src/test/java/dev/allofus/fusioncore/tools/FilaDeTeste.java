package dev.allofus.fusioncore.tools;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** (22/12) A fila da live dos testes de tela: as respostas do servidor escritas no teste, lidas pelo mesmo código do app, sem rede. */
public final class FilaDeTeste {
    private FilaDeTeste() {}

    public static int status = 200;
    public static String lives = "[]", eu = "{}";
    public static int perguntas, entradas;

    public static void limpar() {
        status = 200;
        lives = "[]";
        eu = "{}";
        perguntas = entradas = 0;
    }

    /** Nada sai do computador: o catálogo do site e a contagem do Tester Fundador ficam quietos. */
    public static void semRede(Context c, boolean ligado) {
        ModsRemotos.semRedeParaTeste = ligado;
        c.getSharedPreferences("tester_fundador", Context.MODE_PRIVATE).edit()
                .putString(TesterFundador.DIA, TesterFundador.hoje(System.currentTimeMillis())).commit();
    }

    @Implements(FilaBr.class)
    public static class SemRede {
        @Implementation protected static void consultarAoVivo(Context c, FilaBr.Fim<FilaBr.Consulta> fim) {
            perguntas++;
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    fim.pronto(FilaBr.juntar(status, status == 200 ? "{\"lives\":" + lives + "}" : null, new JSONObject(eu)));
                } catch (org.json.JSONException e) { throw new AssertionError(e); }
            });
        }

        @Implementation protected static void entrar(Context c, String id, FilaBr.Fim<FilaBr.Entrada> fim) {
            entradas++;   // sem resposta: o teste olha a tela enquanto o app espera
        }
    }
}
