package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import org.json.JSONArray;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.BuildConfig;
import dev.allofus.fusioncore.R;
import dev.allofus.fusioncore.SelectorActivity;

/**
 * (06/12/2026) A central de notificações: lê a /api/mod/avisos do servidor (a mesma do mod), guarda no aparelho o que já foi lido,
 * filtra por tipo, leva ao lugar certo e muda quais tipos chegam. Fotos em fusionApp/build/telas/avisos-*.png.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-port-xhdpi",
        shadows = {ContaVisualDeTeste.FilaSemRede.class, CentralDeAvisosTest.ServidorDeTeste.class,
                SabadoDoAppTest.SabadoDeTeste.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CentralDeAvisosTest {
    private static final File TELAS = new File("build/telas");

    /** Como o servidor responde (SiteDaApiDoModAvisos.AvisosNoMod): textos fictícios. */
    static final String RESPOSTA = "{\"gravando\":true,\"avisos\":["
            + "{\"n\":41,\"tipo\":\"suporte\",\"rotulo\":\"suporte respondido\",\"particular\":true,"
            + "\"texto\":\"A equipe respondeu o seu pedido de suporte: a sua conta foi conferida e está tudo certo.\",\"hora\":\"há 5 min\",\"onde\":\"chegou no chat do jogo\"},"
            + "{\"n\":40,\"tipo\":\"amigo\",\"rotulo\":\"amigos (pedidos, sala pública, quem chegou)\",\"particular\":false,"
            + "\"texto\":\"Bia quer ser sua amiga no CRICRI BR.\",\"hora\":\"há 2 h\",\"onde\":\"chega no chat quando você entrar numa sala\"},"
            + "{\"n\":37,\"tipo\":\"amigo\",\"rotulo\":\"amigos (pedidos, sala pública, quem chegou)\",\"particular\":false,"
            + "\"texto\":\"Leo abriu uma sala pública: ABCDEF.\",\"hora\":\"ontem\",\"onde\":\"chegou no chat do jogo\"},"
            + "{\"n\":-1,\"tipo\":\"amigo\",\"rotulo\":\"x\",\"texto\":\"sem número\"},"
            + "{\"n\":5,\"tipo\":\"\",\"rotulo\":\"x\",\"texto\":\"sem tipo\"},"
            + "{\"n\":6,\"tipo\":\"rank\",\"rotulo\":\"rank\",\"texto\":\"   \"}"
            + "],\"tipos\":["
            + "{\"nome\":\"suporte\",\"rotulo\":\"suporte respondido\",\"ligado\":true,\"sempre\":false},"
            + "{\"nome\":\"punicao\",\"rotulo\":\"aviso ou punição da equipe\",\"ligado\":true,\"sempre\":true},"
            + "{\"nome\":\"rank\",\"rotulo\":\"rank (subiu, top 10, semana)\",\"ligado\":false,\"sempre\":false}"
            + "],\"suporte\":{\"respondidos\":1,\"abertos\":0}}";

    /** O servidor dos testes: a GET devolve {@link #RESPOSTA}; a POST liga/desliga o tipo e devolve o corpo novo. */
    @Implements(CentralDeAvisos.class)
    public static class ServidorDeTeste {
        static String corpo = RESPOSTA;
        static final List<String> mudancas = new ArrayList<>();

        @Implementation protected static void buscar(Context c, CentralDeAvisos.Fim<CentralDeAvisos.Leitura> fim) {
            CentralDeAvisos.Leitura l = ChaveBr.ler(c) == null ? CentralDeAvisos.ler(-1, null) : CentralDeAvisos.ler(200, corpo);
            new Handler(Looper.getMainLooper()).post(() -> fim.pronto(l));
        }

        @Implementation protected static void mudarTipo(Context c, String tipo, boolean ligado, CentralDeAvisos.Fim<CentralDeAvisos.Leitura> fim) {
            mudancas.add(tipo + "=" + ligado);
            try {
                JSONObject j = new JSONObject(corpo);
                JSONArray tipos = j.getJSONArray("tipos");
                for (int i = 0; i < tipos.length(); i++) {
                    if (tipos.getJSONObject(i).getString("nome").equals(tipo)) tipos.getJSONObject(i).put("ligado", ligado);
                }
                corpo = j.toString();
            } catch (org.json.JSONException e) {
                throw new AssertionError(e);
            }
            CentralDeAvisos.Leitura l = CentralDeAvisos.ler(200, corpo);
            new Handler(Looper.getMainLooper()).post(() -> fim.pronto(l));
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
        ServidorDeTeste.corpo = RESPOSTA;
        ServidorDeTeste.mudancas.clear();
        SabadoDoAppTest.SabadoDeTeste.limpar();
    }

    @After
    public void limpar() {
        ModsRemotos.semRedeParaTeste = false;
        ContaVisualDeTeste.limpar();
    }

    @Test
    public void leOsAvisosEOsTiposEIgnoraOQueNaoPresta() {
        CentralDeAvisos.Leitura l = CentralDeAvisos.ler(200, RESPOSTA);
        assertTrue(l.ok());
        assertTrue(l.gravando);
        assertEquals(3, l.avisos.size());
        assertEquals(41, l.avisos.get(0).n);
        assertTrue(l.avisos.get(0).particular);
        assertEquals("amigo", l.avisos.get(1).tipo);
        assertEquals(3, l.tipos.size());
        assertTrue(l.tipos.get(1).sempre);
        assertEquals(1, l.suporteRespondidos);

        assertFalse(CentralDeAvisos.ler(200, "não é json").ok());
        assertTrue(CentralDeAvisos.ler(401, null).semConta());
        assertTrue(CentralDeAvisos.ler(200, "{}").avisos.isEmpty());
    }

    @Test
    public void oQueFoiLidoFicaNoAparelho() {
        List<CentralDeAvisos.Aviso> avisos = CentralDeAvisos.ler(200, RESPOSTA).avisos;
        assertEquals(3, CentralDeAvisos.naoLidas(ctx, avisos));
        CentralDeAvisos.marcarLida(ctx, 40);
        assertTrue(CentralDeAvisos.lida(ctx, 40));
        assertEquals(2, CentralDeAvisos.naoLidas(ctx, avisos));
        CentralDeAvisos.marcarTodas(ctx, avisos);
        assertEquals(0, CentralDeAvisos.naoLidas(ctx, avisos));
        CentralDeAvisos.esquecer(ctx);
        assertEquals(3, CentralDeAvisos.naoLidas(ctx, avisos));

        // guarda só os mais novos
        for (long n = 1; n <= CentralDeAvisos.MAX_LIDAS + 10; n++) CentralDeAvisos.marcarLida(ctx, n);
        assertFalse(CentralDeAvisos.lida(ctx, 1));
        assertTrue(CentralDeAvisos.lida(ctx, CentralDeAvisos.MAX_LIDAS + 10));
    }

    @Test
    public void naBarraDoCelularSoOQueENovoLigadoESemParticular() throws Exception {
        CentralDeAvisos.Leitura antes = CentralDeAvisos.ler(200, RESPOSTA);
        // a primeira vez só marca até onde já chegou
        assertTrue(CentralDeAvisos.paraAvisar(ctx, antes).isEmpty());
        assertTrue(CentralDeAvisos.paraAvisar(ctx, antes).isEmpty());

        JSONObject j = new JSONObject(RESPOSTA);
        JSONArray avisos = j.getJSONArray("avisos");
        avisos.put(new JSONObject().put("n", 43).put("tipo", "suporte").put("rotulo", "suporte respondido").put("particular", true)
                .put("texto", "Texto particular que não pode ir para a barra.").put("hora", "agora").put("onde", ""));
        avisos.put(new JSONObject().put("n", 42).put("tipo", "amigo").put("rotulo", "amigos (pedidos)").put("particular", false)
                .put("texto", "Leo quer ser seu amigo.").put("hora", "agora").put("onde", ""));
        CentralDeAvisos.Leitura depois = CentralDeAvisos.ler(200, j.toString());
        List<CentralDeAvisos.Aviso> novos = CentralDeAvisos.paraAvisar(ctx, depois);
        // o "amigo" não está entre os tipos ligados desta resposta: só o suporte
        assertEquals(1, novos.size());
        assertEquals(43, novos.get(0).n);
        String[] barra = CentralDeAvisos.textoDaBarra(depois, novos);
        assertEquals("Suporte respondido", barra[0]);
        assertEquals("Toque para ver no CriCri Mods.", barra[1]);
        assertTrue(CentralDeAvisos.paraAvisar(ctx, depois).isEmpty());   // já avisado

        // vários: só os tipos; nunca o texto
        String[] varios = CentralDeAvisos.textoDaBarra(depois, depois.avisos.subList(0, 2));
        assertEquals("2 avisos novos no CRICRI BR", varios[0]);
        assertFalse(varios[1].contains("Bia"));

        // a notificação de verdade
        j.getJSONArray("avisos").put(new JSONObject().put("n", 44).put("tipo", "suporte").put("rotulo", "suporte respondido")
                .put("particular", false).put("texto", "Resposta pública.").put("hora", "agora").put("onde", ""));
        j.put("gravando", false);
        CentralDeAvisos.avisarNoAndroid(ctx, CentralDeAvisos.ler(200, j.toString()));
        android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        android.app.Notification n = ((org.robolectric.shadows.ShadowNotificationManager) org.robolectric.shadow.api.Shadow.extract(nm)).getAllNotifications().get(0);
        // (24/12, folha do suporte) o suporte tem o aviso dele, sem o assunto nem o texto: quem está do lado não lê
        assertEquals("A equipe respondeu você", n.extras.getString(android.app.Notification.EXTRA_TITLE));
        assertEquals("Toque para ler no app.", n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString());
        assertEquals("cricri_avisos", n.getChannelId());

        // desligado na central: nada
        CentralDeAvisos.mudarNoCelular(ctx, false);
        j.getJSONArray("avisos").put(new JSONObject().put("n", 45).put("tipo", "suporte").put("rotulo", "suporte respondido")
                .put("particular", false).put("texto", "Mais uma.").put("hora", "agora").put("onde", ""));
        assertTrue(CentralDeAvisos.paraAvisar(ctx, CentralDeAvisos.ler(200, j.toString())).isEmpty());
    }

    /** A notificação que o Android mostra quando chega um "suporte respondido" com este texto. */
    public static android.app.Notification notificacaoDoSuporte(Context ctx, String texto) throws Exception {
        CentralDeAvisos.esquecer(ctx);
        CentralDeAvisos.paraAvisar(ctx, CentralDeAvisos.ler(200, RESPOSTA));   // a primeira vez só marca
        JSONObject j = new JSONObject(RESPOSTA).put("gravando", false);
        j.getJSONArray("avisos").put(new JSONObject().put("n", 90).put("tipo", "suporte").put("rotulo", "suporte respondido")
                .put("particular", false).put("texto", texto).put("hora", "agora").put("onde", ""));
        CentralDeAvisos.avisarNoAndroid(ctx, CentralDeAvisos.ler(200, j.toString()));
        android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        List<android.app.Notification> todas = ((org.robolectric.shadows.ShadowNotificationManager) org.robolectric.shadow.api.Shadow.extract(nm)).getAllNotifications();
        assertEquals(1, todas.size());
        return todas.get(0);
    }

    /** O suporte e um aviso comum na mesma busca: duas notificações, cada uma com o seu toque. */
    @Test
    public void suporteEOutroAviso_saoDuasNotificacoes() throws Exception {
        CentralDeAvisos.paraAvisar(ctx, CentralDeAvisos.ler(200, RESPOSTA));
        JSONObject j = new JSONObject(RESPOSTA).put("gravando", false);
        String outro = null;
        for (int i = 0; i < j.getJSONArray("tipos").length(); i++) {
            JSONObject t = j.getJSONArray("tipos").getJSONObject(i);
            if (t.getBoolean("ligado") && !t.getString("nome").equals("suporte")) outro = t.getString("nome");
        }
        assertNotNull("a resposta de teste tem outro tipo ligado", outro);
        j.getJSONArray("avisos").put(new JSONObject().put("n", 90).put("tipo", "suporte").put("rotulo", "suporte respondido").put("particular", false)
                .put("texto", "Assunto secreto").put("hora", "agora").put("onde", ""));
        j.getJSONArray("avisos").put(new JSONObject().put("n", 91).put("tipo", outro).put("rotulo", outro).put("particular", false)
                .put("texto", "Aviso comum.").put("hora", "agora").put("onde", ""));
        CentralDeAvisos.avisarNoAndroid(ctx, CentralDeAvisos.ler(200, j.toString()));
        android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        org.robolectric.shadows.ShadowNotificationManager s = org.robolectric.shadow.api.Shadow.extract(nm);
        assertEquals(2, s.size());
        for (android.app.Notification n : s.getAllNotifications()) assertFalse(String.valueOf(n.extras).contains("Assunto secreto"));
        CentralDeAvisos.suporteLido(ctx);
        assertEquals("leu a conversa: só a do suporte sai", 1, s.size());
    }

    @Test
    public void cadaTipoLevaAoLugarCerto() {
        assertEquals("(24/12) no app, não mais no site", CentralDeAvisos.NO_APP_SUPORTE, CentralDeAvisos.destino("suporte"));
        assertEquals("/conta", CentralDeAvisos.destino("punicao"));
        assertEquals("/conta", CentralDeAvisos.destino("denuncia"));
        assertEquals("/amigo", CentralDeAvisos.destino("amigo"));
        assertEquals("/ranking", CentralDeAvisos.destino("rank"));
        assertEquals(CentralDeAvisos.NO_APP_CONTA, CentralDeAvisos.destino("verificar"));
        assertEquals("/notificacoes", CentralDeAvisos.destino("tipo-que-o-app-nao-conhece"));
        assertEquals("/notificacoes", CentralDeAvisos.destino(null));
        assertEquals("amigos", TelaDaCentral.curto("amigos (pedidos, sala pública, quem chegou)"));
    }

    @Test
    public void aCentralNaTela() {
        ContaVisualDeTeste.guardar(ctx);
        Activity tela = Robolectric.buildActivity(SelectorActivity.class).setup().get();
        esperar(600);

        // o sino conta os 3 novos
        TextView contagem = tela.findViewById(R.id.avisos_contagem);
        assertEquals(View.VISIBLE, contagem.getVisibility());
        assertEquals("3", contagem.getText().toString());
        foto(tela.getWindow().getDecorView(), "avisos-0-sino");

        tela.findViewById(R.id.avisos_button).performClick();
        esperar(200);
        BottomSheetDialog folha = (BottomSheetDialog) ShadowDialog.getLatestDialog();
        assertNotNull(folha);
        LinearLayout lista = folha.findViewById(R.id.avisos_lista);
        assertEquals(3, lista.getChildCount());
        assertEquals(ctx.getResources().getQuantityString(R.plurals.avisos_novos, 3, 3), texto(folha, R.id.avisos_sub));
        // particular com o modo gravação: escondido até tocar
        assertEquals(ctx.getString(R.string.avisos_particular_escondido), textoDoItem(lista, 0));
        assertEquals("amigos", ((TextView) lista.getChildAt(1).findViewById(R.id.aviso_tipo)).getText().toString());
        foto(folha.getWindow().getDecorView(), "avisos-1-lista");

        lista.getChildAt(0).performClick();
        esperar(100);
        lista = folha.findViewById(R.id.avisos_lista);
        assertTrue(textoDoItem(lista, 0).startsWith("A equipe respondeu"));
        assertEquals(View.INVISIBLE, lista.getChildAt(0).findViewById(R.id.aviso_novo).getVisibility());

        // filtro: só amigos
        ChipGroup filtros = folha.findViewById(R.id.avisos_filtros);
        assertEquals(3, filtros.getChildCount());   // Todos, suporte, amigos
        filtros.getChildAt(2).performClick();
        esperar(100);
        assertEquals(2, ((LinearLayout) folha.findViewById(R.id.avisos_lista)).getChildCount());
        foto(folha.getWindow().getDecorView(), "avisos-2-filtro-amigos");

        // quais tipos chegam: a obrigatória não desliga; ligar o rank vai ao servidor
        LinearLayout tipos = folha.findViewById(R.id.avisos_tipos);
        assertEquals(3, tipos.getChildCount());
        MaterialSwitch punicao = (MaterialSwitch) tipos.getChildAt(1);
        assertFalse(punicao.isEnabled());
        assertTrue(punicao.isChecked());
        MaterialSwitch rank = (MaterialSwitch) tipos.getChildAt(2);
        assertFalse(rank.isChecked());
        rank.performClick();
        esperar(100);
        assertEquals("[rank=true]", ServidorDeTeste.mudancas.toString());
        assertTrue(((MaterialSwitch) ((ViewGroup) folha.findViewById(R.id.avisos_tipos)).getChildAt(2)).isChecked());
        foto(folha.getWindow().getDecorView(), "avisos-3-tipos");

        // tocar num aviso de amigo: marca lido e abre a página de amigos do site
        LinearLayout soAmigos = folha.findViewById(R.id.avisos_lista);
        soAmigos.getChildAt(0).performClick();
        esperar(100);
        Intent aberta = ((org.robolectric.shadows.ShadowActivity) org.robolectric.shadow.api.Shadow.extract(tela)).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, aberta.getAction());
        assertEquals(BuildConfig.SITE_URL + "/amigo", aberta.getDataString());
        assertFalse(folha.isShowing());
        assertEquals("1", contagem.getText().toString());   // 41 e 40 lidos, falta o 37
    }

    @Test
    public void semContaExplicaEDaOCaminho() {
        Activity tela = Robolectric.buildActivity(SelectorActivity.class).setup().get();
        esperar(600);
        assertEquals(View.GONE, tela.findViewById(R.id.avisos_contagem).getVisibility());
        tela.findViewById(R.id.avisos_button).performClick();
        esperar(200);
        BottomSheetDialog folha = (BottomSheetDialog) ShadowDialog.getLatestDialog();
        assertEquals(ctx.getString(R.string.avisos_sem_conta), texto(folha, R.id.avisos_sub));
        View ligar = folha.findViewById(R.id.avisos_acao);
        assertEquals(View.VISIBLE, ligar.getVisibility());
        foto(folha.getWindow().getDecorView(), "avisos-4-sem-conta");
        ligar.performClick();
        esperar(100);
        assertTrue(((com.google.android.material.button.MaterialButtonToggleGroup) tela.findViewById(R.id.navegacao)).getCheckedButtonId() == R.id.nav_conta);
    }

    private static String texto(BottomSheetDialog folha, int id) {
        return ((TextView) folha.findViewById(id)).getText().toString();
    }

    private static String textoDoItem(LinearLayout lista, int i) {
        return ((TextView) lista.getChildAt(i).findViewById(R.id.aviso_texto)).getText().toString();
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
