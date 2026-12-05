package dev.allofus.fusioncore.tools;

import org.junit.Test;
import static org.junit.Assert.*;

public class BuscaDeModsTest {
    @Test public void buscaSemAcentoAchaNomeComAcento() {
        assertTrue(BuscaDeMods.normalizar("Otimização: melhora o jogo").contains(BuscaDeMods.normalizar(" OTIMIZACAO ")));
    }
    @Test public void vazioNaoQuebraBusca() {
        assertEquals("",BuscaDeMods.normalizar(null));
        assertEquals("",BuscaDeMods.normalizar("  "));
    }
}
