package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/** (23/12) Perguntar a vez não pode confirmar a pessoa: toda pergunta da fila diz ao servidor que o app conhece o ESTOU AQUI (contrato 2). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ContratoDaFilaTest {
    private final Application app = RuntimeEnvironment.getApplication();
    private ServerSocket servidor;
    private final BlockingQueue<String> pedidos = new ArrayBlockingQueue<>(4);

    @Before
    public void liga() throws Exception {
        ChaveDeTeste.ligar();
        ChaveBr.salvar(app, "cbr_ChaveDeMentira123456");
        servidor = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(() -> {
            while (!servidor.isClosed()) {
                try (Socket s = servidor.accept()) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
                    StringBuilder b = new StringBuilder();
                    for (String l = r.readLine(); l != null && !l.isEmpty(); l = r.readLine()) b.append(l).append('\n');
                    String corpo = "{\"proximaEmSeg\":60,\"fila\":{\"estado\":\"esperando\",\"nick\":\"Teste\",\"posicao\":60,\"total\":80}}";
                    s.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\nContent-Length: "
                            + corpo.length() + "\r\n\r\n" + corpo).getBytes(StandardCharsets.UTF_8));
                    s.getOutputStream().flush();
                    pedidos.offer(b.toString());
                } catch (Exception fechou) {
                    // o teste acabou
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    @After
    public void fecha() throws Exception {
        servidor.close();
        ChaveDeTeste.desligar();
    }

    @Test
    public void aBolha_dizQueConheceOEstouAqui() throws Exception {
        BolhaDaFila bolha = Robolectric.buildService(BolhaDaFila.class).create().get();
        ReflectionHelpers.setField(bolha, "base", "http://127.0.0.1:" + servidor.getLocalPort());
        ReflectionHelpers.setField(bolha, "comecou", System.currentTimeMillis());
        Thread t = new Thread(() -> ReflectionHelpers.callInstanceMethod(bolha, "perguntar"));
        t.start();
        String pedido = pedidos.poll(10, TimeUnit.SECONDS);
        t.join(5000);
        assertTrue("" + pedido, pedido != null && pedido.startsWith("GET /api/mod/fila HTTP"));
        assertTrue(pedido, pedido.contains("X-CriCri-Fila: 2\n"));
        bolha.onDestroy();
    }

    @Test
    public void aTelaInicialEANota_mandamOMesmoCabecalho() throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + servidor.getLocalPort() + "/api/mod/fila").openConnection();
        FilaBr.cabecalhos(c, "cbr_ChaveDeMentira123456");
        assertEquals("2", c.getRequestProperty("X-CriCri-Fila"));
        HttpURLConnection d = (HttpURLConnection) c.getURL().openConnection();
        FilaBr.contrato(d);
        assertEquals("2", d.getRequestProperty("X-CriCri-Fila"));
    }
}
