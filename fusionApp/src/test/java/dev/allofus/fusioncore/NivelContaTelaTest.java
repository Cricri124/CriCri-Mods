package dev.allofus.fusioncore;

import android.view.View;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio.Resultado;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio.Estado;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class NivelContaTelaTest {
    @Test public void filaIndisponivelNaoEscondeNivelEUsaMesNaInterface() {
        // Sem resume: a tela observa os dados, mas não inicia consulta real.
        NivelContaActivity a = Robolectric.buildActivity(NivelContaActivity.class).create().start().get();
        NivelContaActivity.Modelo m = new ViewModelProvider(a,
                new ViewModelProvider.AndroidViewModelFactory(a.getApplication())).get(NivelContaActivity.Modelo.class);
        m.conta.setValue(new Resultado(Estado.PRONTO,
                "{\"nick\":\"Teste\",\"nivel\":4,\"xp\":1250,\"xpDoNivel\":1000,\"xpDoProximo\":1500,\"ranking\":{\"deSempre\":9,\"daSemana\":3},\"numeros\":null}"));
        m.fila.setValue(new Resultado(Estado.INDISPONIVEL, null));
        assertEquals("Nível 4", ((TextView)a.findViewById(R.id.nivel_valor)).getText().toString());
        assertEquals(500, ((LinearProgressIndicator)a.findViewById(R.id.nivel_progresso)).getProgress());
        android.widget.LinearLayout linhas = a.findViewById(R.id.nivel_ranking);
        assertEquals("Ranking do mês: 3º lugar", ((TextView)linhas.getChildAt(1)).getText().toString());
        assertEquals(View.VISIBLE, a.findViewById(R.id.nivel_dados).getVisibility());
        assertEquals(a.getString(R.string.nivel_indisponivel), ((TextView)a.findViewById(R.id.nivel_fila_status)).getText().toString());
    }

    @Test public void desconectarEscondeDadosEOfereceConta() {
        NivelContaActivity a = Robolectric.buildActivity(NivelContaActivity.class).create().start().get();
        NivelContaActivity.Modelo m = new ViewModelProvider(a,
                new ViewModelProvider.AndroidViewModelFactory(a.getApplication())).get(NivelContaActivity.Modelo.class);
        m.conta.setValue(new Resultado(Estado.PRONTO, "{\"nick\":\"Teste\",\"nivel\":1,\"xp\":0}"));
        assertEquals(View.GONE, a.findViewById(R.id.nivel_progresso).getVisibility());
        m.conta.setValue(new Resultado(Estado.SEM_CONTA, null));
        assertEquals(View.GONE, a.findViewById(R.id.nivel_dados).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.nivel_abrir_conta).getVisibility());
    }
}
