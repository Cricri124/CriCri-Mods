package dev.allofus.fusioncore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Calendar;
import java.util.concurrent.TimeUnit;

import dev.allofus.fusioncore.inicio.EstadoDoInicio.AvisoDaFila;
import dev.allofus.fusioncore.inicio.EstadoDoInicio.Situacao;
import dev.allofus.fusioncore.tools.CentralDeAvisosTest;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio;
import dev.allofus.fusioncore.tools.ContaVisualDeTeste;
import dev.allofus.fusioncore.tools.FilaDeTeste;
import dev.allofus.fusioncore.tools.SuporteBr;
import dev.allofus.fusioncore.tools.SuporteDeTeste;

/**
 * (24/12, folhas 1 e 2 aprovadas pelo CriCri) Suporte, suspensão e pedido de revisão dentro do app: cada tela, cada estado, o que vai e o que
 * não vai para a equipe. As fotos vão para build/telas/suporte-CANAL; as "igual-*" têm o tamanho do desenho (540 px dele = 393 dp).
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 35, qualifiers = "w393dp-h791dp-port-440dpi",
        shadows = {FilaDeTeste.SemRede.class, CentralDeAvisosTest.ServidorDeTeste.class, SuporteDeTeste.Servidor.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SuporteNoAppTest {
    private static final String PEQUENO = "w320dp-h568dp-port-xhdpi", DEITADO = "w820dp-h310dp-land-xhdpi", PEQUENO_DEITADO = "w568dp-h320dp-land-xhdpi";
    private static final long HORA = 3600_000L, DIA = 24 * HORA;
    private static final String TELA_PRETA = "Toco na sala e aparece uma tela preta. Já fechei e abri de novo.";
    private static final String BRINCANDO = "Eu estava brincando com meu amigo. Ele joga comigo todo dia.";
    private static final File TELAS = new File("build/telas/suporte-" + BuildConfig.CANAL);

    private final TelaInicialTest base = new TelaInicialTest();
    private Context ctx;

    @Before
    public void preparar() throws Exception {
        ctx = base.ctx = ApplicationProvider.getApplicationContext();
        base.preparar();
        TELAS.mkdirs();
        org.robolectric.shadows.ShadowBuild.setManufacturer("Marca");
        org.robolectric.shadows.ShadowBuild.setModel("Celular Teste");
        base.instalarJogo();
        base.entrou(3600);
        ContaVisualDeTeste.guardar(ctx);
        base.seteMods();
        ctx.getSharedPreferences("cricri_tutorial", Context.MODE_PRIVATE).edit().putBoolean("visto", true).commit();   // fino, como no desenho
        SuporteDeTeste.ligar(ctx);
        ShadowLog.clear();
    }

    @After
    public void limpar() {
        SuporteDeTeste.desligar(ctx);
        base.limpar();
    }

    // ------------------------------------------------------------------ a primeira tela

    @Test public void inicio_falarComAEquipe_eAsRespostas() {
        SelectorActivity tela = inicio();
        assertEquals(Situacao.PRONTO, tela.inicio.estado().situacao);
        assertEquals(View.VISIBLE, tela.findViewById(R.id.inicio_equipe).getVisibility());
        assertEquals("sem resposta, sem etiqueta", View.GONE, tela.findViewById(R.id.inicio_equipe_numero).getVisibility());
        tela.findViewById(R.id.inicio_equipe).performClick();
        assertEquals(SuporteActivity.class.getName(), aberta(tela).getComponent().getClassName());
        tela.finish();

        respondida("P1");
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(null, null, null, 1);
        SuporteDeTeste.passouOMinuto(ctx);
        tela = inicio();
        assertEquals("1 resposta", TelaInicialTest.texto(tela, R.id.inicio_equipe_numero));
        conferir(tela, "igual-s1");
        assertEquals("Falar com a equipe, 1 resposta", TelaInicialTest.rotulo(tela, R.id.inicio_equipe));
        assertEquals("continua TUDO PRONTO", Situacao.PRONTO, tela.inicio.estado().situacao);

        // leu a conversa: a etiqueta sai sem esperar o servidor
        SuporteConversaActivity conversa = conversa("P1");
        conversa.finish();
        tela.finish();
        assertEquals(View.GONE, inicio().findViewById(R.id.inicio_equipe_numero).getVisibility());
    }

    @Test @Config(qualifiers = DEITADO)
    public void inicio_deitado_aEquipeMoraEmMaisOpcoes_eSobeComAResposta() {
        SelectorActivity tela = inicio();
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_equipe).getVisibility());
        tela.findViewById(R.id.inicio_mais).performClick();
        TelaInicialTest.esperar();
        assertEquals(View.VISIBLE, tela.findViewById(R.id.inicio_op_equipe).getVisibility());
        conferir(tela, "deitado-inicio-mais");
        tela.findViewById(R.id.inicio_op_equipe).performClick();
        assertEquals(SuporteActivity.class.getName(), aberta(tela).getComponent().getClassName());
        tela.finish();
        respondida("P1");
        respondida("P2");
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(null, null, null, 2);
        SuporteDeTeste.passouOMinuto(ctx);
        tela = inicio();
        assertEquals(View.VISIBLE, tela.findViewById(R.id.inicio_equipe).getVisibility());
        assertEquals("2 respostas", TelaInicialTest.texto(tela, R.id.inicio_equipe_numero));
        conferir(tela, "deitado-inicio-respostas");
    }

    // ------------------------------------------------------------------ suspenso, banido, sem chat, livre

    @Test public void suspenso_aJanelaVermelha_eOJogarContinua() {
        suspenso();
        SelectorActivity tela = inicio();
        assertEquals(Situacao.SUSPENSO, tela.inicio.estado().situacao);
        assertEquals("SUSPENSO DO CRICRI BR", limpo(tela, R.id.inicio_castigo_titulo));
        assertEquals("Você volta em", TelaInicialTest.texto(tela, R.id.inicio_castigo_rotulo));
        assertEquals("2 dias e 5 horas", TelaInicialTest.texto(tela, R.id.inicio_castigo_falta));
        assertEquals("VER O MOTIVO", TelaInicialTest.texto(tela, R.id.inicio_castigo_botao));
        assertEquals("Foi um engano? Dá para pedir revisão.", TelaInicialTest.texto(tela, R.id.inicio_castigo_legenda));
        assertEquals("Os outros servidores continuam abertos", TelaInicialTest.texto(tela, R.id.inicio_legenda));
        for (int id : new int[] { R.id.inicio_titulo, R.id.inicio_texto, R.id.inicio_luzes }) assertEquals(View.GONE, tela.findViewById(id).getVisibility());
        conferir(tela, "igual-a1");
        TelaInicialTest.assertInteiro(tela, R.id.inicio_jogar);
        TelaInicialTest.assertInteiro(tela, R.id.inicio_castigo_botao);
        TelaInicialTest.assertInteiro(tela, R.id.inicio_equipe);

        TelaInicialTest.esquecerIntents(tela);
        tela.findViewById(R.id.inicio_jogar).performClick();
        TelaInicialTest.esperar();
        assertTrue("o JOGAR abre o jogo do mesmo jeito", TelaInicialTest.abriuOJogo(tela));
        TelaInicialTest.esquecerIntents(tela);
        tela.findViewById(R.id.inicio_castigo_botao).performClick();
        assertEquals(CastigoActivity.class.getName(), aberta(tela).getComponent().getClassName());
    }

    /** O tempo desce com a tela aberta e, no fim, a janela sai sozinha, mesmo sem o servidor. */
    @Test public void suspenso_oTempoAcabaComATelaAberta() throws Exception {
        JSONObject c = SuporteDeTeste.castigo("suspensao", 3000, true);
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(c, null, null, 0);
        SelectorActivity tela = inicio();
        assertEquals(Situacao.SUSPENSO, tela.inicio.estado().situacao);
        assertEquals("menos de 1 minuto", TelaInicialTest.texto(tela, R.id.inicio_castigo_falta));
        Thread.sleep(3100);   // o relógio de verdade: a data do servidor é comparada com ele
        SuporteDeTeste.situacao = SuporteDeTeste.livre();
        ShadowLooper.idleMainLooper(31, TimeUnit.SECONDS);
        assertEquals(Situacao.PRONTO, tela.inicio.estado().situacao);
        assertEquals(View.VISIBLE, tela.findViewById(R.id.inicio_titulo).getVisibility());
    }

    @Test public void banido_semData() {
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(SuporteDeTeste.castigo("banimento", -1, false), null, null, 0);
        SelectorActivity tela = inicio();
        assertEquals(Situacao.BANIDO, tela.inicio.estado().situacao);
        assertEquals("BANIDO DO CRICRI BR", limpo(tela, R.id.inicio_castigo_titulo));
        assertEquals("Sem data para voltar", TelaInicialTest.texto(tela, R.id.inicio_castigo_falta));
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_castigo_rotulo).getVisibility());
        conferir(tela, "inicio-banido");
        tela.finish();
        CastigoActivity motivo = abrir(CastigoActivity.class, null);
        assertEquals("POR QUE FUI BANIDO", titulo(motivo));
        String tudo = TelaInicialTest.tudoEscrito(motivo.findViewById(R.id.suporte_root));
        assertTrue(tudo.contains("Volta em: Sem data") && tudo.contains("Decidido por: Equipe do CRICRI BR"));
        assertEquals("sem frase, sem a parte dela", View.GONE, motivo.findViewById(R.id.motivo_frases).getVisibility());
        conferir(motivo, "motivo-banido");
    }

    /** Silêncio: joga normal, não escreve. As outras rotas funcionam, e a fila também. */
    @Test public void semChat_jogaNormal() {
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(SuporteDeTeste.castigo("silencio", 5 * HORA + 20 * 60_000L + 5000, true, "frase inventada"), null, null, 0);
        SelectorActivity tela = inicio();
        assertEquals(Situacao.SEM_CHAT, tela.inicio.estado().situacao);
        assertEquals("SEM CHAT NO CRICRI BR", limpo(tela, R.id.inicio_castigo_titulo));
        assertEquals("Você joga normal, mas não pode escrever no chat.", TelaInicialTest.texto(tela, R.id.inicio_castigo_texto));
        assertEquals("O chat volta em", TelaInicialTest.texto(tela, R.id.inicio_castigo_rotulo));
        assertEquals("5 horas e 20 minutos", TelaInicialTest.texto(tela, R.id.inicio_castigo_falta));
        assertEquals("Abre o Among Us com os mods", TelaInicialTest.texto(tela, R.id.inicio_legenda));
        assertFalse(SuporteBr.suspensa(ctx));
        conferir(tela, "inicio-sem-chat");
        tela.finish();
        FilaDeTeste.lives = "[{\"id\":\"7\",\"nick\":\"CriCri\",\"aoVivo\":true,\"filaAberta\":true,\"pausada\":false,\"naFila\":20}]";
        assertEquals("com a fila aberta, ela vem primeiro", Situacao.FILA_ABERTA, inicio().inicio.estado().situacao);
        CastigoActivity motivo = abrir(CastigoActivity.class, null);
        assertEquals("POR QUE ESTOU SEM CHAT", titulo(motivo));
        conferir(motivo, "motivo-sem-chat");
    }

    /** Celular novo, que nunca viu o castigo: quem diz o que saiu é o servidor. */
    @Test public void aceito_noCelularNovo_oServidorDizOQueSaiu() {
        SuporteDeTeste.conversa("P9", "Pedir revisão", "punicao", "fechado", "eu|hoje, 15h02|Foi brincadeira.", "equipe|hoje, 17h40|Foi engano nosso.");
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(null, "P9", "aceito", 0).replace("\"resultado\"", "\"tipo\":\"silencio\",\"resultado\"");
        SelectorActivity tela = inicio();
        assertEquals(SuporteBr.SILENCIO, SuporteBr.ultimoTipo(ctx));
        tela.findViewById(R.id.inicio_castigo_botao).performClick();
        Intent i = aberta(tela);
        tela.finish();
        CastigoPedidoActivity resposta = abrir(CastigoPedidoActivity.class, i);
        assertEquals("O SEU CHAT VOLTOU", TelaInicialTest.texto(resposta, R.id.resposta_titulo));
        assertEquals("Você já pode escrever no chat.", TelaInicialTest.texto(resposta, R.id.resposta_sub));
    }

    /** Revisão aceita: a boa notícia no início até a pessoa ler a resposta; depois TUDO PRONTO. */
    @Test public void aceito_apareceAteAPessoaVer() {
        suspenso();
        inicio().finish();
        SuporteDeTeste.conversa("P9", "Pedir revisão", "punicao", "fechado", "eu|hoje, 15h02|Entenderam errado. " + BRINCANDO,
                "equipe|hoje, 17h40|A gente viu a partida e foi engano nosso. Desculpa! Bom jogo.");
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(null, "P9", "aceito", 0);
        SuporteDeTeste.passouOMinuto(ctx);
        SelectorActivity tela = inicio();
        assertEquals(Situacao.LIBERADO, tela.inicio.estado().situacao);
        assertEquals("VOCÊ JÁ PODE JOGAR", TelaInicialTest.texto(tela, R.id.inicio_castigo_titulo));
        assertEquals("VER A RESPOSTA", TelaInicialTest.texto(tela, R.id.inicio_castigo_botao));
        conferir(tela, "inicio-liberado");
        tela.findViewById(R.id.inicio_castigo_botao).performClick();
        Intent i = aberta(tela);
        assertEquals(CastigoPedidoActivity.class.getName(), i.getComponent().getClassName());
        tela.finish();

        CastigoPedidoActivity resposta = abrir(CastigoPedidoActivity.class, i);
        assertEquals("A RESPOSTA", titulo(resposta));
        assertEquals("VOCÊ JÁ PODE JOGAR", TelaInicialTest.texto(resposta, R.id.resposta_titulo));
        assertEquals("A suspensão saiu da sua conta.", TelaInicialTest.texto(resposta, R.id.resposta_sub));
        assertEquals("A gente viu a partida e foi engano nosso. Desculpa! Bom jogo.", TelaInicialTest.texto(resposta, R.id.resposta_texto));
        conferir(resposta, "igual-a5-aceita");
        resposta.findViewById(R.id.resposta_botao).performClick();
        Intent jogar = aberta(resposta);
        assertEquals(SelectorActivity.class.getName(), jogar.getComponent().getClassName());
        assertTrue(jogar.getBooleanExtra(SelectorActivity.EXTRA_JOGAR_AGORA, false));
        assertEquals("já viu", Situacao.PRONTO, inicio().inicio.estado().situacao);
    }

    // ------------------------------------------------------------------ 401 e 404

    /** Caso 1 do contrato: suspensa, a fila responde 401. A conta não caiu: nada de entrar de novo, a chave fica e a janela manda. */
    @Test public void suspenso_o401DasOutrasNaoDerrubaAConta() {
        suspenso();
        FilaDeTeste.status = 401;
        SelectorActivity tela = inicio();
        assertEquals(Situacao.SUSPENSO, tela.inicio.estado().situacao);
        assertEquals(AvisoDaFila.NENHUM, tela.inicio.estado().avisoDaFila);
        assertTrue("a chave continua", SuporteDeTeste.temConta(ctx));
        assertFalse(TelaInicialTest.tudoEscrito(tela.findViewById(R.id.painel_inicio)).contains("ligar de novo"));

        // o link da fila, com a conta suspensa: diz por quê e não abre a janela de ligar a conta
        TelaInicialTest.esquecerIntents(tela);
        tela.finish();
        assertTrue(SuporteBr.suspensa(ctx));

        // o nível e o XP recusados: a tela não manda ligar a conta
        NivelContaActivity nivel = Robolectric.buildActivity(NivelContaActivity.class).create().start().get();
        NivelContaActivity.Modelo m = new ViewModelProvider(nivel,
                new ViewModelProvider.AndroidViewModelFactory(nivel.getApplication())).get(NivelContaActivity.Modelo.class);
        m.conta.setValue(new ContaNivelRepositorio.Resultado(ContaNivelRepositorio.Estado.RECUSADO, null));
        assertEquals(View.GONE, nivel.findViewById(R.id.nivel_abrir_conta).getVisibility());
        assertEquals(ctx.getString(R.string.castigo_nivel), TelaInicialTest.texto(nivel, R.id.nivel_status));
        SuporteDeTeste.situacao = SuporteDeTeste.livre();
        SuporteDeTeste.passouOMinuto(ctx);
        SuporteBr.perguntar(ctx, () -> { });
        TelaInicialTest.esperar();
        m.conta.setValue(new ContaNivelRepositorio.Resultado(ContaNivelRepositorio.Estado.RECUSADO, null));
        assertEquals("livre, a recusa é da chave: como sempre", View.VISIBLE, nivel.findViewById(R.id.nivel_abrir_conta).getVisibility());
    }

    /** Ainda o caso 1: o link da fila e o Sábado não mandam ligar a conta de novo, e uma fila guardada não prende o JOGAR do ícone. */
    @Test public void suspenso_oLinkDaFilaEOSabado() {
        SelectorActivity livre = inicio();
        String comoHoje = SuporteDeTeste.sabadoRecusado(livre);
        assertEquals(ctx.getString(R.string.sabado_sem_conta) + "|" + ctx.getString(R.string.avisos_ligar_conta), comoHoje);
        livre.finish();

        suspenso();
        SuporteDeTeste.passouOMinuto(ctx);
        SelectorActivity tela = inicio();
        assertEquals(ctx.getString(R.string.castigo_sabado) + "|", SuporteDeTeste.sabadoRecusado(tela));
        tela.finish();

        ctx.getSharedPreferences("fila_pelo_app", Context.MODE_PRIVATE).edit().putString("id", "7").putLong("em", System.currentTimeMillis()).commit();
        tela = abrir(SelectorActivity.class, new Intent(ctx, SelectorActivity.class).putExtra(SelectorActivity.EXTRA_JOGAR_AGORA, true));
        assertEquals("não tenta entrar na fila", 0, FilaDeTeste.entradas);
        assertNull("e esquece o pedido", ctx.getSharedPreferences("fila_pelo_app", Context.MODE_PRIVATE).getString("id", null));
        assertTrue("o jogo abre", TelaInicialTest.abriuOJogo(tela));
        assertTrue("a chave continua", SuporteDeTeste.temConta(ctx));
    }

    /** Caso 2: a própria situação responde 401: a chave não vale mais, e o app age como sempre agiu. */
    @Test public void situacao401_aContaCaiu_comoHoje() {
        SuporteDeTeste.statusDaSituacao = 401;
        FilaDeTeste.status = 401;
        SelectorActivity tela = inicio();
        assertEquals(Situacao.PRONTO, tela.inicio.estado().situacao);
        assertEquals(AvisoDaFila.CONTA_CAIU, tela.inicio.estado().avisoDaFila);
        assertTrue("quem apaga a chave é a pessoa", SuporteDeTeste.temConta(ctx));
        // (25/12) a tela CONTA diz a mesma coisa que o início, e como resolver
        tela.findViewById(R.id.inicio_aviso_fila).performClick();
        assertEquals("Desligou. Para ligar de novo, é só entrar numa sala do CRICRI BR.", TelaInicialTest.texto(tela, R.id.chave_br_status));
        assertEquals("1 de 2 pronto", TelaInicialTest.texto(tela, R.id.passos_selo));
        assertEquals(android.view.View.GONE, tela.findViewById(R.id.chave_br_site).getVisibility());
        assertEquals(android.view.View.VISIBLE, tela.findViewById(R.id.chave_br_mais).getVisibility());
        assertEquals(android.view.View.VISIBLE, tela.findViewById(R.id.chave_br_passos).getVisibility());
        tela.finish();

        // o servidor voltou a dizer que ela vale: tudo como antes
        SuporteDeTeste.statusDaSituacao = 200;
        FilaDeTeste.status = 200;
        SuporteDeTeste.passouOMinuto(ctx);
        tela = inicio();
        assertEquals("Ligada. Não precisa entrar de novo.", TelaInicialTest.texto(tela, R.id.chave_br_status));
        tela.finish();
        FilaDeTeste.status = 401;

        // estava suspensa e a chave deixou de valer: a janela de antes não fica presa na tela
        SuporteDeTeste.statusDaSituacao = 200;
        suspenso();
        SuporteDeTeste.passouOMinuto(ctx);
        inicio().finish();
        SuporteDeTeste.statusDaSituacao = 401;
        SuporteDeTeste.passouOMinuto(ctx);
        tela = inicio();
        assertEquals(Situacao.PRONTO, tela.inicio.estado().situacao);
        assertEquals(AvisoDaFila.CONTA_CAIU, tela.inicio.estado().avisoDaFila);
    }

    /** O 401 da fila chega antes de o servidor dizer se a conta está suspensa: "a conta desligou" não pisca na tela. */
    @Test public void o401DaFila_esperaASituacao() {
        SuporteDeTeste.statusDaSituacao = 0;   // ainda sem resposta
        FilaDeTeste.status = 401;
        SelectorActivity tela = inicio();
        assertEquals(AvisoDaFila.NENHUM, tela.inicio.estado().avisoDaFila);
    }

    /** O servidor de antes não tem a rota: 404, e a primeira tela é a de hoje, com FALAR COM A EQUIPE (que já existe lá). */
    @Test public void situacao404_comoHoje() {
        SuporteDeTeste.statusDaSituacao = 404;
        SelectorActivity tela = inicio();
        assertEquals(Situacao.PRONTO, tela.inicio.estado().situacao);
        assertEquals(View.GONE, tela.findViewById(R.id.inicio_castigo).getVisibility());
        tela.finish();
        FilaDeTeste.status = 401;
        assertEquals(AvisoDaFila.CONTA_CAIU, inicio().inicio.estado().avisoDaFila);
    }

    /** Uma pergunta por minuto; e, sem internet, a janela de quem está suspenso continua com o que o aparelho sabe. */
    @Test public void perguntaNoMaximoUmaVezPorMinuto_eSemInternetFicaOQueSabia() {
        suspenso();
        SelectorActivity tela = inicio();
        tela.finish();
        inicio().finish();
        assertEquals(1, SuporteDeTeste.quantos("GET /api/mod/conta/situacao"));
        base.semRede();
        SuporteDeTeste.passouOMinuto(ctx);
        tela = inicio();
        assertEquals("sem internet não pergunta", 1, SuporteDeTeste.quantos("GET /api/mod/conta/situacao"));
        assertTrue("o motivo ainda abre", SuporteBr.suspensa(ctx));
        conferir(tela, null);
    }

    // ------------------------------------------------------------------ SUPORTE

    @Test public void suporte_aLista() {
        respondida("P1");
        SuporteDeTeste.conversa("P2", "O jogo ou o app deu erro", "problema", "aberto", "eu|ontem, 10h00|O jogo fecha sozinho.");
        SuporteDeTeste.conversa("P3", "Outra coisa", "outro", "fechado", "eu|20/12, 10h00|Uma dúvida qualquer.");
        SuporteActivity tela = abrir(SuporteActivity.class, null);
        assertEquals("SUPORTE", titulo(tela));
        ViewGroup respondidos = tela.findViewById(R.id.suporte_respondidos), opcoes = tela.findViewById(R.id.suporte_opcoes), meus = tela.findViewById(R.id.suporte_pedidos);
        assertEquals(1, respondidos.getChildCount());
        assertEquals("Não consigo entrar na sala", ((TextView) respondidos.getChildAt(0).findViewById(R.id.linha_sub)).getText().toString());
        assertEquals("1", ((TextView) respondidos.getChildAt(0).findViewById(R.id.linha_numero)).getText().toString());
        String[] seis = { "Não consigo entrar", "O jogo ou o app deu erro", "Denunciar um jogador", "Fui suspenso ou banido", "Tenho uma ideia", "Outra coisa" };
        assertEquals(6, opcoes.getChildCount());
        for (int i = 0; i < 6; i++) assertEquals(seis[i], ((TextView) opcoes.getChildAt(i).findViewById(R.id.linha_nome)).getText().toString());
        assertEquals("os outros pedidos também dá para abrir", 2, meus.getChildCount());
        assertTrue(((TextView) meus.getChildAt(0).findViewById(R.id.linha_sub)).getText().toString().startsWith("Esperando a equipe"));
        assertTrue(TelaInicialTest.tudoEscrito(tela.findViewById(R.id.suporte_root)).contains("A equipe nunca pede a sua senha."));
        conferir(tela, "suporte-com-pedidos");
        meus.getChildAt(0).performClick();
        assertEquals("P2", aberta(tela).getStringExtra(SuporteTela.EXTRA_ID));
        respondidos.getChildAt(0).performClick();
        assertEquals("P1", aberta(tela).getStringExtra(SuporteTela.EXTRA_ID));
        tela.finish();

        SuporteDeTeste.conversas.subList(1, 3).clear();
        conferir(abrir(SuporteActivity.class, null), "igual-s2");
    }

    /** Com a gravação ligada no site, quem assiste não lê o assunto. */
    @Test public void suporte_gravando_escondeOAssunto() {
        respondida("P1");
        SuporteDeTeste.gravando = true;
        SuporteActivity tela = abrir(SuporteActivity.class, null);
        String tudo = TelaInicialTest.tudoEscrito(tela.findViewById(R.id.suporte_root));
        assertFalse(tudo.contains("na sala"));
        assertTrue(tudo.contains("Assunto escondido"));
        conferir(tela, "suporte-gravando");
    }

    @Test public void suporte_semConta_dizParaEntrar_ouOSite() throws Exception {
        SuporteDeTeste.tirarConta(ctx);
        SelectorActivity inicio = inicio();
        assertEquals("sem conta o botão continua", View.VISIBLE, inicio.findViewById(R.id.inicio_equipe).getVisibility());
        inicio.finish();
        SuporteActivity tela = abrir(SuporteActivity.class, null);
        assertEquals("ENTRE NA SUA CONTA", TelaInicialTest.texto(tela, R.id.suporte_estado_titulo));
        conferir(tela, "suporte-sem-conta");
        tela.findViewById(R.id.suporte_estado_outro).performClick();
        assertEquals(BuildConfig.SITE_URL + "/suporte", aberta(tela).getDataString());
        tela.findViewById(R.id.suporte_estado_botao).performClick();
        assertTrue(aberta(tela).getBooleanExtra(SelectorActivity.EXTRA_ABA_CONTA, false));
        assertEquals("sem conta nada é perguntado", 0, SuporteDeTeste.pedidos.size());

        // a chave que não vale mais: a mesma tela, nunca um erro
        ContaVisualDeTeste.guardar(ctx);
        SuporteDeTeste.status = 401;
        assertEquals("ENTRE NA SUA CONTA", TelaInicialTest.texto(abrir(SuporteActivity.class, null), R.id.suporte_estado_titulo));
    }

    /** Sem internet: a frase clara e TENTAR DE NOVO, com as seis opções ainda ali. */
    @Test public void suporte_semInternet_eTentarDeNovo() {
        base.semRede();
        SuporteDeTeste.status = 0;
        SuporteActivity tela = abrir(SuporteActivity.class, null);
        assertEquals("Sem internet. Ligue o Wi-Fi ou os dados do celular e tente de novo.", TelaInicialTest.texto(tela, R.id.suporte_aviso_texto));
        assertEquals(6, ((ViewGroup) tela.findViewById(R.id.suporte_opcoes)).getChildCount());
        conferir(tela, "suporte-sem-internet");
        SuporteDeTeste.status = 200;
        respondida("P1");
        tela.findViewById(R.id.suporte_aviso_botao).performClick();
        TelaInicialTest.esperar();
        assertEquals(View.GONE, tela.findViewById(R.id.suporte_aviso).getVisibility());
        assertEquals(1, ((ViewGroup) tela.findViewById(R.id.suporte_respondidos)).getChildCount());

        SuporteDeTeste.status = 429;
        assertEquals("Foram muitos toques seguidos. Espere 1 minuto e tente de novo.",
                TelaInicialTest.texto(abrir(SuporteActivity.class, null), R.id.suporte_aviso_texto));

        // a conversa: sem nada para mostrar, a tela inteira diz; e o TENTAR DE NOVO abre
        SuporteDeTeste.status = 500;
        SuporteConversaActivity c = conversa("P1");
        assertEquals("SEM INTERNET", TelaInicialTest.texto(c, R.id.suporte_estado_titulo));
        conferir(c, "conversa-sem-internet");
        SuporteDeTeste.status = 200;
        c.findViewById(R.id.suporte_estado_botao).performClick();
        TelaInicialTest.esperar();
        assertNotNull(c.findViewById(R.id.suporte_baloes));
    }

    // ------------------------------------------------------------------ contar o problema

    @Test public void contar_aDica_oVideo_eResolveu() {
        SuporteContarActivity tela = contar(SuporteContarActivity.ENTRAR);
        assertEquals("NÃO CONSIGO ENTRAR", titulo(tela));
        assertEquals("Escolha o servidor CRICRI BR no jogo.", TelaInicialTest.texto(tela, R.id.suporte_dica_texto));
        tela.findViewById(R.id.suporte_dica_video).performClick();
        assertEquals(BuildConfig.SITE_URL + "/tutorial?parte=jogar", aberta(tela).getDataString());
        escrever(tela, TELA_PRETA);
        tela.findViewById(R.id.suporte_dica_resolveu).performClick();
        assertEquals(SelectorActivity.class.getName(), aberta(tela).getComponent().getClassName());
        assertTrue(tela.isFinishing());
        assertEquals("resolveu: o rascunho sai", "", SuporteBr.rascunho(ctx, "contar:entrar"));

        SuporteDeTeste.video(ctx, false);
        tela = contar(SuporteContarActivity.ENTRAR);
        assertEquals("sem vídeo ligado, só a dica", View.GONE, tela.findViewById(R.id.suporte_dica_video).getVisibility());
        conferir(tela, "contar-sem-video");
    }

    /** Ligada: vai exatamente a frase que a tela mostra. */
    @Test public void contar_chaveLigada_vaiSoOQueATelaMostra() throws Exception {
        SuporteContarActivity tela = contar(SuporteContarActivity.ENTRAR);
        assertTrue("ligada por padrão", ((CheckBox) tela.findViewById(R.id.suporte_junto_chave)).isChecked());
        String doApp = SuporteDeTeste.doApp(ctx);
        assertTrue(doApp, doApp.startsWith("CriCri Mods " + BuildConfig.VERSION_NAME) && doApp.contains(android.os.Build.MODEL) && doApp.contains("Mods: "));
        assertEquals("Vai isto: " + doApp, TelaInicialTest.texto(tela, R.id.suporte_junto_oque));
        escrever(tela, TELA_PRETA);
        conferir(tela, "igual-s3");
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        JSONObject j = SuporteDeTeste.mandado();
        assertEquals("problema", j.getString("categoria"));
        assertEquals("Não consigo entrar", j.getString("assunto"));
        assertEquals(TELA_PRETA + "\n\n[Do app] " + doApp, j.getString("texto"));
        assertEquals("nenhum outro campo", 3, j.length());
        assertFalse("nem nick, nem conta", doApp.contains("Teste 1") || doApp.contains("cbr_"));

        TelaInicialTest.esperar();
        assertEquals("", SuporteBr.rascunho(ctx, "contar:entrar"));
        Intent i = aberta(tela);
        assertEquals(SuporteConversaActivity.class.getName(), i.getComponent().getClassName());
        SuporteConversaActivity c = abrir(SuporteConversaActivity.class, i);
        View balao = ((ViewGroup) c.findViewById(R.id.suporte_baloes)).getChildAt(0);
        assertEquals("o texto da pessoa, sem a linha do app no meio", TELA_PRETA, ((TextView) balao.findViewById(R.id.balao_texto)).getText().toString());
        assertEquals("Foi junto: " + doApp, ((TextView) balao.findViewById(R.id.balao_do_app)).getText().toString());
        conferir(c, "conversa-esperando");
    }

    /** Desligada: nada do aparelho vai, e a tela diz isso. */
    @Test public void contar_chaveDesligada_naoVaiNada() throws Exception {
        SuporteContarActivity tela = contar(SuporteContarActivity.ERRO);
        tela.findViewById(R.id.suporte_junto).performClick();
        assertFalse(((CheckBox) tela.findViewById(R.id.suporte_junto_chave)).isChecked());
        assertEquals("Desligado: nada disso vai.", TelaInicialTest.texto(tela, R.id.suporte_junto_oque));
        escrever(tela, "O jogo fecha sozinho.");
        conferir(tela, "contar-chave-desligada");
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("O jogo fecha sozinho.", SuporteDeTeste.mandado().getString("texto"));
        assertFalse(SuporteDeTeste.corpos.toString().contains(android.os.Build.MODEL));
    }

    /** Denúncia, ideia e conta não levam nada do aparelho, e a chave nem aparece. */
    @Test public void contar_denunciaEIdeia_semAChave() throws Exception {
        SuporteContarActivity tela = contar(SuporteContarActivity.DENUNCIA);
        assertEquals(View.GONE, tela.findViewById(R.id.suporte_junto).getVisibility());
        assertEquals(View.GONE, tela.findViewById(R.id.suporte_dica).getVisibility());
        escrever(tela, "O jogador Vermelho Teste xingou todo mundo.");
        conferir(tela, "contar-denuncia");
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("denuncia", SuporteDeTeste.mandado().getString("categoria"));
        assertEquals("O jogador Vermelho Teste xingou todo mundo.", SuporteDeTeste.mandado().getString("texto"));

        SuporteDeTeste.sugestoes = SuporteDeTeste.opcoes("sugestao-mods", "Sugestão: mods", "sugestao-servidor", "Sugestão: servidor", "sugestao-site", "Sugestão: site");
        SuporteActivity lista = abrir(SuporteActivity.class, null);
        ((ViewGroup) lista.findViewById(R.id.suporte_opcoes)).getChildAt(4).performClick();
        tela = abrir(SuporteContarActivity.class, aberta(lista));
        escrever(tela, "Um mapa novo de neve.");
        int antes = SuporteDeTeste.pedidos.size();
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("falta dizer sobre o quê", antes, SuporteDeTeste.pedidos.size());
        assertEquals("Escolha sobre o que é a sua ideia.", TelaInicialTest.texto(tela, R.id.suporte_problema));
        ((ViewGroup) tela.findViewById(R.id.suporte_assuntos_lista)).getChildAt(0).performClick();
        conferir(tela, "contar-ideia");
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("sugestao-mods", SuporteDeTeste.mandado().getString("categoria"));
    }

    /** Sem internet na hora de mandar: a frase, o texto continua na tela e no aparelho, e mandar de novo funciona. */
    @Test public void contar_semInternet_oTextoNaoSePerde() throws Exception {
        SuporteContarActivity tela = contar(SuporteContarActivity.ENTRAR);
        escrever(tela, TELA_PRETA);
        SuporteDeTeste.semInternetAoMandar = true;
        base.semRede();
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        TelaInicialTest.esperar();
        assertEquals("Sem internet: ainda não chegou na equipe. O seu texto está guardado.", TelaInicialTest.texto(tela, R.id.suporte_problema));
        assertEquals("TENTAR DE NOVO", TelaInicialTest.texto(tela, R.id.suporte_pe_letra));
        assertEquals(TELA_PRETA, TelaInicialTest.texto(tela, R.id.suporte_texto));
        conferir(tela, "contar-sem-internet");
        tela.finish();
        tela = contar(SuporteContarActivity.ENTRAR);
        assertEquals("fechou o app e voltou: o texto está lá", TELA_PRETA, TelaInicialTest.texto(tela, R.id.suporte_texto));
        assertEquals("cada opção tem o seu", "", TelaInicialTest.texto(contar(SuporteContarActivity.OUTRA), R.id.suporte_texto));
        SuporteDeTeste.semInternetAoMandar = false;
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        TelaInicialTest.esperar();
        assertTrue(tela.isFinishing());
        assertEquals("chegou: o rascunho sai", "", SuporteBr.rascunho(ctx, "contar:entrar"));
    }

    @Test public void contar_oQueOServidorRecusa() {
        SuporteContarActivity tela = contar(SuporteContarActivity.OUTRA);
        escrever(tela, "oi");
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("texto curto nem sai do celular", 0, SuporteDeTeste.quantos("POST /api/mod/suporte"));
        assertEquals("Conte um pouco mais (pelo menos 10 letras).", TelaInicialTest.texto(tela, R.id.suporte_problema));
        escrever(tela, "Uma pergunta sobre o servidor.");
        SuporteDeTeste.problema = "Você já tem 3 pedidos abertos.";
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        TelaInicialTest.esperar();
        assertEquals("a frase pronta do servidor", "Você já tem 3 pedidos abertos.", TelaInicialTest.texto(tela, R.id.suporte_problema));
        assertEquals("ENVIAR", TelaInicialTest.texto(tela, R.id.suporte_pe_letra));
        tela.finish();

        // o servidor já avisou que não aceita outro: ninguém escreve à toa
        SuporteDeTeste.problema = null;
        SuporteDeTeste.podeAbrir = false;
        SuporteActivity lista = abrir(SuporteActivity.class, null);
        ((ViewGroup) lista.findViewById(R.id.suporte_opcoes)).getChildAt(0).performClick();
        tela = abrir(SuporteContarActivity.class, aberta(lista));
        assertEquals(View.GONE, tela.findViewById(R.id.suporte_texto).getVisibility());
        assertNull(tela.findViewById(R.id.suporte_pe_botao));
        assertEquals("a dica ainda serve", View.VISIBLE, tela.findViewById(R.id.suporte_dica).getVisibility());
        conferir(tela, "contar-muitos-abertos");
    }

    /** Dois toques no ENVIAR, ou virar o celular no meio, não mandam dois pedidos. */
    @Test public void contar_umPedidoSo() {
        SuporteContarActivity tela = contar(SuporteContarActivity.OUTRA);
        escrever(tela, "Uma pergunta sobre o servidor.");
        View b = tela.findViewById(R.id.suporte_pe_botao);
        b.performClick();
        assertEquals("ENVIANDO…", TelaInicialTest.texto(tela, R.id.suporte_pe_letra));
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, tela.getRequestedOrientation());
        b.performClick();
        TelaInicialTest.esperar();
        assertEquals(1, SuporteDeTeste.quantos("POST /api/mod/suporte"));
    }

    // ------------------------------------------------------------------ a conversa

    @Test public void conversa_osBaloes_funcionouEAindaNao() {
        respondida("P1");
        SuporteConversaActivity tela = conversa("P1");
        assertEquals("NÃO CONSIGO ENTRAR NA SALA", titulo(tela));
        assertEquals("A EQUIPE RESPONDEU", TelaInicialTest.texto(tela, R.id.suporte_selo_letra));
        ViewGroup baloes = tela.findViewById(R.id.suporte_baloes);
        assertEquals(3, baloes.getChildCount());
        assertEquals("a equipe se apresenta uma vez", View.VISIBLE, baloes.getChildAt(1).findViewById(R.id.balao_equipe).getVisibility());
        assertEquals(View.GONE, baloes.getChildAt(2).findViewById(R.id.balao_equipe).getVisibility());
        assertTrue("o da pessoa à direita", baloes.getChildAt(0).findViewById(R.id.balao).getRight() > baloes.getWidth() - 4);
        assertEquals(0, baloes.getChildAt(1).findViewById(R.id.balao).getLeft());

        tela.findViewById(R.id.suporte_ainda_nao).performClick();
        EditText campo = tela.findViewById(R.id.suporte_mensagem);
        assertEquals("O que ainda acontece?", campo.getHint().toString());
        assertTrue(campo.isFocused());
        campo.setText("Atualizei e continua a tela preta.");
        assertEquals("o rascunho da conversa", "Atualizei e continua a tela preta.", SuporteBr.rascunho(ctx, "conversa:P1"));
        tela.findViewById(R.id.suporte_mandar).performClick();
        TelaInicialTest.esperar();
        assertEquals(1, SuporteDeTeste.quantos("POST /api/mod/suporte/P1/responder"));
        assertEquals(4, baloes.getChildCount());
        assertEquals("", campo.getText().toString());
        assertEquals("", SuporteBr.rascunho(ctx, "conversa:P1"));
        assertEquals("ESPERANDO A EQUIPE", TelaInicialTest.texto(tela, R.id.suporte_selo_letra));
        assertEquals("a vez é da equipe", View.GONE, tela.findViewById(R.id.suporte_funcionou_linha).getVisibility());
        tela.finish();

        SuporteDeTeste.conversas.clear();
        respondida("P1");
        tela = conversa("P1");
        tela.findViewById(R.id.suporte_funcionou).performClick();
        TelaInicialTest.esperar();
        assertEquals(1, SuporteDeTeste.quantos("POST /api/mod/suporte/P1/fechar"));
        assertEquals("PEDIDO TERMINADO", TelaInicialTest.texto(tela, R.id.suporte_selo_letra));
        assertNull("terminado, o servidor não aceita mais texto", tela.findViewById(R.id.suporte_mensagem));
        conferir(tela, "conversa-terminada");
    }

    @Test public void conversa_igualAoDesenho() {
        SuporteDeTeste.conversa("P1", "Não consigo entrar", "problema", "respondido", "eu|hoje, 14h10|" + TELA_PRETA,
                "equipe|hoje, 14h32|Oi! O seu mod está na versão antiga. Atualize o CriCri Mods na Play Store e entre de novo.", "equipe|hoje, 14h32|Funcionou?");
        conferir(conversa("P1"), "igual-s4");
    }

    @Test public void conversa_semInternetAoMandar_eTextoPuro() {
        SuporteDeTeste.conversa("P1", "<b>Assunto</b>", "outro", "respondido", "eu|hoje, 14h10|Oi, tudo bem?",
                "equipe|hoje, 14h32|<b>Oi</b> <a href=\"https://exemplo.invalido\">toque</a> &amp; \u202Efim");
        SuporteConversaActivity tela = conversa("P1");
        TextView t = ((ViewGroup) tela.findViewById(R.id.suporte_baloes)).getChildAt(1).findViewById(R.id.balao_texto);
        assertEquals("o que vem do servidor é texto puro", "<b>Oi</b> <a href=\"https://exemplo.invalido\">toque</a> &amp; fim", t.getText().toString());
        assertEquals("nenhum link vira toque", 0, t.getUrls().length);
        ((EditText) tela.findViewById(R.id.suporte_mensagem)).setText("Mais uma coisa");
        SuporteDeTeste.semInternetAoMandar = true;
        base.semRede();
        tela.findViewById(R.id.suporte_mandar).performClick();
        TelaInicialTest.esperar();
        assertEquals("Mais uma coisa", TelaInicialTest.texto(tela, R.id.suporte_mensagem));
        assertEquals("Mais uma coisa", SuporteBr.rascunho(ctx, "conversa:P1"));
        assertEquals("Sem internet: ainda não chegou na equipe. O seu texto está guardado. Toque em mandar de novo.", TelaInicialTest.texto(tela, R.id.suporte_problema));
        tela.finish();
        SuporteConversaActivity outra = conversa("P404");
        assertEquals("Este pedido não existe mais.", TelaInicialTest.texto(outra, R.id.suporte_estado_texto));
    }

    // ------------------------------------------------------------------ o motivo e o pedido de revisão

    @Test public void motivo_eOPedidoDeRevisao() throws Exception {
        suspensoComDatas();
        inicio().finish();
        CastigoActivity motivo = abrir(CastigoActivity.class, null);
        assertEquals("POR QUE FUI SUSPENSO", titulo(motivo));
        String tudo = TelaInicialTest.tudoEscrito(motivo.findViewById(R.id.suporte_root));
        assertTrue(tudo, tudo.contains("Motivo: Xingou outro jogador") && tudo.contains(", às 14h20") && tudo.contains("Decidido por: Sistema automático")
                && tudo.contains("“exemplo da frase escrita no chat”"));
        conferir(motivo, "igual-a2");
        motivo.findViewById(R.id.suporte_pe_botao).performClick();
        CastigoPedirActivity pedir = abrir(CastigoPedirActivity.class, aberta(motivo));
        motivo.finish();
        escrever(pedir, BRINCANDO);
        pedir.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("Escolha o que aconteceu.", TelaInicialTest.texto(pedir, R.id.suporte_problema));
        ((ViewGroup) pedir.findViewById(R.id.pedir_escolhas)).getChildAt(1).performClick();
        assertEquals(View.GONE, pedir.findViewById(R.id.suporte_problema).getVisibility());
        conferir(pedir, "igual-a3");
        assertEquals("nada saiu ainda", 0, SuporteDeTeste.quantos("POST /api/mod/suporte"));
        pedir.findViewById(R.id.suporte_pe_botao).performClick();
        TelaInicialTest.esperar();
        JSONObject j = SuporteDeTeste.mandado();
        assertEquals("punicao", j.getString("categoria"));
        assertEquals("punicao:91", j.getString("contesta"));
        assertEquals("Pedir revisão", j.getString("assunto"));
        assertEquals("a escolha e o texto, sem nada do aparelho", "Entenderam errado. " + BRINCANDO, j.getString("texto"));
        assertEquals("", SuporteBr.rascunho(ctx, "revisao"));
        assertTrue(pedir.isFinishing());

        // já pediu: VER O MOTIVO leva ao pedido, mesmo antes da próxima pergunta ao servidor
        assertEquals(SuporteDeTeste.conversas.get(0).getString("id"), SuporteBr.situacao(ctx).apelo.pedido);
        SelectorActivity tela = inicio();
        tela.findViewById(R.id.inicio_castigo_botao).performClick();
        assertEquals(CastigoPedidoActivity.class.getName(), aberta(tela).getComponent().getClassName());
        tela.finish();
        motivo = abrir(CastigoActivity.class, null);
        assertEquals("e do motivo não dá para pedir duas vezes", "VER O MEU PEDIDO", TelaInicialTest.texto(motivo, R.id.suporte_pe_letra));
        conferir(motivo, "motivo-ja-pediu");
    }

    @Test public void meuPedido_osTresPassos_eEscreverMais() {
        SuporteDeTeste.conversa("P9", "Pedir revisão", "punicao", "aberto", "eu|hoje, 15h02|Entenderam errado. " + BRINCANDO);
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(SuporteDeTeste.castigo("suspensao", 2 * DIA + 4 * HORA + 30_000, true), "P9", "esperando", 0);
        SelectorActivity tela = inicio();
        assertEquals("A equipe está olhando o seu pedido.", TelaInicialTest.texto(tela, R.id.inicio_castigo_legenda));
        conferir(tela, "inicio-esperando-a-revisao");
        tela.finish();
        CastigoPedidoActivity pedido = pedido("P9");
        assertEquals("MEU PEDIDO", titulo(pedido));
        assertEquals("hoje, 15h02", TelaInicialTest.texto(pedido, R.id.passo1_sub));
        assertEquals("A equipe está olhando", TelaInicialTest.texto(pedido, R.id.passo2_nome));
        assertEquals("Resposta", TelaInicialTest.texto(pedido, R.id.passo3_nome));
        assertEquals("O que você escreveu:", TelaInicialTest.texto(pedido, R.id.pedido_escreveu));
        assertEquals("2 dias e 4 horas", TelaInicialTest.texto(pedido, R.id.pedido_tempo_falta));
        conferir(pedido, "igual-a4");
        pedido.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals(SuporteConversaActivity.class.getName(), aberta(pedido).getComponent().getClassName());
        pedido.findViewById(R.id.pedido_motivo).performClick();
        assertEquals(CastigoActivity.class.getName(), aberta(pedido).getComponent().getClassName());
        pedido.finish();

        // na conversa da revisão não se pergunta "funcionou?"
        SuporteDeTeste.conversas.clear();
        SuporteDeTeste.conversa("P9", "Pedir revisão", "punicao", "respondido", "eu|hoje, 15h02|Não fui eu. Emprestei o celular.", "equipe|hoje, 16h00|Que dia foi?");
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(SuporteDeTeste.castigo("suspensao", 2 * DIA, true), "P9", "respondido", 1);
        SuporteDeTeste.passouOMinuto(ctx);
        inicio().finish();
        pedido = pedido("P9");
        assertEquals("Ela escreveu para você. Leia aqui embaixo.", TelaInicialTest.texto(pedido, R.id.passo2_sub));
        conferir(pedido, "pedido-a-equipe-perguntou");
        SuporteConversaActivity c = conversa("P9");
        assertEquals(View.GONE, c.findViewById(R.id.suporte_funcionou_linha).getVisibility());
        assertNotNull(c.findViewById(R.id.suporte_mensagem));
    }

    @Test public void aResposta_naoAceita() {
        SuporteDeTeste.conversa("P9", "Pedir revisão", "punicao", "respondido", "eu|hoje, 15h02|Entenderam errado. " + BRINCANDO,
                "equipe|hoje, 17h40|A gente viu a partida de novo. Essa frase ofende outras pessoas e não pode no servidor.");
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(SuporteDeTeste.castigo("suspensao", 2 * DIA + HORA + 30_000, true), "P9", "negado", 1);
        SelectorActivity tela = inicio();
        assertEquals("continua suspenso", Situacao.SUSPENSO, tela.inicio.estado().situacao);
        assertEquals("A equipe respondeu o seu pedido.", TelaInicialTest.texto(tela, R.id.inicio_castigo_legenda));
        tela.finish();
        CastigoPedidoActivity r = pedido("P9");
        assertEquals("CONTINUA VALENDO", TelaInicialTest.texto(r, R.id.resposta_titulo));
        assertEquals("Você volta em 2 dias e 1 hora.", TelaInicialTest.texto(r, R.id.resposta_sub));
        assertEquals("Tem algo novo? Escreva no mesmo pedido.", TelaInicialTest.texto(r, R.id.resposta_algo_novo));
        conferir(r, "igual-a5-negada");
        r.findViewById(R.id.resposta_botao).performClick();
        assertEquals(BuildConfig.SITE_URL + "/termos#parte-regras", aberta(r).getDataString());
        r.findViewById(R.id.resposta_algo_novo).performClick();
        assertEquals("P9", aberta(r).getStringExtra(SuporteTela.EXTRA_ID));
        r.finish();

        // o servidor não aceita texto num pedido terminado: o convite some
        SuporteDeTeste.conversas.clear();
        SuporteDeTeste.conversa("P9", "Pedir revisão", "punicao", "fechado", "eu|hoje, 15h02|Não fui eu, de verdade.", "equipe|hoje, 17h40|Continua valendo.");
        assertEquals(View.GONE, pedido("P9").findViewById(R.id.resposta_algo_novo).getVisibility());
    }

    /** "Fui suspenso ou banido": com castigo, o motivo; sem, o que dá para contestar; sem nada, a dica de que a conta está livre. */
    @Test public void fuiSuspenso_levaAoLugarCerto() throws Exception {
        suspenso();
        inicio().finish();
        SuporteActivity lista = abrir(SuporteActivity.class, null);
        ((ViewGroup) lista.findViewById(R.id.suporte_opcoes)).getChildAt(3).performClick();
        assertEquals(CastigoActivity.class.getName(), aberta(lista).getComponent().getClassName());
        lista.finish();

        SuporteDeTeste.situacao = SuporteDeTeste.livre();
        SuporteDeTeste.passouOMinuto(ctx);
        SuporteDeTeste.contestaveis = SuporteDeTeste.opcoes("punicao:80", "Suspensão de 20/12", "punicao:81", "Silêncio de 22/12");
        lista = abrir(SuporteActivity.class, null);
        ((ViewGroup) lista.findViewById(R.id.suporte_opcoes)).getChildAt(3).performClick();
        CastigoPedirActivity pedir = abrir(CastigoPedirActivity.class, aberta(lista));
        escrever(pedir, BRINCANDO);
        ((ViewGroup) pedir.findViewById(R.id.pedir_escolhas)).getChildAt(0).performClick();
        pedir.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("Escolha o que você quer rever.", TelaInicialTest.texto(pedir, R.id.suporte_problema));
        ((ViewGroup) pedir.findViewById(R.id.pedir_qual_lista)).getChildAt(1).performClick();
        conferir(pedir, "pedir-qual");
        pedir.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("punicao:81", SuporteDeTeste.mandado().getString("contesta"));
        lista.finish();

        SuporteDeTeste.contestaveis = new org.json.JSONArray();
        lista = abrir(SuporteActivity.class, null);
        ((ViewGroup) lista.findViewById(R.id.suporte_opcoes)).getChildAt(3).performClick();
        SuporteContarActivity contar = abrir(SuporteContarActivity.class, aberta(lista));
        assertTrue(TelaInicialTest.texto(contar, R.id.suporte_dica_texto).startsWith("A sua conta não está suspensa."));
        conferir(contar, "contar-conta-livre");
        escrever(contar, "Apareceu que eu fui banido.");
        contar.findViewById(R.id.suporte_pe_botao).performClick();
        assertEquals("sem o que contestar, vai como conta", "conta", SuporteDeTeste.mandado().getString("categoria"));
    }

    // ------------------------------------------------------------------ a notificação

    /** Quem está do lado não lê o assunto; e o toque abre a conversa no app, não no site. */
    @Test public void notificacao_semOAssunto_eOToqueAbreAConversa() throws Exception {
        android.app.Notification n = CentralDeAvisosTest.notificacaoDoSuporte(ctx, "Pedido 77: não consigo entrar na sala do Fulano");
        String tudo = String.valueOf(n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)) + "|"
                + n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT) + "|" + n.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT);
        assertTrue(tudo, tudo.startsWith("A equipe respondeu você|Toque para ler no app."));
        assertFalse(tudo, tudo.contains("Fulano") || tudo.contains("77") || tudo.contains("sala"));
        Intent toque = ((org.robolectric.shadows.ShadowPendingIntent) org.robolectric.shadow.api.Shadow.extract(n.contentIntent)).getSavedIntent();
        assertEquals(SelectorActivity.class.getName(), toque.getComponent().getClassName());

        respondida("P1");
        SuporteDeTeste.conversa("P2", "Outra coisa", "outro", "aberto", "eu|agora|Uma dúvida qualquer.");
        SelectorActivity tela = abrir(SelectorActivity.class, toque);
        Intent i = aberta(tela);
        assertEquals(SuporteActivity.class.getName(), i.getComponent().getClassName());
        SuporteActivity lista = abrir(SuporteActivity.class, i);
        Intent c = aberta(lista);
        assertEquals(SuporteConversaActivity.class.getName(), c.getComponent().getClassName());
        assertEquals("a que foi respondida", "P1", c.getStringExtra(SuporteTela.EXTRA_ID));
        android.app.NotificationManager nm = ctx.getSystemService(android.app.NotificationManager.class);
        assertEquals("aberta, o aviso sai da barra", 0, nm.getActiveNotifications().length);
        try {
            android.app.Notification.Builder b = android.app.Notification.Builder.recoverBuilder(ctx, n);
            android.widget.FrameLayout pai = new android.widget.FrameLayout(ctx);
            View v = b.createContentView().apply(ctx, pai);
            pai.addView(v);
            pai.setBackgroundColor(0xFFF3F3F6);
            int largura = ctx.getResources().getDisplayMetrics().widthPixels;
            pai.measure(View.MeasureSpec.makeMeasureSpec(largura, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(84 * ctx.getResources().getDisplayMetrics().density), View.MeasureSpec.EXACTLY));
            pai.layout(0, 0, largura, pai.getMeasuredHeight());
            foto(pai, "notificacao");
        } catch (RuntimeException e) {
            System.out.println("a notificação não desenha no Robolectric: " + e.getClass().getSimpleName());
        }
    }

    /** O sino tocado de dentro do suporte: a lista que já estava aberta vem para a frente e abre a conversa respondida. */
    @Test public void sinoNoSuporte_abreAConversaRespondida() {
        ActivityController<SuporteActivity> c = Robolectric.buildActivity(SuporteActivity.class).setup();
        TelaInicialTest.esperar();
        assertNull(TelaInicialTest.sombra(c.get()).getNextStartedActivity());
        respondida("P1");
        c.pause().newIntent(new Intent().putExtra(SuporteActivity.EXTRA_A_RESPOSTA, true)).resume();
        TelaInicialTest.esperar();
        assertEquals("P1", aberta(c.get()).getStringExtra(SuporteTela.EXTRA_ID));
    }

    // ------------------------------------------------------------------ privacidade

    /** Trocar ou desligar a conta leva tudo: situação, rascunho e respostas lidas são da outra pessoa. */
    @Test public void outraConta_naoVeNadaDaPrimeira() throws Exception {
        suspenso();
        inicio().finish();
        SuporteBr.guardarRascunho(ctx, "revisao", BRINCANDO);
        SuporteDeTeste.outraConta(ctx);
        assertNull(SuporteBr.situacao(ctx));
        assertEquals("", SuporteBr.rascunho(ctx, "revisao"));
        assertFalse(SuporteBr.suspensa(ctx));
        SuporteDeTeste.situacao = SuporteDeTeste.livre();
        assertEquals("a conta nova é perguntada na hora", Situacao.PRONTO, inicio().inicio.estado().situacao);
    }

    /** Nada do que a pessoa escreveu, do pedido ou da conta vai para o log do Android; nem quando dá errado. */
    @Test public void nadaNoLog() {
        respondida("P1");
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(SuporteDeTeste.castigo("suspensao", DIA, true, "frase inventada"), "P1", "esperando", 1);
        inicio().finish();
        abrir(SuporteActivity.class, null).finish();
        conversa("P1").finish();
        SuporteDeTeste.semInternetAoMandar = true;
        SuporteContarActivity tela = contar(SuporteContarActivity.ENTRAR);
        escrever(tela, TELA_PRETA);
        tela.findViewById(R.id.suporte_pe_botao).performClick();
        TelaInicialTest.esperar();
        for (ShadowLog.LogItem l : ShadowLog.getLogs()) {
            String linha = l.tag + " " + l.msg + " " + l.throwable;
            for (String nao : new String[] { "tela preta", "P1", "punicao:91", "frase inventada", "Xingou", "cbr_", "Ofensa" }) assertFalse(linha, linha.contains(nao));
        }
        for (String p : SuporteDeTeste.pedidos) assertFalse("a chave nunca no endereço", p.contains("cbr_"));
    }

    // ------------------------------------------------------------------ celular pequeno, letra grande, deitado

    @Test @Config(qualifiers = PEQUENO) public void todas_celularPequeno() throws Exception { todas("pequeno"); }

    @Test @Config(qualifiers = PEQUENO) public void todas_celularPequeno_letraA150() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        todas("pequeno-letra-150");
    }

    @Test public void todas_letraA150() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        todas("letra-150");
    }

    @Test @Config(qualifiers = DEITADO) public void todas_deitado() throws Exception { todas("deitado"); }

    @Test @Config(qualifiers = PEQUENO_DEITADO) public void todas_pequenoDeitado_letraA150() throws Exception {
        RuntimeEnvironment.setFontScale(1.5f);
        todas("pequeno-deitado-letra-150");
    }

    /** Cada tela no tamanho de agora, com nada cortado e o dedo cabendo em cada toque. */
    private void todas(String tamanho) throws Exception {
        respondida("P1");
        SuporteDeTeste.conversa("P2", "O jogo ou o app deu erro", "problema", "aberto", "eu|ontem, 10h00|O jogo fecha sozinho.");
        SuporteDeTeste.sugestoes = SuporteDeTeste.opcoes("sugestao-mods", "Sugestão: mods", "sugestao-servidor", "Sugestão: servidor");
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(null, null, null, 1);
        SelectorActivity inicio = inicio();
        conferir(inicio, tamanho + "-inicio");
        inicio.finish();
        conferirEFechar(abrir(SuporteActivity.class, null), tamanho + "-suporte");
        SuporteContarActivity contar = contar(SuporteContarActivity.ENTRAR);
        escrever(contar, TELA_PRETA);
        conferirEFechar(contar, tamanho + "-contar");
        conferirEFechar(contar(SuporteContarActivity.DENUNCIA), null);
        conferirEFechar(conversa("P1"), tamanho + "-conversa");

        for (String tipo : new String[] { "silencio", "banimento", "suspensao" }) {
            suspensoComDatas();
            JSONObject c = new JSONObject(SuporteDeTeste.situacao).getJSONObject("castigo").put("tipo", tipo);
            if (tipo.equals("banimento")) c.put("ate", JSONObject.NULL);
            SuporteDeTeste.situacao = SuporteDeTeste.situacao(c, null, null, 0);
            SuporteDeTeste.passouOMinuto(ctx);
            inicio = inicio();
            conferir(inicio, tamanho + "-inicio-" + tipo);
            if (tamanho.equals("pequeno") || tamanho.equals("letra-150")) TelaInicialTest.assertInteiro(inicio, R.id.inicio_jogar);
            inicio.finish();
            conferirEFechar(abrir(CastigoActivity.class, null), tamanho + "-motivo-" + tipo);
        }
        conferirEFechar(abrir(CastigoPedirActivity.class, new Intent().putExtra(CastigoPedirActivity.EXTRA_CONTESTA, "punicao:91")), tamanho + "-pedir");
        SuporteDeTeste.conversa("P9", "Pedir revisão", "punicao", "respondido", "eu|hoje, 15h02|Entenderam errado. " + BRINCANDO,
                "equipe|hoje, 17h40|A gente viu a partida de novo. Essa frase ofende outras pessoas e não pode no servidor.");
        SuporteDeTeste.conversa("P8", "Pedir revisão", "punicao", "aberto", "eu|hoje, 15h02|Entenderam errado. " + BRINCANDO);
        for (String r : new String[] { "esperando", "negado", "aceito" }) {
            String id = r.equals("esperando") ? "P8" : "P9";
            JSONObject c = r.equals("aceito") ? null : SuporteDeTeste.castigo("suspensao", 2 * DIA + HORA + 30_000, true);
            SuporteDeTeste.situacao = SuporteDeTeste.situacao(c, id, r, 0);
            SuporteDeTeste.passouOMinuto(ctx);
            inicio = inicio();
            conferir(inicio, r.equals("aceito") ? tamanho + "-inicio-liberado" : null);
            inicio.finish();
            conferirEFechar(pedido(id), tamanho + "-pedido-" + r);
        }
        SuporteDeTeste.tirarConta(ctx);
        conferirEFechar(abrir(SuporteActivity.class, null), tamanho + "-sem-conta");
    }

    // ------------------------------------------------------------------ ajuda

    private static void respondida(String id) {
        SuporteDeTeste.conversa(id, "Não consigo entrar na sala", "problema", "respondido", "eu|hoje, 14h10|" + TELA_PRETA,
                "equipe|hoje, 14h32|Oi! O seu mod está na versão antiga. Atualize o CriCri Mods na Play Store e entre de novo.", "equipe|hoje, 14h32|Funcionou?");
    }

    private static void suspenso() {
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(SuporteDeTeste.castigo("suspensao", 2 * DIA + 5 * HORA + 30_000, true, "frase inventada"), null, null, 0);
    }

    /** O castigo do desenho: das 14h20 até três dias depois. */
    private static void suspensoComDatas() throws Exception {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 14);
        c.set(Calendar.MINUTE, 20);
        c.set(Calendar.SECOND, 0);
        long desde = c.getTimeInMillis();
        if (desde > System.currentTimeMillis()) desde -= DIA;
        SuporteDeTeste.situacao = SuporteDeTeste.situacao(SuporteDeTeste.castigo("suspensao", 0, true, "exemplo da frase escrita no chat")
                .put("motivo", "Xingou outro jogador").put("desde", desde).put("ate", desde + 3 * DIA), null, null, 0);
    }

    private SelectorActivity inicio() { return abrir(SelectorActivity.class, null); }

    private SuporteConversaActivity conversa(String id) { return abrir(SuporteConversaActivity.class, new Intent().putExtra(SuporteTela.EXTRA_ID, id)); }

    private CastigoPedidoActivity pedido(String id) { return abrir(CastigoPedidoActivity.class, new Intent().putExtra(SuporteTela.EXTRA_ID, id)); }

    private SuporteContarActivity contar(String opcao) {
        return abrir(SuporteContarActivity.class, new Intent().putExtra(SuporteContarActivity.EXTRA_OPCAO, opcao));
    }

    private <T extends Activity> T abrir(Class<T> tela, Intent pedido) {
        ActivityController<T> c = pedido == null ? Robolectric.buildActivity(tela) : Robolectric.buildActivity(tela, pedido);
        T t = c.setup().get();
        TelaInicialTest.esperar();
        return t;
    }

    /** A última tela que esta abriu (o Robolectric devolve da mais nova para a mais velha). */
    private static Intent aberta(Activity tela) {
        Intent ultima = TelaInicialTest.sombra(tela).getNextStartedActivity();
        while (ultima != null && "android.content.pm.action.REQUEST_PERMISSIONS".equals(ultima.getAction())) ultima = TelaInicialTest.sombra(tela).getNextStartedActivity();
        assertNotNull("não abriu nada", ultima);
        TelaInicialTest.esquecerIntents(tela);
        return ultima;
    }

    private static void escrever(Activity tela, String texto) { ((EditText) tela.findViewById(R.id.suporte_texto)).setText(texto); }

    private static String titulo(Activity tela) { return TelaInicialTest.texto(tela, R.id.suporte_titulo); }

    /** O espaço de "CRICRI BR" não quebra a linha; para comparar, é um espaço. */
    private static String limpo(Activity tela, int id) { return TelaInicialTest.texto(tela, id).replace('\u00A0', ' ').replace('\n', ' '); }

    private static void conferirEFechar(Activity tela, String nome) {
        conferir(tela, nome);
        tela.finish();
    }

    private static void conferir(Activity tela, String nome) {
        View raiz = tela.findViewById(tela instanceof SelectorActivity ? R.id.painel_inicio : R.id.suporte_root);
        String onde = nome == null ? tela.getClass().getSimpleName() : nome;
        TelaInicialTest.esperar();
        if (nome != null) {
            foto(tela.getWindow().getDecorView(), nome);
            View rolagem = tela.findViewById(R.id.suporte_rolagem);
            // o que ficou abaixo da dobra também precisa ser visto: a folha inteira, sem a rolagem
            if (rolagem != null && ((ViewGroup) rolagem).getChildAt(0).getHeight() > rolagem.getHeight()) foto(((ViewGroup) rolagem).getChildAt(0), nome + "-inteira");
        }
        TelaInicialTest.nadaCortado(raiz, onde);
        toques(raiz, onde);
        String tudo = TelaInicialTest.tudoEscrito(raiz).toLowerCase();
        for (String nao : new String[] { "twitch", "r$", "pix", "comprar", "assinar", "anticheat", "denunciou" }) assertFalse(onde + ": " + nao, tudo.contains(nao));
        assertEquals(onde + ": nada de WebView", 0, webViews(raiz));
    }

    /** O dedo e o leitor de tela, como no início; a mensagem que dá para copiar não é botão. */
    private static void toques(View v, String onde) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && !(v instanceof EditText) && ((TextView) v).isTextSelectable()) return;
        if (v instanceof EditText) {
            assertTrue(onde + ": a caixa diz o que escrever", ((EditText) v).getHint() != null && v.getHeight() >= 48 * v.getResources().getDisplayMetrics().density - 1);
        } else if (!(v instanceof ViewGroup)) TelaInicialTest.toques(v, onde);
        else {
            if (v.isClickable()) {
                float dp = v.getResources().getDisplayMetrics().density;
                assertTrue(onde + ": menor que o dedo, " + v.getResources().getResourceEntryName(v.getId()), v.getWidth() >= 48 * dp - 1 && v.getHeight() >= 48 * dp - 1);
                assertTrue(onde + ": sem rótulo", v.getContentDescription() != null && v.getContentDescription().length() > 0);
            }
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) toques(((ViewGroup) v).getChildAt(i), onde);
        }
    }

    private static int webViews(View v) {
        int n = v instanceof android.webkit.WebView ? 1 : 0;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) n += webViews(((ViewGroup) v).getChildAt(i));
        return n;
    }

    private static void foto(View raiz, String nome) {
        try (FileOutputStream out = new FileOutputStream(new File(TELAS, nome + ".png"))) {
            TelaInicialTest.desenhar(raiz).compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            throw new AssertionError("foto " + nome, e);
        }
    }
}
