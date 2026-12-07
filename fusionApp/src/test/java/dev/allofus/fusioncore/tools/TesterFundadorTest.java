package dev.allofus.fusioncore.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowPackageManager;

import java.util.ArrayList;
import java.util.List;

import dev.allofus.fusioncore.BuildConfig;

/**
 * (07/12, pedido do CriCri) Tester Fundador: o app manda só canal, faixa, instalador e versão (a conta vai pela chave), 1 vez por dia;
 * a marca vem do servidor e a tela "você ganhou" aparece uma vez.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class TesterFundadorTest {
    private Context ctx;
    private final List<String> enviados = new ArrayList<>();

    @Before
    public void preparar() throws Exception {
        ctx = ApplicationProvider.getApplicationContext();
        ChaveBr.chaveParaTeste = javax.crypto.KeyGenerator.getInstance("AES").generateKey();
        ChaveBr.apagar(ctx);
        TesterFundador.esquecer(ctx);
        enviados.clear();
    }

    @After
    public void limpar() {
        TesterFundador.servidorParaTeste = null;
        ChaveBr.chaveParaTeste = null;
    }

    private void servidor(String status, String corpo) {
        TesterFundador.servidorParaTeste = (chave, c) -> {
            enviados.add(c);
            return new String[] { status, corpo };
        };
    }

    @Test
    public void oCorpoLevaSoCanalFaixaInstaladorEVersao() throws Exception {
        JSONObject c = TesterFundador.corpo(ctx);
        assertEquals(4, c.length());
        assertEquals(BuildConfig.CANAL, c.getString("canal"));
        assertEquals(BuildConfig.FAIXA, c.getString("faixa"));
        assertEquals("outro", c.getString("instalador"));
        assertEquals(BuildConfig.VERSION_CODE, c.getInt("versao"));
        assertFalse("o build normal não é o do teste fechado", TesterFundador.buildDoTeste());
    }

    @Test
    public void instaladoPelaPlayDizPlay() {
        ShadowPackageManager spm = Shadow.extract(ctx.getPackageManager());
        spm.setInstallSourceInfo(ctx.getPackageName(), "com.android.vending", "com.android.vending");
        assertEquals("play", TesterFundador.instalador(ctx));
        spm.setInstallSourceInfo(ctx.getPackageName(), "com.android.shell", "com.android.shell");
        assertEquals("outro", TesterFundador.instalador(ctx));
    }

    @Test
    public void semChaveNaoMandaNada() {
        servidor("200", "{}");
        assertFalse(TesterFundador.avisarAgora(ctx, System.currentTimeMillis()));
        assertTrue(enviados.isEmpty());
    }

    @Test
    public void aMarcaChegaUmaVezEATelaApareceUmaVez() throws Exception {
        ChaveBr.salvar(ctx, "chave-de-teste-0123456789abcdef");
        servidor("200", "{\"teste\":{\"dias\":3,\"desde\":\"2026-12-08\",\"precisa\":14}}");
        assertFalse(TesterFundador.avisarAgora(ctx, System.currentTimeMillis()));
        assertEquals(3, TesterFundador.dias(ctx));
        assertFalse(TesterFundador.ganhouSemVer(ctx));

        servidor("200", "{\"teste\":{\"dias\":14},\"marcas\":[\"tester-fundador\"]}");
        assertTrue("a marca chegou agora", TesterFundador.avisarAgora(ctx, System.currentTimeMillis()));
        assertTrue(TesterFundador.ganhouSemVer(ctx));
        assertFalse("de novo não é novidade", TesterFundador.avisarAgora(ctx, System.currentTimeMillis()));
        TesterFundador.marcarTelaVista(ctx);
        assertFalse("a tela não aparece de novo", TesterFundador.ganhouSemVer(ctx));

        // sair da conta leva tudo junto
        ChaveBr.apagar(ctx);
        assertFalse(TesterFundador.ganhouSemVer(ctx));
        assertEquals(0, TesterFundador.dias(ctx));
    }

    @Test
    public void trocarDeContaSemSairLevaOTesteJunto_AMesmaChaveNao() throws Exception {
        // (07/12, achado na prova no emulador) a conta A ganhou a marca e ainda não viu a tela; quem cola a chave da conta B no
        // mesmo celular não pode ver "Você é BETA TESTER!" da A, e a B tem direito ao aviso do dia dela.
        ChaveBr.salvar(ctx, "chave-da-conta-A-0123456789");
        servidor("200", "{\"teste\":{\"dias\":1},\"marcas\":[\"tester-fundador\"]}");
        assertTrue(TesterFundador.avisarAgora(ctx, System.currentTimeMillis()));
        assertTrue(TesterFundador.ganhouSemVer(ctx));

        ChaveBr.salvar(ctx, "chave-da-conta-A-0123456789");   // o jogo salva a mesma chave a cada abertura: nada muda
        assertTrue(TesterFundador.ganhouSemVer(ctx));
        assertEquals(1, TesterFundador.dias(ctx));

        android.content.SharedPreferences p = ctx.getSharedPreferences(TesterFundador.PREFS, Context.MODE_PRIVATE);
        assertFalse("o dia da A ficou gravado", p.getString(TesterFundador.DIA, "").isEmpty());
        ChaveBr.salvar(ctx, "chave-da-conta-B-0123456789");
        assertFalse("a tela da A não aparece para a B", TesterFundador.ganhouSemVer(ctx));
        assertEquals(0, TesterFundador.dias(ctx));
        assertEquals("a B tem o aviso dela no mesmo dia", "", p.getString(TesterFundador.DIA, ""));
    }

    @Test
    public void rotaQueAindaNaoExisteNaoQuebraETentaAmanha() throws Exception {
        ChaveBr.salvar(ctx, "chave-de-teste-0123456789abcdef");
        servidor("404", "");
        long agora = System.currentTimeMillis();
        assertFalse(TesterFundador.avisarAgora(ctx, agora));
        assertEquals(TesterFundador.hoje(agora),
                ctx.getSharedPreferences(TesterFundador.PREFS, Context.MODE_PRIVATE).getString(TesterFundador.DIA, ""));
    }

    @Test
    public void pendenteNaoAbreATelaDeGanhou() throws Exception {
        ChaveBr.salvar(ctx, "chave-de-teste-0123456789abcdef");
        servidor("200", "{\"teste\":{\"dias\":1,\"marca\":\"pendente\"},\"marcas\":[],\"pendentes\":[\"tester-fundador\"]}");
        assertFalse(TesterFundador.avisarAgora(ctx, System.currentTimeMillis()));
        assertFalse("pendente não é prêmio", TesterFundador.ganhouSemVer(ctx));
        JSONObject pendente = new JSONObject("{\"pendentes\":[\"tester-fundador\"]}");
        assertTrue(TesterFundador.temPendente(pendente));
        assertFalse(TesterFundador.temMarca(pendente));
        assertFalse(TesterFundador.lembrarMarcaDaConta(ctx, pendente));

        // confirmada: a marca chega, a tela aparece uma vez e o pendente some
        servidor("200", "{\"teste\":{\"dias\":2,\"marca\":\"confirmada\"},\"marcas\":[\"tester-fundador\"]}");
        assertTrue(TesterFundador.avisarAgora(ctx, System.currentTimeMillis()));
        assertTrue(TesterFundador.ganhouSemVer(ctx));
        assertFalse(TesterFundador.temPendente(new JSONObject("{\"marcas\":[\"tester-fundador\"],\"pendentes\":[\"tester-fundador\"]}")));
    }

    @Test
    public void aFichaMostraADataEOSelo() throws Exception {
        JSONObject conta = new JSONObject("{\"criadaEm\":\"2026-10-26\",\"marcas\":[\"outra\",\"tester-fundador\"]}");
        assertEquals("26/10/2026", TesterFundador.criadaEm(conta));
        assertTrue(TesterFundador.temMarca(conta));
        assertEquals("", TesterFundador.criadaEm(new JSONObject("{\"criadaEm\":\"26 de outubro\"}")));
        assertFalse(TesterFundador.temMarca(new JSONObject("{}")));
        assertTrue("a marca da ficha conta para a tela", TesterFundador.lembrarMarcaDaConta(ctx, conta));
        assertTrue(TesterFundador.ganhouSemVer(ctx));
    }
}
