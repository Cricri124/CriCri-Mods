package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.R;
import dev.allofus.fusioncore.SelectorActivity;

/**
 * (06/12/2026) O Sábado CriCri no app: lê o GET /api/mod/sabado (formato da seção 7 do docs/SABADO-CRICRI.md do servidor), o
 * PARTICIPAR, o aviso do Android (uma vez ao vivo, uma vez a recompensa) e as telas. Fotos em fusionApp/build/telas/sabado-*.png.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-port-xhdpi",
        shadows = {ContaVisualDeTeste.FilaSemRede.class, ContaVisualDeTeste.TwitchSemRede.class, CentralDeAvisosTest.ServidorDeTeste.class,
                SabadoDoAppTest.SabadoDeTeste.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SabadoDoAppTest {
    private static final File TELAS = new File("build/telas");

    /** O exemplo do contrato, com o evento ao vivo. */
    static final String AO_VIVO = "{\"ligado\":true,\"agoraUtc\":\"2026-12-12T17:20:00.0000000+00:00\",\"evento\":{"
            + "\"id\":\"2026-12-12\",\"estado\":\"ativo\",\"tipo\":\"coletivo\",\"modelo\":\"mutirao\",\"nome\":\"Mutirão das Tarefas\","
            + "\"descricao\":\"A comunidade inteira junta tarefas feitas até bater a meta.\",\"inicioUtc\":\"2026-12-12T17:00:00.0000000+00:00\","
            + "\"fimUtc\":\"2026-12-12T20:00:00.0000000+00:00\",\"quando\":\"sábado 12/12 às 14h\",\"duracaoMin\":180,"
            + "\"objetivo\":\"5.000 tarefas\",\"meta\":5000,\"progresso\":1234,\"porcento\":24,\"participantes\":87,"
            + "\"partidasParaGanhar\":2,\"xp\":150,\"xpMeta\":100,"
            + "\"recompensas\":[{\"tipo\":\"titulo\",\"id\":\"sabado-mutirao\",\"nome\":\"Título Mutirão das Tarefas\",\"quantidade\":0,\"soComMeta\":false},"
            + "{\"tipo\":\"xp\",\"id\":\"xp\",\"nome\":\"XP extra\",\"quantidade\":100,\"soComMeta\":true}],"
            + "\"requisitos\":[\"2 partida(s) válida(s) até o fim, sem abandonar\",\"Conta verificada para receber\"],"
            + "\"comoParticipar\":\"é só jogar em qualquer sala até o fim\",\"precisaDoMod\":false,\"todaSalaConta\":true,"
            + "\"experimental\":false,\"ensaio\":false,\"origem\":\"automatico\"},"
            + "\"eu\":{\"partidas\":1,\"precisa\":2,\"cumpriu\":false,\"tarefas\":6},\"resumo\":null,\"proximaEmSeg\":30}";

    static String proximo() throws Exception {
        JSONObject j = new JSONObject(AO_VIVO);
        j.put("agoraUtc", "2026-12-10T15:00:00.0000000+00:00");
        JSONObject e = j.getJSONObject("evento");
        e.put("estado", "agendado").put("progresso", 0).put("porcento", 0).put("participantes", 0);
        j.getJSONObject("eu").put("partidas", 0);
        return j.toString();
    }

    static String resumo(boolean ganhou) throws Exception {
        JSONObject r = new JSONObject().put("id", "2026-12-12").put("nome", "Mutirão das Tarefas").put("fimUtc", "2026-12-12T20:00:00+00:00")
                .put("participantes", 140).put("partidas", 512).put("pico", 60).put("progresso", 5230).put("meta", 5000)
                .put("metaBatida", true).put("objetivo", "5.000 tarefas")
                .put("euGanhei", ganhou ? new org.json.JSONArray().put("Título Mutirão das Tarefas").put("XP extra") : new org.json.JSONArray());
        return new JSONObject().put("ligado", true).put("agoraUtc", "2026-12-13T12:00:00+00:00").put("evento", JSONObject.NULL)
                .put("resumo", r).put("proximaEmSeg", 300).toString();
    }

    /** O servidor dos testes. Sem corpo: {@code {"ligado":false}}. */
    @Implements(SabadoDoApp.class)
    public static class SabadoDeTeste {
        static String corpo;
        static String participar = "{\"modo\":\"entrar\",\"codigo\":\"QWERTY\"}";
        static int statusDoParticipar = 200;
        static int participou;

        @Implementation protected static void buscar(Context c, SabadoDoApp.Fim<SabadoDoApp.Leitura> fim) {
            SabadoDoApp.Leitura l = ChaveBr.ler(c) == null ? SabadoDoApp.ler(-1, null)
                    : SabadoDoApp.ler(200, corpo == null ? "{\"ligado\":false,\"proximaEmSeg\":300}" : corpo);
            new Handler(Looper.getMainLooper()).post(() -> fim.pronto(l));
        }

        @Implementation protected static void participar(Context c, SabadoDoApp.Fim<SabadoDoApp.Participar> fim) {
            participou++;
            SabadoDoApp.Participar p = SabadoDoApp.lerParticipar(statusDoParticipar, participar);
            new Handler(Looper.getMainLooper()).post(() -> fim.pronto(p));
        }

        static void limpar() {
            corpo = null;
            participar = "{\"modo\":\"entrar\",\"codigo\":\"QWERTY\"}";
            statusDoParticipar = 200;
            participou = 0;
        }
    }

    private Context ctx;

    @Before
    public void preparar() {
        ctx = ApplicationProvider.getApplicationContext();
        dev.allofus.fusioncore.BoasVindasActivity.marcarAceito(ctx);   // (06/12) as boas-vindas da 1a abertura nao entram na frente da tela testada
        TELAS.mkdirs();
        ModsRemotos.semRedeParaTeste = true;
        Atalho.marcarOferecido(ctx);
        Guia.marcarVisto(ctx);
        CentralDeAvisos.esquecer(ctx);
        SabadoDoApp.esquecer(ctx);
        SabadoDeTeste.limpar();
    }

    @After
    public void limpar() {
        ModsRemotos.semRedeParaTeste = false;
        SabadoDeTeste.limpar();
        ContaVisualDeTeste.limpar();
    }

    @Test
    public void leOEventoAoVivoDoContrato() {
        SabadoDoApp.Leitura l = SabadoDoApp.ler(200, AO_VIVO);
        assertTrue(l.ok());
        assertTrue(l.temAlgo());
        SabadoDoApp.Evento e = l.evento;
        assertNotNull(e);
        assertTrue(e.aoVivo());
        assertEquals("Mutirão das Tarefas", e.nome);
        assertEquals(5000, e.meta);
        assertEquals(24, e.porcento);
        assertEquals(87, e.participantes);
        assertEquals(2, e.recompensas.size());
        assertTrue(e.recompensas.get(1).soComMeta);
        assertEquals(2, e.requisitos.size());
        assertEquals(1, l.eu.partidas);
        assertEquals(2, l.eu.precisa);
        assertNull(l.resumo);
        // 17:20 do servidor; acaba às 20:00: 2 h 40 min (pela hora do servidor, não a do celular)
        long falta = l.faltaPara(e.fim);
        assertTrue(falta > 159 * 60_000L && falta <= 160 * 60_000L);
        assertEquals("2 h 40 min", SabadoDoApp.duracao(falta));

        // desligado, sem json, sem conta
        assertFalse(SabadoDoApp.ler(200, "{\"ligado\":false,\"proximaEmSeg\":300}").temAlgo());
        assertFalse(SabadoDoApp.ler(200, "não é json").ok());
        assertTrue(SabadoDoApp.ler(401, null).semConta());
        assertTrue(SabadoDoApp.ler(-1, null).semConta());
        // evento que veio com o ligado falso não aparece
        assertNull(SabadoDoApp.ler(200, AO_VIVO.replace("\"ligado\":true", "\"ligado\":false")).evento);
    }

    @Test
    public void horaDoDotNetEDuracao() {
        long utc = SabadoDoApp.instante("2026-12-12T17:00:00.0000000+00:00");
        assertEquals(utc, SabadoDoApp.instante("2026-12-12T14:00:00.0000000-03:00"));
        assertEquals(utc, SabadoDoApp.instante("2026-12-12T17:00:00Z"));
        assertEquals(utc, SabadoDoApp.instante("2026-12-12T17:00:00"));
        assertEquals(-1, SabadoDoApp.instante(""));
        assertEquals(-1, SabadoDoApp.instante("amanhã"));
        assertEquals(-1, SabadoDoApp.instante("2026-12-12T17:00:00+0x:00"));
        assertEquals("1 min", SabadoDoApp.duracao(1));
        assertEquals("45 min", SabadoDoApp.duracao(45 * 60_000L));
        assertEquals("3 h", SabadoDoApp.duracao(3 * 3_600_000L));
        assertEquals("2 d 2 h", SabadoDoApp.duracao(50 * 3_600_000L));
    }

    @Test
    public void respostasDoParticipar() {
        SabadoDoApp.Participar p = SabadoDoApp.lerParticipar(200, "{\"modo\":\"entrar\",\"codigo\":\"ABCDEF\"}");
        assertEquals("entrar", p.modo);
        assertEquals("ABCDEF", p.codigo);
        // código esquisito não vira sala
        assertEquals("sem-rede", SabadoDoApp.lerParticipar(200, "{\"modo\":\"entrar\",\"codigo\":\"ab<script>\"}").modo);
        assertEquals("ja-esta", SabadoDoApp.lerParticipar(200, "{\"modo\":\"ja-esta\"}").modo);
        SabadoDoApp.Participar semSala = SabadoDoApp.lerParticipar(409, "{\"motivo\":\"sem-sala\",\"texto\":\"o host liga o evento na sala\"}");
        assertEquals("sem-sala", semSala.modo);
        assertEquals("o host liga o evento na sala", semSala.texto);
        assertEquals("gravacao", SabadoDoApp.lerParticipar(409, "{\"motivo\":\"gravacao\"}").modo);
        assertEquals("sem-evento", SabadoDoApp.lerParticipar(409, "{\"motivo\":\"sem-evento\"}").modo);
        assertEquals("sem-conta", SabadoDoApp.lerParticipar(401, "").modo);
        assertEquals("sem-rede", SabadoDoApp.lerParticipar(502, "<html>").modo);
    }

    @Test
    public void avisoNoCelularUmaVezAoVivoEUmaVezAoGanhar() throws Exception {
        SabadoDoApp.Leitura aoVivo = SabadoDoApp.ler(200, AO_VIVO);
        String[] a = SabadoDoApp.paraAvisar(ctx, aoVivo);
        assertNotNull(a);
        assertEquals("Sábado CriCri ao vivo: Mutirão das Tarefas", a[0]);
        assertNull(SabadoDoApp.paraAvisar(ctx, aoVivo));                       // uma vez só
        assertNull(SabadoDoApp.paraAvisar(ctx, SabadoDoApp.ler(200, proximo())));  // agendado não avisa

        // ensaio nunca
        SabadoDoApp.esquecer(ctx);
        JSONObject ensaio = new JSONObject(AO_VIVO);
        ensaio.getJSONObject("evento").put("ensaio", true);
        assertNull(SabadoDoApp.paraAvisar(ctx, SabadoDoApp.ler(200, ensaio.toString())));

        // resumo: só com recompensa, uma vez; visto na tela, não avisa
        assertNull(SabadoDoApp.paraAvisar(ctx, SabadoDoApp.ler(200, resumo(false))));
        SabadoDoApp.Leitura ganhou = SabadoDoApp.ler(200, resumo(true));
        String[] g = SabadoDoApp.paraAvisar(ctx, ganhou);
        assertEquals("Você ganhou no Sábado CriCri", g[0]);
        assertEquals("Título Mutirão das Tarefas, XP extra", g[1]);
        assertNull(SabadoDoApp.paraAvisar(ctx, ganhou));
        SabadoDoApp.esquecer(ctx);
        SabadoDoApp.resumoVisto(ctx, ganhou.resumo);
        assertNull(SabadoDoApp.paraAvisar(ctx, ganhou));

        // a notificação de verdade, no canal da central
        SabadoDoApp.esquecer(ctx);
        SabadoDoApp.avisarNoAndroid(ctx, aoVivo);
        android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        org.robolectric.shadows.ShadowNotificationManager sombra = org.robolectric.shadow.api.Shadow.extract(nm);
        android.app.Notification n = sombra.getNotification(SabadoDoApp.ID_DO_AVISO);
        assertNotNull(n);
        assertEquals("Sábado CriCri ao vivo: Mutirão das Tarefas", n.extras.getString(android.app.Notification.EXTRA_TITLE));
        assertEquals("cricri_avisos", n.getChannelId());

        // "no celular" desligado na central: nada
        SabadoDoApp.fecharNoAndroid(ctx);
        SabadoDoApp.esquecer(ctx);
        CentralDeAvisos.mudarNoCelular(ctx, false);
        SabadoDoApp.avisarNoAndroid(ctx, aoVivo);
        assertNull(sombra.getNotification(SabadoDoApp.ID_DO_AVISO));
    }

    @Test
    public void naCentralOCartaoLevaAoSabadoEOParticiparDaOCodigo() {
        ContaVisualDeTeste.guardar(ctx);
        SabadoDeTeste.corpo = AO_VIVO;
        Activity tela = Robolectric.buildActivity(SelectorActivity.class).setup().get();
        esperar(600);
        tela.findViewById(R.id.avisos_button).performClick();
        esperar(200);
        BottomSheetDialog central = (BottomSheetDialog) ShadowDialog.getLatestDialog();
        View cartao = central.findViewById(R.id.avisos_sabado);
        assertEquals(View.VISIBLE, cartao.getVisibility());
        assertEquals("Mutirão das Tarefas", texto(central, R.id.avisos_sabado_titulo));
        assertEquals(ctx.getString(R.string.sabado_cartao_ao_vivo), texto(central, R.id.avisos_sabado_linha));
        foto(central.getWindow().getDecorView(), "sabado-0-cartao-na-central");

        cartao.performClick();
        esperar(200);
        assertFalse(central.isShowing());
        BottomSheetDialog folha = (BottomSheetDialog) ShadowDialog.getLatestDialog();
        assertEquals(ctx.getString(R.string.sabado_ao_vivo), texto(folha, R.id.sabado_estado));
        assertEquals("Mutirão das Tarefas", texto(folha, R.id.sabado_nome));
        assertTrue(texto(folha, R.id.sabado_sub).startsWith("Acaba em "));
        assertTrue(texto(folha, R.id.sabado_meta).contains("1.234 de 5.000 (24%) · 87 jogando"));
        View participar = folha.findViewById(R.id.sabado_participar);
        assertEquals(View.VISIBLE, participar.getVisibility());
        foto(folha.getWindow().getDecorView(), "sabado-1-ao-vivo");

        participar.performClick();
        esperar(200);
        assertEquals(1, SabadoDeTeste.participou);
        Dialog sala = ShadowDialog.getLatestDialog();
        assertTrue(sala instanceof androidx.appcompat.app.AlertDialog);
        foto(sala.getWindow().getDecorView(), "sabado-2-codigo-da-sala");
        ((androidx.appcompat.app.AlertDialog) sala).getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        esperar(100);
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        assertEquals("QWERTY", cm.getPrimaryClip().getItemAt(0).getText().toString());
    }

    @Test
    public void recusasDoParticiparViramTextoClaro() {
        ContaVisualDeTeste.guardar(ctx);
        Activity tela = Robolectric.buildActivity(SelectorActivity.class).setup().get();
        esperar(600);
        TelaDoSabado t = TelaDoSabado.abrir(tela, d -> { });
        t.mostrar(SabadoDoApp.ler(200, AO_VIVO));
        t.responder(SabadoDoApp.lerParticipar(409, "{\"motivo\":\"sem-sala\",\"texto\":\"o host liga o Sábado na sala com /sabado\"}"));
        esperar(100);
        Dialog d = ShadowDialog.getLatestDialog();
        TextView msg = d.findViewById(android.R.id.message);
        assertEquals(ctx.getString(R.string.sabado_sem_sala) + "\nO host liga o Sábado na sala com /sabado.", msg.getText().toString());
        d.dismiss();
        t.responder(SabadoDoApp.lerParticipar(409, "{\"motivo\":\"gravacao\"}"));
        esperar(100);
        msg = ShadowDialog.getLatestDialog().findViewById(android.R.id.message);
        assertEquals(ctx.getString(R.string.sabado_gravacao), msg.getText().toString());
        // o código nunca aparece no modo gravação
        assertFalse(msg.getText().toString().matches(".*[A-Z]{6}.*"));
    }

    @Test
    public void oProximoEOResumoNaTela() throws Exception {
        ContaVisualDeTeste.guardar(ctx);
        Activity tela = Robolectric.buildActivity(SelectorActivity.class).setup().get();
        esperar(600);
        TelaDoSabado t = TelaDoSabado.abrir(tela, d -> { });
        esperar(100);
        t.mostrar(SabadoDoApp.ler(200, proximo()));
        esperar(100);
        BottomSheetDialog folha = t.folha();
        assertEquals(ctx.getString(R.string.sabado_proximo), texto(folha, R.id.sabado_estado));
        assertTrue(texto(folha, R.id.sabado_sub).startsWith("Começa em 2 d 2 h · sábado 12/12 às 14h"));
        assertEquals(View.GONE, folha.findViewById(R.id.sabado_participar).getVisibility());   // só ao vivo
        foto(folha.getWindow().getDecorView(), "sabado-3-proximo");

        SabadoDoApp.Leitura r = SabadoDoApp.ler(200, resumo(true));
        t.mostrar(r);
        esperar(100);
        assertEquals(ctx.getString(R.string.sabado_terminado), texto(folha, R.id.sabado_estado));
        assertTrue(texto(folha, R.id.sabado_sub).contains("bateu a meta: 5.230 de 5.000"));
        foto(folha.getWindow().getDecorView(), "sabado-4-resumo-ganhou");
        // visto na tela: não vira aviso depois
        assertNull(SabadoDoApp.paraAvisar(ctx, r));

        t.mostrar(SabadoDoApp.ler(-1, null));
        assertEquals(ctx.getString(R.string.sabado_sem_conta), texto(folha, R.id.sabado_sub));
        t.mostrar(SabadoDoApp.ler(200, "{\"ligado\":false}"));
        assertEquals(ctx.getString(R.string.sabado_nada), texto(folha, R.id.sabado_sub));
    }

    private static String texto(BottomSheetDialog folha, int id) {
        return ((TextView) folha.findViewById(id)).getText().toString();
    }

    private static void esperar(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    private static void foto(View raiz, String nome) {
        try {
            if (raiz.getWidth() == 0 || raiz.getHeight() == 0) {
                int largura = raiz.getResources().getDisplayMetrics().widthPixels;
                raiz.measure(View.MeasureSpec.makeMeasureSpec(largura, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                raiz.layout(0, 0, raiz.getMeasuredWidth(), raiz.getMeasuredHeight());
            }
            Bitmap b = Bitmap.createBitmap(raiz.getWidth(), raiz.getHeight(), Bitmap.Config.ARGB_8888);
            raiz.draw(new Canvas(b));
            try (FileOutputStream out = new FileOutputStream(new File(TELAS, nome + ".png"))) {
                assertTrue("não gravou a tela " + nome, b.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
            b.recycle();
        } catch (Exception e) {
            throw new AssertionError("foto " + nome, e);
        }
    }
}
