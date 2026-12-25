package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/** (24/12) A leitura do suporte e da situação: o contrato, o que vier torto e as palavras do tempo. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SuporteBrTest {
    private static final long MIN = 60_000L, HORA = 60 * MIN, DIA = 24 * HORA;

    @Test public void duracao_emPalavras() {
        assertEquals("2 dias e 5 horas", SuporteBr.duracao(2 * DIA + 5 * HORA + 59 * MIN));
        assertEquals("1 dia e 1 hora", SuporteBr.duracao(DIA + HORA));
        assertEquals("3 dias", SuporteBr.duracao(3 * DIA + 20 * MIN));
        assertEquals("5 horas e 20 minutos", SuporteBr.duracao(5 * HORA + 20 * MIN));
        assertEquals("1 hora", SuporteBr.duracao(HORA));
        assertEquals("1 minuto", SuporteBr.duracao(MIN + 5));
        assertEquals("menos de 1 minuto", SuporteBr.duracao(59_000));
        assertEquals("menos de 1 minuto", SuporteBr.duracao(-5));
    }

    @Test public void dia_noRelogioDoCelular() {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.DECEMBER, 24, 14, 5, 0);
        long quando = c.getTimeInMillis();
        assertEquals("24/12, às 14h05", SuporteBr.dia(quando, quando + HORA));
        assertEquals("24/12/2026, às 14h05", SuporteBr.dia(quando, quando + 30 * DIA));
    }

    @Test public void situacao_oContrato() throws Exception {
        long agora = System.currentTimeMillis();
        SuporteBr.Situacao s = new SuporteBr.Situacao(new JSONObject("{\"castigo\":{\"contesta\":\"punicao:9\",\"tipo\":\"suspensao\",\"motivo\":\"Xingou\","
                + "\"desde\":" + agora + ",\"ate\":" + (agora + HORA) + ",\"automatico\":true,\"frases\":[\"a\",\"b\",\"c\",\"d\"]},"
                + "\"apelo\":{\"pedido\":\"77\",\"resultado\":\"esperando\",\"quando\":1},\"respostas\":2}"));
        assertTrue(s.castigo.fora() && s.castigo.automatico);
        assertEquals("no máximo 3 frases", 3, s.castigo.frases.size());
        assertEquals("77", s.apelo.pedido);
        assertEquals(2, s.respostas);
        assertNull("passou da hora: acabou", s.castigo(agora + 2 * HORA));

        SuporteBr.Situacao banido = new SuporteBr.Situacao(new JSONObject("{\"castigo\":{\"tipo\":\"banimento\",\"motivo\":null,\"ate\":null},\"apelo\":null}"));
        assertEquals(-1, banido.castigo.ate);
        assertEquals("null do servidor não vira a palavra null", "", banido.castigo.motivo);
        assertTrue(banido.castigo.vale(agora + 4000 * DIA));
        assertFalse(new SuporteBr.Situacao(new JSONObject("{\"castigo\":{\"tipo\":\"silencio\"}}")).castigo.fora());

        // o que o app não conhece não suspende ninguém
        assertNull(new SuporteBr.Situacao(new JSONObject("{\"castigo\":{\"tipo\":\"outra-coisa\"},\"apelo\":{\"pedido\":\"../x\"}}")).castigo);
        assertNull(new SuporteBr.Situacao(new JSONObject("{\"apelo\":{\"pedido\":\"../x\",\"resultado\":\"aceito\"}}")).apelo);
        assertNull(new SuporteBr.Situacao(new JSONObject("{}")).castigo);
        assertEquals("silencio", new SuporteBr.Situacao(new JSONObject("{\"apelo\":{\"pedido\":\"P9\",\"tipo\":\"silencio\"}}")).apelo.tipo);
        assertEquals("", new SuporteBr.Situacao(new JSONObject("{\"apelo\":{\"pedido\":\"P9\",\"tipo\":null}}")).apelo.tipo);
        assertEquals("", new SuporteBr.Situacao(new JSONObject("{\"apelo\":{\"pedido\":\"P9\",\"tipo\":\"outra-coisa\"}}")).apelo.tipo);
    }

    @Test public void oNumeroDoPedido_naoSaiDoEndereco() {
        assertEquals("P-7_a", SuporteBr.idLimpo("P-7_a"));
        for (String ruim : new String[] { "", null, "../conta", "a/b", "a?b=1", "a#b", "a b" }) assertEquals("", SuporteBr.idLimpo(ruim));
    }

    @Test public void conversa_aLinhaDoAppESeparada_eSoNaMensagemDaPessoa() throws Exception {
        SuporteBr.Conversa c = new SuporteBr.Conversa(new JSONObject("{\"id\":\"1\",\"total\":45,\"mensagens\":["
                + "{\"equipe\":false,\"hora\":\"h\",\"texto\":\"Oi\\n\\n[Do app] CriCri Mods 1\"},"
                + "{\"equipe\":true,\"hora\":\"h\",\"texto\":\"Um\\n\\n[Do app] texto da equipe\"},"
                + "{\"equipe\":true,\"hora\":\"h\",\"texto\":\"Dois\"}, 7, null, {\"equipe\":true,\"texto\":\"\"}]}"));
        assertEquals(3, c.mensagens.size());
        assertEquals("Oi", c.mensagens.get(0).texto);
        assertEquals("CriCri Mods 1", c.mensagens.get(0).doApp);
        assertEquals("", c.mensagens.get(1).doApp);
        assertTrue(c.equipeFalouPorUltimo());
        assertEquals("Um\n\n[Do app] texto da equipe\n\nDois", c.respostaDaEquipe());
        assertEquals("o total é o do servidor, mesmo com só as últimas aqui", 45, c.total);
    }

    /** A pessoa pode escrever 1.500 letras: com a linha do app inteira, o servidor (2.000) ainda aceita. */
    @Test public void doApp_cabeSempre() {
        List<String> mods = new ArrayList<>();
        for (int i = 0; i < 60; i++) mods.add("Mod com um nome bem comprido 1." + i);
        String doApp = SuporteBr.doApp("1.0.1", "Marca Modelo", mods);
        assertTrue(doApp, doApp.length() <= SuporteBr.MAIOR_DO_APP && doApp.matches("(?s).* e mais \\d+$"));
        char[] cheio = new char[1500];
        Arrays.fill(cheio, 'a');
        assertTrue(SuporteBr.comDoApp(new String(cheio), doApp).length() <= SuporteBr.MAIOR_TEXTO);
        assertEquals("CriCri Mods 1.0.1 · Marca Modelo · Mods: nenhum", SuporteBr.doApp("1.0.1", "Marca Modelo", Collections.emptyList()));
        assertEquals("desligada: só o texto", "oi oi oi", SuporteBr.comDoApp(" oi oi oi ", null));
    }

    @Test public void texto_semLetrasQueEnganam() {
        assertEquals("a\nb c", SuporteBr.texto("a\nb\u202E\u0007 c\u2066", 100));
        assertEquals("abc", SuporteBr.texto("abcdef", 3));
    }
}
