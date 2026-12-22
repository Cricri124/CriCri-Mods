package dev.allofus.fusioncore;

import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.io.File;
import java.io.InputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import dev.allofus.fusioncore.tools.Atalho;
import dev.allofus.fusioncore.tools.AtualizacaoDoApp;
import dev.allofus.fusioncore.hooks.GameRuntime;
import dev.allofus.fusioncore.tools.ChaveBr;
import dev.allofus.fusioncore.tools.Conta;
import dev.allofus.fusioncore.tools.CrashDetector;
import dev.allofus.fusioncore.tools.GlobalMetadata;
import dev.allofus.fusioncore.tools.Guia;
import dev.allofus.fusioncore.tools.ModsManager;
import dev.allofus.fusioncore.tools.ModsRemotos;
import dev.allofus.fusioncore.tools.Otimizacoes;
import dev.allofus.fusioncore.tools.Utilities;

// CriCri Mods: the home screen. One game (Among Us), the mods packaged in the app with an on/off switch each,
// and the PLAY button. The launch flow below (permissions, metadata, BootstrapActivity) is Fusion Core's.
public class SelectorActivity extends AppCompatActivity {
    private static final String TAG = "FusionCore";
    /** Sent by the "Jogar com mods" icon: press PLAY right away. */
    public static final String EXTRA_JOGAR_AGORA = "dev.allofus.fusioncore.JOGAR_AGORA";

    private String pendingLaunchPackage;
    private String pendingMetadataPackage;
    public static final String EXTRA_ABA_CONTA = "dev.allofus.fusioncore.ABA_CONTA";
    private int aba = R.id.nav_inicio;
    private List<ModsManager.Mod> catalogo = java.util.Collections.emptyList();
    private String versaoDoJogo;
    private boolean modsProntos;

    private AtualizacaoNaTela atualizacao;
    private final ActivityResultLauncher<Intent> permissaoDaAtualizacao = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), resultado -> {
                if (AtualizacaoDoApp.podeInstalar(this)) atualizarApp();
            });

    @Override
    protected void onPostResume() {
        super.onPostResume();
        continuarAtualizacao();
    }

    private void mostrarAtualizacao() {
        View bloco = findViewById(R.id.bloco_atualizacao);
        if (atualizacao.oferta == null || GameRuntime.jogoAberto()) {
            bloco.setVisibility(View.GONE);
            return;
        }
        bloco.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.atualizacao_titulo)).setText(
                getString(R.string.atualizacao_titulo, atualizacao.oferta.versao));
        TextView texto = findViewById(R.id.atualizacao_texto);
        if (atualizacao.erro != 0) texto.setText(atualizacao.erro);
        else if (atualizacao.baixando) texto.setText(getString(R.string.atualizacao_baixando, atualizacao.progresso));
        else texto.setText(atualizacao.instalando || atualizacao.pronto
                ? R.string.atualizacao_instalando : R.string.atualizacao_texto);
        texto.setTextColor(ContextCompat.getColor(this,
                atualizacao.erro != 0 ? R.color.cricri_erro : R.color.mod_padrao));
        LinearProgressIndicator progresso = findViewById(R.id.atualizacao_progresso);
        progresso.setVisibility(View.GONE);
        progresso.setIndeterminate(atualizacao.instalando);
        if (!atualizacao.instalando) progresso.setProgressCompat(atualizacao.progresso, false);
        progresso.setVisibility(atualizacao.ocupada() ? View.VISIBLE : View.GONE);
        MaterialButton atualizar = findViewById(R.id.atualizacao_atualizar);
        atualizar.setText(atualizacao.erro != 0 ? R.string.atualizacao_tentar_de_novo : R.string.atualizacao_atualizar);
        atualizar.setEnabled(!atualizacao.ocupada());
        findViewById(R.id.atualizacao_depois).setEnabled(!atualizacao.ocupada());
    }

    private void atualizarApp() {
        if (atualizacao.oferta == null || atualizacao.ocupada() || GameRuntime.jogoAberto()) return;
        if (!AtualizacaoDoApp.podeInstalar(this)) {
            Toast.makeText(this, R.string.atualizacao_permissao, Toast.LENGTH_LONG).show();
            try { permissaoDaAtualizacao.launch(AtualizacaoDoApp.telaDaPermissao(this)); }
            catch (ActivityNotFoundException | SecurityException e) { atualizacao.falhar(R.string.atualizacao_erro_instalar); }
            return;
        }
        atualizacao.baixar();
    }

    private void continuarAtualizacao() {
        if (atualizacao == null || isFinishing() || GameRuntime.jogoAberto()
                || !getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) return;
        if (atualizacao.confirmacao != null) {
            Intent confirmar = atualizacao.confirmacao;
            atualizacao.confirmacao = null;
            try { startActivity(confirmar); }
            catch (ActivityNotFoundException | SecurityException e) { atualizacao.falhar(R.string.atualizacao_erro_instalar); }
        } else if (atualizacao.pronto) {
            if (AtualizacaoDoApp.podeInstalar(this)) atualizacao.instalar();
            else {
                atualizacao.pronto = false;
                mostrarAtualizacao(); // A permissão mudou: o próximo toque explica e abre as configurações.
            }
        }
    }

    /** Mantém o download numa recriação da tela; guarda só o Application, nunca a Activity. */
    public static final class AtualizacaoNaTela extends AndroidViewModel {
        final MutableLiveData<Integer> mudancas = new MutableLiveData<>(0);
        AtualizacaoDoApp.Oferta oferta;
        boolean baixando, instalando, pronto;
        int progresso, erro;
        File apk;
        Intent confirmacao;
        private final android.os.Handler principal = new android.os.Handler(android.os.Looper.getMainLooper());
        private Thread trabalho;
        private boolean fechada, registrado = true;

        public AtualizacaoNaTela(Application app) {
            super(app);
            ContextCompat.registerReceiver(app, resultado, new IntentFilter(AtualizacaoDoApp.ACAO_RESULTADO),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
        }

        private final BroadcastReceiver resultado = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (!AtualizacaoDoApp.ACAO_RESULTADO.equals(intent.getAction()) || !instalando) return;
                int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    if (fechada) {
                        try { context.getPackageManager().getPackageInstaller().abandonSession(
                                intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)); }
                        catch (RuntimeException ignorado) { }
                        falhar(0);
                        return;
                    }
                    confirmacao = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                    if (confirmacao == null) falhar(R.string.atualizacao_erro_instalar);
                    else avisar();
                    return;
                }
                falhar(AtualizacaoDoApp.mensagemDoStatus(status));
                if (status == PackageInstaller.STATUS_SUCCESS) {
                    oferta = null;
                    avisar();
                }
            }
        };

        boolean ocupada() { return baixando || instalando; }

        private void avisar() { if (!fechada) mudancas.setValue(mudancas.getValue() + 1); }

        void baixar() {
            if (ocupada() || oferta == null || fechada) return;
            AtualizacaoDoApp.Oferta pedido = oferta;
            erro = 0;
            progresso = 0;
            pronto = false;
            baixando = true;
            avisar();
            trabalho = new Thread(() -> {
                try {
                    final int[] ultimo = {-1};
                    File baixado = AtualizacaoDoApp.baixar(getApplication(), pedido, (feito, total) -> {
                        int porcentagem = (int) (feito * 100 / total);
                        if (porcentagem == ultimo[0]) return;
                        ultimo[0] = porcentagem;
                        principal.post(() -> { if (!fechada && baixando) { progresso = porcentagem; avisar(); } });
                    });
                    principal.post(() -> {
                        if (fechada) return;
                        apk = baixado;
                        baixando = false;
                        pronto = true;
                        avisar();
                    });
                } catch (AtualizacaoDoApp.Falha f) {
                    principal.post(() -> { if (!fechada) falhar(f.mensagem); });
                } catch (RuntimeException e) {
                    principal.post(() -> { if (!fechada) falhar(R.string.atualizacao_erro_rede); });
                }
            }, "cricri-baixar-app");
            trabalho.start();
        }

        void instalar() {
            if (!pronto || apk == null || ocupada() || fechada) return;
            pronto = false;
            instalando = true;
            File arquivo = apk;
            avisar();
            trabalho = new Thread(() -> {
                try { AtualizacaoDoApp.instalar(getApplication(), arquivo); }
                catch (java.io.IOException | RuntimeException e) {
                    principal.post(() -> falhar(R.string.atualizacao_erro_instalar));
                }
            }, "cricri-instalar-app");
            trabalho.start();
        }

        void falhar(int mensagem) {
            baixando = instalando = pronto = false;
            confirmacao = null;
            apk = null;
            erro = mensagem;
            AtualizacaoDoApp.apagarBaixados(getApplication(), null);
            if (fechada) liberarReceiver();
            else avisar();
        }

        private void liberarReceiver() {
            if (registrado) {
                getApplication().unregisterReceiver(resultado);
                registrado = false;
            }
        }

        @Override protected void onCleared() {
            fechada = true;
            if (baixando && trabalho != null) trabalho.interrupt();
            // Uma instalação já entregue ao Android ainda precisa receber o resultado e limpar o APK.
            if (!instalando) liberarReceiver();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        GameRuntime.inicioPorCima = GameRuntime.jogoAberto();   // (22/12) opened on top of the running game: GameRuntime.voltarAoJogo
        Utilities.init(this);
        setContentView(R.layout.activity_selector);
        // (06/12, Play Store) fundo da abertura → cor lisa; boas-vindas + "Seus dados" na 1ª vez (BoasVindasActivity)
        BoasVindasActivity.aoAbrir(this);
        // Usa o Application desta tela: a factory padrão do Lifecycle 2.6 guarda um singleton
        // que, no Robolectric, pode apontar para o Application/cache de outro teste.
        atualizacao = new ViewModelProvider(this,
                new ViewModelProvider.AndroidViewModelFactory(getApplication())).get(AtualizacaoNaTela.class);
        atualizacao.mudancas.observe(this, ignorado -> {
            mostrarAtualizacao();
            continuarAtualizacao();
        });
        findViewById(R.id.atualizacao_atualizar).setOnClickListener(v -> atualizarApp());
        findViewById(R.id.atualizacao_depois).setOnClickListener(v -> {
            if (atualizacao.oferta == null || atualizacao.ocupada()) return;
            AtualizacaoDoApp.adiar(this, atualizacao.oferta);
            atualizacao.apk = null;
            atualizacao.pronto = false;
            refresh();
        });

        View root = findViewById(R.id.selector_root);
        Utilities.applyWindowInsets(root, 0);
        MaterialButtonToggleGroup nav = findViewById(R.id.navegacao);
        // O grupo impõe uma linha e reticências ao inflar os filhos. Deixe os rótulos
        // crescerem com a fonte do Android, preservando as três abas e seus alvos de toque.
        for (int i = 0; i < nav.getChildCount(); i++) {
            MaterialButton botao = (MaterialButton) nav.getChildAt(i);
            botao.setSingleLine(false);
            botao.setMaxLines(Integer.MAX_VALUE);
            botao.setEllipsize(null);
        }
        nav.addOnButtonCheckedListener((grupo, id, marcado) -> { if (marcado) mudarAba(id); });
        findViewById(R.id.inicio_nivel).setOnClickListener(v -> abrirNivel());
        findViewById(R.id.conta_nivel).setOnClickListener(v -> abrirNivel());
        findViewById(R.id.ajustes_button).setOnClickListener(v -> startActivity(
                new Intent(this, GameSettingsActivity.class).putExtra(GameSettingsActivity.EXTRA_PACKAGE_NAME, BuildConfig.TARGET_PACKAGE)));
        findViewById(R.id.mods_procurar).setOnClickListener(v -> {
            filtrarMods();
            android.view.inputmethod.InputMethodManager teclado = getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (teclado != null) teclado.hideSoftInputFromWindow(v.getWindowToken(), 0);
        });
        android.widget.EditText busca = findViewById(R.id.mods_busca);
        busca.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { filtrarMods(); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        busca.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
            findViewById(R.id.mods_procurar).performClick();
            return true;
        });
        if (savedInstanceState != null) aba = savedInstanceState.getInt("aba", R.id.nav_inicio);
        if (getIntent().getBooleanExtra(EXTRA_ABA_CONTA, false)) {
            aba = R.id.nav_conta;
            getIntent().removeExtra(EXTRA_ABA_CONTA);
        }
        nav.check(aba);
        colocarBlocos();
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (telaLigando != null) cancelarLigando();
                else if (aba != R.id.nav_inicio) nav.check(R.id.nav_inicio);
                else { setEnabled(false); getOnBackPressedDispatcher().onBackPressed(); }
            }
        });

        findViewById(R.id.play_button).setOnClickListener(v -> jogar());
        findViewById(R.id.install_game_button).setOnClickListener(v -> openGameStorePage());
        findViewById(R.id.about_button).setOnClickListener(v -> showAbout());
        findViewById(R.id.avisos_button).setOnClickListener(v -> abrirCentralDeAvisos());
        findViewById(R.id.about_link).setOnClickListener(v -> showAbout());
        findViewById(R.id.tutorial_link).setOnClickListener(v -> mostrarGuia());
        // (06/12) "Avaliar na Play Store": always there in the Play builds, no condition
        View avaliar = findViewById(R.id.avaliar_link);
        avaliar.setVisibility(dev.allofus.fusioncore.tools.PedidoDeAvaliacao.daPlay() ? View.VISIBLE : View.GONE);
        avaliar.setOnClickListener(v -> abrirPaginaNaLoja());
        findViewById(R.id.conta_entrar).setOnClickListener(v -> entrar());
        findViewById(R.id.conta_mais).setOnClickListener(this::menuDaConta);
        findViewById(R.id.atalho_button).setOnClickListener(v -> pedirAtalho());

        CrashDetector.init(this);
        lancandoAgora = jogarSePedido(getIntent());
        if (filaSePedida(getIntent())) lancandoAgora = true;
        if (linkSePedido(getIntent())) lancandoAgora = true;
        if (avisosSePedidos(getIntent())) lancandoAgora = true;
    }

    // true while this screen was opened only to launch the game ("Jogar com mods"): no guide over it then
    private boolean lancandoAgora;

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        jogarSePedido(intent);
        filaSePedida(intent);
        linkSePedido(intent);
        avisosSePedidos(intent);
        if (intent.getBooleanExtra(EXTRA_ABA_CONTA, false)) {
            ((MaterialButtonToggleGroup) findViewById(R.id.navegacao)).check(R.id.nav_conta);
            intent.removeExtra(EXTRA_ABA_CONTA);
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("aba", aba);
        super.onSaveInstanceState(out);
    }

    private void abrirNivel() { startActivity(new Intent(this, NivelContaActivity.class)); }

    private void mudarAba(int id) {
        aba = id;
        findViewById(R.id.painel_inicio).setVisibility(id == R.id.nav_inicio ? View.VISIBLE : View.GONE);
        findViewById(R.id.painel_mods).setVisibility(id == R.id.nav_mods ? View.VISIBLE : View.GONE);
        findViewById(R.id.secao_conta).setVisibility(id == R.id.nav_conta ? View.VISIBLE : View.GONE);
        colocarBlocos();
        populateConta();
        if (id == R.id.nav_mods && !modsProntos) populateMods(versaoDoJogo);
        if (id == R.id.nav_conta) populateChaveBr();
        if (id == R.id.nav_inicio) populateModsDoInicio();
        ((android.widget.ScrollView) findViewById(R.id.scroll)).scrollTo(0, 0);
    }

    // (0.3.7, ele: "coisas essenciais na aba de inicio, como conta, twitch pra logar e jogar comigo, e mods") One account row and
    // one Twitch block, with one set of code: they live in "Início" and move to "Conta" while that tab is open.
    private void colocarBlocos() {
        boolean naConta = aba == R.id.nav_conta;
        mover(findViewById(R.id.bloco_conta), findViewById(naConta ? R.id.conta_lugar_conta : R.id.inicio_lugar_conta));
        mover(findViewById(R.id.bloco_twitch), findViewById(naConta ? R.id.conta_lugar_twitch : R.id.inicio_lugar_twitch));
        // in the numbered card the title is "Among Us" and "Trocar" opens the account's menu
        findViewById(R.id.conta_linha).setVisibility(naConta ? View.GONE : View.VISIBLE);
        botaoConectarDoInicio();
    }

    private static void mover(View bloco, android.view.ViewGroup para) {
        if (bloco.getParent() == para) return;
        ((android.view.ViewGroup) bloco.getParent()).removeView(bloco);
        para.addView(bloco);
    }

    private boolean jogarSePedido(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_JOGAR_AGORA, false)) return false;
        intent.removeExtra(EXTRA_JOGAR_AGORA);
        if (findGame() == null) return false;
        // (22/11) back from the login that "ENTRAR NA FILA" asked for: enter the queue first, then the game opens
        String fila = filaPendente();
        if (fila != null && ChaveBr.temChave(this)) {
            entrarNaFila(fila, false);
            return true;
        }
        maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
        return true;
    }

    // ---- (22/11, ele: "quando eu to em live aparece destacado lá um botão pra assistir live ou entrar na fila [...] quando entra na fila
    // ou já tá na fila ele abre o jogo ou abre o login se tiver expirado, e quando loga já entra na fila automático") ----

    public static final String EXTRA_ENTRAR_NA_FILA = "dev.allofus.fusioncore.ENTRAR_NA_FILA";
    private static final String PREFS_FILA = "fila_pelo_app";
    private static final long PENDENTE_VALE_MS = 15 * 60 * 1000L;
    private boolean entrandoNaFila;
    private boolean consultandoLive;

    // The ENTRAR NA FILA button of the "is live" notice.
    private boolean filaSePedida(Intent intent) {
        String id = intent == null ? null : intent.getStringExtra(EXTRA_ENTRAR_NA_FILA);
        if (id == null) return false;
        intent.removeExtra(EXTRA_ENTRAR_NA_FILA);
        dev.allofus.fusioncore.tools.AvisoDeLive.fechar(this);
        if (findGame() == null) return false;
        entrarNaFila(id, false);
        return true;
    }

    // The live card on top: only while a live with the queue open is on the air (asked again on every return to this screen).
    private void populateLive() {
        View bloco = findViewById(R.id.bloco_live);
        TextView estado = findViewById(R.id.live_estado);
        View tentar = findViewById(R.id.live_tentar);
        if (findGame() == null || !ChaveBr.temChave(this)) {
            bloco.setVisibility(View.GONE);
            tentar.setVisibility(View.GONE);
            // (0.3.7) with the game and no CRICRI BR account yet: one line saying where the queue shows up
            estado.setText(R.string.live_fila_aqui);
            estado.setVisibility(findGame() != null ? View.VISIBLE : View.GONE);
            return;
        }
        if (consultandoLive) return;
        consultandoLive = true;
        estado.setText(R.string.live_buscando);
        estado.setVisibility(View.VISIBLE);
        tentar.setVisibility(View.GONE);
        tentar.setOnClickListener(v -> populateLive());
        dev.allofus.fusioncore.tools.FilaBr.consultarAoVivo(this, consulta -> {
            consultandoLive = false;
            if (isDestroyed() || isFinishing()) return;
            if (!ChaveBr.temChave(this)) { bloco.setVisibility(View.GONE); estado.setText(R.string.live_fila_aqui); return; }
            dev.allofus.fusioncore.tools.FilaBr.Live live = consulta.live;
            if (live == null) {
                bloco.setVisibility(View.GONE);
                estado.setText(consulta.status == 200 ? R.string.live_sem_fila
                        : consulta.status == 401 || consulta.status == 403 ? R.string.nivel_recusado
                        : consulta.status == 404 ? R.string.nivel_indisponivel
                        : consulta.status == 429 ? R.string.nivel_aguarde : R.string.live_sem_conexao);
                tentar.setVisibility(View.VISIBLE);
                return;
            }
            estado.setVisibility(View.GONE);
            bloco.setVisibility(View.VISIBLE);
            // (25/11) with the queue open and the live not on the air (a test, or before going live): FILA ABERTA instead of AO VIVO
            String quem = live.nick.isEmpty() ? "CriCri" : live.nick;
            ((TextView) findViewById(R.id.live_selo)).setText(live.aoVivo ? R.string.live_ao_vivo : R.string.live_selo_fila_aberta);
            ((TextView) findViewById(R.id.live_titulo)).setText(live.aoVivo ? getString(R.string.live_titulo, quem)
                    : getString(R.string.live_titulo_fila_aberta, quem));
            ((TextView) findViewById(R.id.live_na_fila)).setText(live.euNaFila ? getString(R.string.live_voce_na_fila)
                    : live.naFila > 0 ? getString(R.string.live_na_fila, live.naFila) : getString(R.string.live_fila_vazia));
            MaterialButton entrar = findViewById(R.id.live_entrar);
            entrar.setText(live.euNaFila ? R.string.live_abrir_jogo : R.string.live_entrar);
            // already in the queue: the game (JOGAR asks for the login first when it expired)
            entrar.setOnClickListener(v -> {
                if (live.euNaFila) jogar();
                else entrarNaFila(live.id, false);
            });
            View assistir = findViewById(R.id.live_assistir);
            assistir.setVisibility(live.url != null ? View.VISIBLE : View.GONE);
            assistir.setOnClickListener(v -> abrirNoNavegador(live.url));
        });
    }

    // Enter the queue of the live {@code id} and open the game. What is missing is asked first (the CRICRI BR key, the game login, the
    // Twitch) and the entry waits, kept for 15 min: back from each of those, it goes on by itself. {@code automatico}: a retry on the
    // return to this screen, which opens nothing again (no browser loop when the person gave up).
    private void entrarNaFila(String id, boolean automatico) {
        if (entrandoNaFila || id == null || id.isEmpty()) return;
        guardarFilaPendente(id);
        if (!ChaveBr.temChave(this)) {
            if (automatico) return;
            Toast.makeText(this, R.string.live_precisa_chave, Toast.LENGTH_LONG).show();
            conectarBr();
            return;
        }
        Conta.Login login = Conta.carregar(this);
        String lembrado = Conta.nomeLembrado(this);
        if (lembrado != null && (login == null || !login.valido())) {
            if (automatico) return;
            // the same path as JOGAR: after the ✓ the app comes back with "jogar agora", and jogarSePedido enters the queue first
            Toast.makeText(this, R.string.live_login_venceu, Toast.LENGTH_LONG).show();
            EntradaRapidaActivity.marcarJogarDepoisDoLogin(this, true);
            if (!abrirLoginDoGoogle()) EntradaRapidaActivity.marcarJogarDepoisDoLogin(this, false);
            return;
        }
        entrandoNaFila = true;
        View botao = findViewById(R.id.live_entrar);
        botao.setEnabled(false);
        if (!automatico) Toast.makeText(this, R.string.live_entrando, Toast.LENGTH_SHORT).show();
        dev.allofus.fusioncore.tools.FilaBr.entrar(this, id, r -> {
            entrandoNaFila = false;
            botao.setEnabled(true);
            if (isDestroyed() || isFinishing()) return;
            if (r.ok) {
                esquecerFilaPendente();
                Toast.makeText(this, R.string.live_entrou, Toast.LENGTH_SHORT).show();
                populateLive();
                if (!pedirBateria(true)) maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
                return;
            }
            if (r.semChave) {
                if (automatico) return;
                Toast.makeText(this, R.string.live_precisa_chave, Toast.LENGTH_LONG).show();
                conectarBr();
                return;
            }
            if ("sem-twitch".equals(r.motivo)) {
                if (automatico) return;
                Toast.makeText(this, R.string.live_precisa_twitch, Toast.LENGTH_LONG).show();
                ligarTwitch();
                return;
            }
            if (r.motivo.isEmpty() && automatico) return;   // no answer: try again on the next return
            esquecerFilaPendente();
            Toast.makeText(this, !r.problema.isEmpty() ? r.problema : getString(R.string.live_erro), Toast.LENGTH_LONG).show();
            populateLive();
        });
    }

    // ---- (06/12, ele: "um sistema de criar link pra entrar na fila, que abre o cricrimods automaticamente pra quem tem, mostra o passo a
    // passo se precisar, com botões rápidos pra resolver, e se já tiver tudo, já abre o jogo entrando na fila") The live queue link
    // (LinkDaFilaActivity): a sheet with what is missing (tools/PassosDaFila), one quick button per item, and ENTRAR NA FILA. With
    // everything in place, or once the last item turns ✓ on the way back from the browser, it enters by itself and opens the game. ----

    public static final String EXTRA_LINK_DA_FILA = "dev.allofus.fusioncore.LINK_DA_FILA";
    /** (06/12) The Android notice of the notification center: opens the center sheet. */
    public static final String EXTRA_ABRIR_AVISOS = "dev.allofus.fusioncore.ABRIR_AVISOS";
    public static final String EXTRA_ABRIR_SABADO = "dev.allofus.fusioncore.ABRIR_SABADO";
    private static final String MOD_SERVIDOR = "br.com.cricribr.servidor";
    private static final long ESPERA_DO_AUTOMATICO_MS = 1200;
    private com.google.android.material.bottomsheet.BottomSheetDialog folhaDoLink;
    private String codigoDoLink;
    private dev.allofus.fusioncore.tools.LinkDaFila.Info infoDoLink;
    private boolean consultandoLink;
    // enters by itself once, while the sheet is open (not after "Agora não")
    private boolean automaticoDoLink;
    private boolean entrandoPeloLink;

    private boolean linkSePedido(Intent intent) {
        String codigo = intent == null ? null
                : dev.allofus.fusioncore.tools.LinkDaFila.codigoValido(intent.getStringExtra(EXTRA_LINK_DA_FILA));
        if (codigo == null) return false;
        intent.removeExtra(EXTRA_LINK_DA_FILA);
        abrirPassoAPasso(codigo);
        return true;
    }

    // A tap on a step of the sheet is the person's own choice for this link: from then on it enters by itself once everything is ✓.
    private void permitirAutomaticoPeloToque() {
        if (codigoDoLink == null) return;
        dev.allofus.fusioncore.tools.LinkDaFila.permitirAutomatico(this, codigoDoLink);
        automaticoDoLink = true;
    }

    private void abrirPassoAPasso(String codigo) {
        boolean outro = !codigo.equals(codigoDoLink);
        codigoDoLink = codigo;
        if (outro) infoDoLink = null;
        entrandoPeloLink = false;
        dev.allofus.fusioncore.tools.LinkDaFila.guardar(this, codigo);
        // (06/12, security) only a verified App Link, or a tap on a step of this sheet, enters by itself; the rest waits for ENTRAR
        automaticoDoLink = dev.allofus.fusioncore.tools.LinkDaFila.automaticoPermitido(this, codigo);
        if (folhaDoLink == null || !folhaDoLink.isShowing()) {
            com.google.android.material.bottomsheet.BottomSheetDialog folha = new com.google.android.material.bottomsheet.BottomSheetDialog(this);
            folha.setContentView(R.layout.sheet_link_da_fila);
            folha.getBehavior().setSkipCollapsed(true);
            folha.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            View fechar = folha.findViewById(R.id.link_fila_fechar);
            if (fechar != null) fechar.setOnClickListener(v -> folha.dismiss());
            folha.setOnDismissListener(d -> {
                if (folhaDoLink != folha) return;
                folhaDoLink = null;
                automaticoDoLink = false;
                // "Agora não" (or back): the link is not reopened on the next return; entering forgets it as well
                if (!entrandoPeloLink) dev.allofus.fusioncore.tools.LinkDaFila.esquecer(this);
            });
            folhaDoLink = folha;
            folha.show();
        }
        desenharPassoAPasso();
        consultarLink();
    }

    // Back on this screen: a sheet that is open asks again (the Twitch linked in the browser, the game installed); a link kept from
    // before (the app was closed by Android while the person was in the browser) opens the sheet again.
    private void retomarLink() {
        if (folhaDoLink != null && folhaDoLink.isShowing()) {
            lancandoAgora = true;   // no guide or shortcut offer over the sheet
            consultarLink();
            desenharPassoAPasso();
            return;
        }
        String guardado = dev.allofus.fusioncore.tools.LinkDaFila.guardado(this);
        if (guardado != null) {
            lancandoAgora = true;
            abrirPassoAPasso(guardado);
        }
    }

    private void consultarLink() {
        if (codigoDoLink == null || consultandoLink) return;
        consultandoLink = true;
        String codigo = codigoDoLink;
        dev.allofus.fusioncore.tools.LinkDaFila.consultar(this, codigo, info -> {
            consultandoLink = false;
            if (isDestroyed() || isFinishing() || !codigo.equals(codigoDoLink)) return;
            infoDoLink = info;
            desenharPassoAPasso();
        });
    }

    private dev.allofus.fusioncore.tools.PassosDaFila.Estado estadoDoLink() {
        dev.allofus.fusioncore.tools.PassosDaFila.Estado e = new dev.allofus.fusioncore.tools.PassosDaFila.Estado();
        PackageInfo jogo = findGame();
        e.temJogo = jogo != null;
        e.modsConferidos = jogo == null || modsConferidos(jogo.versionName);
        e.appComVersaoNova = atualizacao != null && atualizacao.oferta != null;
        e.temChave = ChaveBr.temChave(this);
        Conta.Login login = Conta.carregar(this);
        e.loginVencido = Conta.nomeLembrado(this) != null && (login == null || !login.valido());
        e.twitchLigada = infoDoLink == null ? null : infoDoLink.twitchLigada;
        ModsManager.Mod servidor = modDoServidor();
        e.modServidorLigado = servidor == null || ModsManager.isEnabled(this, servidor);
        e.janelinhaPermitida = Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this);
        e.fila = infoDoLink;
        return e;
    }

    private ModsManager.Mod modDoServidor() {
        for (ModsManager.Mod m : ModsManager.catalog(this)) {
            if (MOD_SERVIDOR.equals(m.id)) return m;
        }
        return null;
    }

    private void desenharPassoAPasso() {
        com.google.android.material.bottomsheet.BottomSheetDialog folha = folhaDoLink;
        if (folha == null || !folha.isShowing()) return;
        dev.allofus.fusioncore.tools.LinkDaFila.Info info = infoDoLink;
        dev.allofus.fusioncore.tools.PassosDaFila.Estado estado = estadoDoLink();
        java.util.List<dev.allofus.fusioncore.tools.PassosDaFila.Passo> passos = dev.allofus.fusioncore.tools.PassosDaFila.calcular(estado);
        boolean pronto = dev.allofus.fusioncore.tools.PassosDaFila.pronto(estado);

        TextView titulo = folha.findViewById(R.id.link_fila_titulo);
        TextView sub = folha.findViewById(R.id.link_fila_sub);
        TextView selo = folha.findViewById(R.id.link_fila_selo);
        TextView aviso = folha.findViewById(R.id.link_fila_aviso);
        MaterialButton entrarBotao = folha.findViewById(R.id.link_fila_entrar);
        LinearLayout lista = folha.findViewById(R.id.link_fila_passos);
        if (titulo == null || sub == null || selo == null || aviso == null || entrarBotao == null || lista == null) return;

        String nick = info == null || info.nick.isEmpty() ? null : info.nick;
        titulo.setText(nick == null ? getString(R.string.link_fila_titulo_sem_nick) : getString(R.string.link_fila_titulo, nick));
        selo.setVisibility(info != null && info.existe && info.aoVivo ? View.VISIBLE : View.GONE);
        selo.setText(R.string.link_fila_selo_ao_vivo);
        sub.setText(info == null ? R.string.link_fila_sub_conferindo
                : info.naoVale() ? R.string.link_fila_sub_nao_vale
                : info.euDono ? R.string.link_fila_sub_dono
                : info.euNaFila && pronto ? R.string.link_fila_sub_ja_esta
                : pronto && dev.allofus.fusioncore.tools.LinkDaFila.automaticoPermitido(this, codigoDoLink) ? R.string.link_fila_sub_pronto
                : pronto ? R.string.link_fila_sub_pronto_toque
                : R.string.link_fila_sub_falta);

        lista.removeAllViews();
        LayoutInflater inflater = getLayoutInflater();
        int numero = 0;
        for (dev.allofus.fusioncore.tools.PassosDaFila.Passo passo : passos) {
            numero++;
            View linha = inflater.inflate(R.layout.item_passo_da_fila, lista, false);
            desenharPasso(linha, passo, numero, info);
            lista.addView(linha);
        }

        entrarBotao.setVisibility(info != null && info.naoVale() ? View.GONE : View.VISIBLE);
        if (info != null && info.euDono) {
            entrarBotao.setText(R.string.link_fila_copiar);
            entrarBotao.setEnabled(true);
            entrarBotao.setOnClickListener(v -> copiarLinkDaFila());
        } else if (info != null && info.euNaFila) {
            entrarBotao.setText(R.string.link_fila_abrir_jogo);
            entrarBotao.setEnabled(estado.temJogo);
            entrarBotao.setOnClickListener(v -> entrarPeloLink());
        } else {
            entrarBotao.setText(R.string.link_fila_entrar);
            entrarBotao.setEnabled(pronto && !entrandoNaFila);
            entrarBotao.setOnClickListener(v -> entrarPeloLink());
        }

        // Everything in place (on arrival, or on the way back from the last item): enter by itself, once, with a moment to read it.
        aviso.setVisibility(View.GONE);
        if (pronto && automaticoDoLink && !entrandoPeloLink) {
            automaticoDoLink = false;
            aviso.setText(info.euNaFila ? R.string.link_fila_ja_esta : R.string.link_fila_entrando_sozinho);
            aviso.setVisibility(View.VISIBLE);
            lista.postDelayed(() -> {
                if (folhaDoLink == folha && folha.isShowing() && !isFinishing()) entrarPeloLink();
            }, ESPERA_DO_AUTOMATICO_MS);
        }
    }

    private void desenharPasso(View linha, dev.allofus.fusioncore.tools.PassosDaFila.Passo passo, int numero,
                               dev.allofus.fusioncore.tools.LinkDaFila.Info info) {
        TextView marca = linha.findViewById(R.id.passo_marca);
        TextView titulo = linha.findViewById(R.id.passo_titulo);
        TextView detalhe = linha.findViewById(R.id.passo_detalhe);
        MaterialButton botao = linha.findViewById(R.id.passo_botao);
        dev.allofus.fusioncore.tools.PassosDaFila.Situacao s = passo.situacao;
        boolean ok = s == dev.allofus.fusioncore.tools.PassosDaFila.Situacao.OK;
        boolean aviso = s == dev.allofus.fusioncore.tools.PassosDaFila.Situacao.AVISO;
        boolean conferindo = s == dev.allofus.fusioncore.tools.PassosDaFila.Situacao.CONFERINDO;
        boolean depois = s == dev.allofus.fusioncore.tools.PassosDaFila.Situacao.DEPOIS;
        marca.setText(ok ? "✓" : aviso ? "!" : conferindo ? "…" : String.valueOf(numero));
        marca.setTextColor(ContextCompat.getColor(this, ok ? R.color.cricri_ok : aviso ? R.color.cricri_warning
                : depois || conferindo ? R.color.cricri_secundario : R.color.cricri_accent));
        linha.setAlpha(depois ? 0.55f : 1f);
        int tituloRes, faltaRes, botaoRes;
        Runnable acao;
        switch (passo.id) {
            case JOGO:
                tituloRes = R.string.link_fila_passo_jogo; faltaRes = R.string.link_fila_passo_jogo_falta;
                botaoRes = R.string.link_fila_passo_jogo_botao; acao = this::openGameStorePage;
                break;
            case CONTA:
                tituloRes = R.string.link_fila_passo_conta; faltaRes = R.string.link_fila_passo_conta_falta;
                botaoRes = R.string.link_fila_passo_conta_botao; acao = this::conectarOuAbrirSite;
                break;
            case LOGIN:
                tituloRes = R.string.link_fila_passo_login; faltaRes = R.string.link_fila_passo_login_falta;
                botaoRes = R.string.link_fila_passo_login_botao; acao = this::abrirLoginDoGoogle;
                break;
            case TWITCH:
                tituloRes = R.string.link_fila_passo_twitch;
                faltaRes = depois ? R.string.link_fila_passo_twitch_depois : R.string.link_fila_passo_twitch_falta;
                botaoRes = R.string.link_fila_passo_twitch_botao; acao = this::ligarTwitch;
                break;
            case MOD:
                tituloRes = R.string.link_fila_passo_mod; faltaRes = R.string.link_fila_passo_mod_falta;
                botaoRes = R.string.link_fila_passo_mod_botao; acao = this::ligarModDoServidor;
                break;
            case APP:
                tituloRes = R.string.link_fila_passo_app; faltaRes = R.string.link_fila_passo_app_falta;
                botaoRes = R.string.link_fila_passo_app_botao; acao = this::atualizarApp;
                break;
            case MODS_VERSAO:
                tituloRes = R.string.link_fila_passo_mods; faltaRes = R.string.link_fila_passo_mods_falta;
                botaoRes = R.string.link_fila_passo_mods_botao; acao = this::procurarModsNovos;
                break;
            case JANELINHA:
                tituloRes = R.string.link_fila_passo_janelinha; faltaRes = R.string.link_fila_passo_janelinha_falta;
                botaoRes = R.string.link_fila_passo_janelinha_botao; acao = this::permitirJanelinha;
                break;
            default:   // FILA
                tituloRes = R.string.link_fila_passo_fila; faltaRes = 0;
                botaoRes = R.string.link_fila_passo_fila_botao; acao = this::consultarLink;
                break;
        }
        titulo.setText(tituloRes);
        String texto;
        if (passo.id == dev.allofus.fusioncore.tools.PassosDaFila.Id.FILA) {
            texto = conferindo ? getString(R.string.link_fila_conferindo)
                    : info == null || info.status == 0 ? getString(R.string.link_fila_passo_fila_sem_resposta)
                    : info.naoVale() ? getString(R.string.link_fila_passo_fila_nao_vale)
                    : !info.aberta ? getString(R.string.link_fila_passo_fila_fechada)
                    : info.naFila > 0 ? getString(R.string.link_fila_passo_fila_na_fila, info.naFila)
                    : getString(R.string.link_fila_passo_fila_vazia);
        } else {
            texto = ok ? "" : conferindo ? getString(R.string.link_fila_conferindo) : getString(faltaRes);
        }
        detalhe.setText(texto);
        detalhe.setVisibility(texto.isEmpty() ? View.GONE : View.VISIBLE);
        boolean comBotao = s == dev.allofus.fusioncore.tools.PassosDaFila.Situacao.FALTA || aviso
                || (passo.id == dev.allofus.fusioncore.tools.PassosDaFila.Id.FILA && s == dev.allofus.fusioncore.tools.PassosDaFila.Situacao.ESPERA
                    && info != null && !info.naoVale());
        botao.setVisibility(comBotao ? View.VISIBLE : View.GONE);
        botao.setText(botaoRes);
        botao.setOnClickListener(v -> {
            permitirAutomaticoPeloToque();
            acao.run();
        });
    }

    private void entrarPeloLink() {
        dev.allofus.fusioncore.tools.LinkDaFila.Info info = infoDoLink;
        if (info == null || entrandoNaFila) return;
        entrandoPeloLink = true;
        dev.allofus.fusioncore.tools.LinkDaFila.esquecer(this);
        if (folhaDoLink != null) folhaDoLink.dismiss();
        if (info.euNaFila) jogar();
        else entrarNaFila(info.id, false);
    }

    private void ligarModDoServidor() {
        ModsManager.Mod servidor = modDoServidor();
        if (servidor != null) ModsManager.setEnabled(this, servidor, true);
        refresh();
        desenharPassoAPasso();
    }

    private void procurarModsNovos() {
        Toast.makeText(this, R.string.link_fila_procurando_mods, Toast.LENGTH_SHORT).show();
        ModsRemotos.verificar(this, true, () -> {
            if (isFinishing()) return;
            refresh();
            desenharPassoAPasso();
        });
    }

    private void permitirJanelinha() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.live_erro, Toast.LENGTH_SHORT).show();
        }
    }

    private void copiarLinkDaFila() {
        if (codigoDoLink == null) return;
        ClipboardManager area = getSystemService(ClipboardManager.class);
        if (area != null) area.setPrimaryClip(ClipData.newPlainText("Fila da live", dev.allofus.fusioncore.tools.LinkDaFila.urlDaPagina(codigoDoLink)));
        Toast.makeText(this, R.string.link_fila_copiado, Toast.LENGTH_SHORT).show();
    }

    // Back on this screen with an entry waiting (the key connected, the Twitch linked in the browser): go on with it.
    private void retomarFilaPendente() {
        String id = filaPendente();
        if (id != null) entrarNaFila(id, true);
    }

    private String filaPendente() {
        android.content.SharedPreferences p = getSharedPreferences(PREFS_FILA, MODE_PRIVATE);
        String id = p.getString("id", null);
        if (id == null || System.currentTimeMillis() - p.getLong("em", 0) > PENDENTE_VALE_MS) return null;
        return id;
    }

    private void guardarFilaPendente(String id) {
        getSharedPreferences(PREFS_FILA, MODE_PRIVATE).edit().putString("id", id).putLong("em", System.currentTimeMillis()).apply();
    }

    private void esquecerFilaPendente() {
        getSharedPreferences(PREFS_FILA, MODE_PRIVATE).edit().clear().apply();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) GameRuntime.inicioPorCima = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        atualizarSino(false);
        // (17/11) the "is live" notice: the periodic check, and (Android 13+) the notification permission, asked once with the key here
        dev.allofus.fusioncore.tools.AvisoDeLive.agendar(this);
        if (android.os.Build.VERSION.SDK_INT >= 33 && ChaveBr.temChave(this)
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !getSharedPreferences("aviso_de_live", MODE_PRIVATE).getBoolean("pediu", false)) {
            getSharedPreferences("aviso_de_live", MODE_PRIVATE).edit().putBoolean("pediu", true).apply();
            requestPermissions(new String[] { android.Manifest.permission.POST_NOTIFICATIONS }, 7201);
        }
        // The game may have been installed or updated while we were in the background.
        refresh();
        aquecerLogin();
        // (22/11) an entry in the queue waiting for the key or the Twitch goes on by itself on the way back
        retomarFilaPendente();
        // (06/12) the live queue link: the step-by-step asks again, or opens again if it was waiting
        retomarLink();
        // (07/12) Tester Fundador: once a day, with the CRICRI BR key, the server counts the closed-test days; the "you won" screen
        // shows once when the mark arrives (tools/TesterFundador)
        if (!GameRuntime.jogoAberto()) {
            dev.allofus.fusioncore.tools.TesterFundador.avisarEntrada(this, () -> TelaTesterFundador.mostrarSeGanhou(this));
        }
        if (jogarDepoisDaBateria) {
            jogarDepoisDaBateria = false;
            maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
            return;
        }
        // Mods from the site (signed catalog), in the background; the list redraws if something new arrived.
        ModsRemotos.verificar(this, false, () -> {
            if (!isFinishing()) refresh();
        });
        // (06/12) the game session that just ended counts towards the rating ask (only a long one, without the game closing by itself)
        if (!GameRuntime.jogoAberto()) {
            dev.allofus.fusioncore.tools.PedidoDeAvaliacao.fecharSessao(this,
                    dev.allofus.fusioncore.tools.RelatorioDeErro.novo(this) != null);
        }
        java.io.File erro = lancandoAgora ? null : dev.allofus.fusioncore.tools.RelatorioDeErro.novo(this);
        if (erro != null) {
            findViewById(R.id.selector_root).postDelayed(() -> {
                if (!isFinishing() && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) oferecerRelatorio(erro);
            }, 450);
        } else if (!lancandoAgora && !GameRuntime.jogoAberto() && pedirBateria(false)) {
            // one window at a time
        } else if (!lancandoAgora && !Guia.jaVisto(this)) {
            findViewById(R.id.selector_root).postDelayed(() -> {
                if (!isFinishing() && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) mostrarGuia();
            }, 450);
        } else if (!lancandoAgora && !Atalho.jaOferecido(this) && findGame() != null && Atalho.suportado(this)) {
            // once, after the guide: the shortcut that keeps the habit from opening the plain game
            findViewById(R.id.selector_root).postDelayed(() -> {
                if (!isFinishing() && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) oferecerAtalho();
            }, 600);
        } else if (!lancandoAgora && !GameRuntime.jogoAberto() && dev.allofus.fusioncore.tools.PedidoDeAvaliacao.horaDePedir(this, false)) {
            // (06/12) a good moment (3 long sessions or a replay exported), at most once every 30 days, only in the Play builds
            findViewById(R.id.selector_root).postDelayed(() -> {
                if (!isFinishing() && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) pedirAvaliacao();
            }, 600);
        }
        lancandoAgora = false;
    }

    // (21/12, "demora carregar") The next tap on JOGAR or "Entrar de novo" opens the login: have the browser ready (tools/AbaDoLogin).
    // Only for who already signed in on this phone and only while the login is expired.
    private void aquecerLogin() {
        Conta.Login login = Conta.carregar(this);
        boolean vaiPedir = findGame() != null && !GameRuntime.jogoAberto() && Conta.nomeLembrado(this) != null
                && (login == null || !login.valido());
        if (vaiPedir) dev.allofus.fusioncore.tools.AbaDoLogin.aquecer(this);
        else dev.allofus.fusioncore.tools.AbaDoLogin.soltar();
    }

    // Left for home, another app or the game: the browser is not needed. Left to open the login tab: it stays.
    @Override
    protected void onStop() {
        super.onStop();
        dev.allofus.fusioncore.tools.AbaDoLogin.saiuDaTela();
    }

    // (06/12, ele: "faça uma tela pra pedir avaliaçao nas regras da playstore") A plain question, the same for everyone: no stars, no
    // reward, no "gostou?" first. "Avaliar" opens the app's Play page; either answer waits 30 days.
    private void pedirAvaliacao() {
        dev.allofus.fusioncore.tools.PedidoDeAvaliacao.marcarPedido(this);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.avaliar_titulo)
                .setMessage(R.string.avaliar_texto)
                .setPositiveButton(R.string.avaliar_sim, (d, w) -> abrirPaginaNaLoja())
                .setNegativeButton(R.string.avaliar_agora_nao, null)
                .show();
    }

    // (22/12, ele: "pede pra desligar a otimização de bateria") Only for who waited in the live queue, once, with AGORA NÃO (tools/BateriaDaFila).
    // Either answer goes on: right after entering the queue, the game opens now or on the way back from the Android screen.
    private boolean jogarDepoisDaBateria;

    private boolean pedirBateria(boolean jogarDepois) {
        if (!dev.allofus.fusioncore.tools.BateriaDaFila.devePedir(this)) return false;
        dev.allofus.fusioncore.tools.BateriaDaFila.marcarPedido(this);
        boolean[] abriu = new boolean[1];
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.bateria_titulo)
                .setMessage(dev.allofus.fusioncore.tools.BateriaDaFila.texto())
                .setPositiveButton(R.string.bateria_abrir, (d, w) -> {
                    abriu[0] = dev.allofus.fusioncore.tools.BateriaDaFila.abrir(this);
                    jogarDepoisDaBateria = jogarDepois && abriu[0];
                })
                .setNegativeButton(R.string.bateria_agora_nao, null)
                .setOnDismissListener(d -> {
                    if (jogarDepois && !abriu[0] && !isFinishing()) maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
                })
                .show();
        return true;
    }

    private void abrirPaginaNaLoja() {
        if (!dev.allofus.fusioncore.tools.PedidoDeAvaliacao.abrirPagina(this)) {
            Toast.makeText(this, R.string.conta_sem_navegador, Toast.LENGTH_LONG).show();
        }
    }

    // CriCri Mods (11/11): the app or the game closed by itself last time. The player chooses to share or copy the report; nothing is sent by us.
    private void oferecerRelatorio(java.io.File erro) {
        dev.allofus.fusioncore.tools.RelatorioDeErro.marcarVisto(this, erro);
        String texto = dev.allofus.fusioncore.tools.RelatorioDeErro.montar(this, erro);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.relatorio_titulo)
                .setMessage(R.string.relatorio_texto)
                .setPositiveButton(R.string.relatorio_mandar, (d, w) -> {
                    Intent enviar = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.relatorio_assunto))
                            .putExtra(Intent.EXTRA_TEXT, texto);
                    try { startActivity(Intent.createChooser(enviar, getString(R.string.relatorio_mandar))); }
                    catch (Exception e) { copiarRelatorio(texto); }
                })
                // (11/11, ele: "menos complexidade") two buttons: the phone's share sheet already offers "Copiar"; without any app to
                // share with, "Mandar" copies by itself (the catch above)
                .setNegativeButton(R.string.relatorio_agora_nao, null)
                .show();
    }

    private void copiarRelatorio(String texto) {
        android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.relatorio_assunto), texto));
        android.widget.Toast.makeText(this, R.string.relatorio_copiado, android.widget.Toast.LENGTH_SHORT).show();
    }

    // First-run guide (also from "Como usar o app" at the bottom). (11/11, ele: "menos texto, menos complexidade") Two steps, not four:
    // the account is optional, and JOGAR. The game's line and the mods' rows say what they are on the screen itself; "gráficos e
    // FPS ficam dentro do jogo" is in the details of the Otimização mod ("Onde fica").
    private void mostrarGuia() {
        // without the game the one thing to do is on the button; the guide waits for the game (it is not marked as seen)
        if (findGame() == null) return;
        // (0.3.7, ele: "um tutorialzinho melhor e rapido de logar no google, twitch, e jogar comigo") three steps over the real
        // blocks of "Início"; a step that is already done says "Feito"
        if (aba != R.id.nav_inicio) ((MaterialButtonToggleGroup) findViewById(R.id.navegacao)).check(R.id.nav_inicio);
        Conta.Login login = Conta.carregar(this);
        Guia.mostrar(this, java.util.Arrays.asList(
                new Guia.Passo(findViewById(R.id.bloco_conta), R.string.guia_google_titulo, R.string.guia_google_texto)
                        .feito(login != null && login.valido()),
                new Guia.Passo(findViewById(R.id.bloco_twitch), R.string.guia_twitch_titulo, R.string.guia_twitch_texto)
                        .feito(twitchLigada).comCabecalho(findViewById(R.id.inicio_jogar_titulo)),
                new Guia.Passo(findViewById(R.id.bloco_fila), R.string.guia_fila_titulo, R.string.guia_fila_texto)));
    }

    private void refresh() {
        // Durante o download, não reler/limpar o cache que a tarefa está escrevendo.
        if (!atualizacao.ocupada() && !atualizacao.pronto) {
            AtualizacaoDoApp.Oferta oferta = AtualizacaoDoApp.disponivel(this, BuildConfig.VERSION_CODE);
            if (oferta == null || atualizacao.oferta == null || oferta.versionCode != atualizacao.oferta.versionCode)
                atualizacao.erro = 0;
            atualizacao.oferta = oferta;
        }
        mostrarAtualizacao();
        // (06/12) canal de atualização (Estável / Beta) no fim da aba Mods
        dev.allofus.fusioncore.tools.TelaDoCanal.desenhar(this, this::refresh);
        PackageInfo game = findGame();
        String gameVersion = game != null ? game.versionName : null;
        versaoDoJogo = gameVersion;
        catalogo = ModsManager.catalog(this);

        ImageView icon = findViewById(R.id.game_icon);
        TextView status = findViewById(R.id.game_status);
        if (game != null) {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(game.applicationInfo));
            boolean conferido = modsConferidos(gameVersion);
            // (11/11, ele: "menos texto") the version number left this line: it is in "Sobre" (the i up there) and, for a mod that
            // was not checked on it, in that mod's details
            status.setText(conferido ? R.string.jogo_pronto : R.string.jogo_nao_conferido);
            status.setTextColor(ContextCompat.getColor(this, conferido ? R.color.cricri_ok : R.color.cricri_warning));
            Log.i(TAG, "Among Us installed: " + gameVersion);
        } else {
            icon.setImageResource(R.drawable.ic_jogo_ausente);
            status.setText(R.string.game_not_installed);
            status.setTextColor(ContextCompat.getColor(this, R.color.cricri_erro));
        }
        // without the game, the one action becomes installing it: no account, no shortcut and no guide to offer yet
        findViewById(R.id.play_button).setVisibility(game != null ? View.VISIBLE : View.GONE);
        // the shortcut button is there only while there is something to do: it leaves once the shortcut is on the home screen
        findViewById(R.id.atalho_button).setVisibility(
                game != null && Atalho.suportado(this) && !atalhoNaTelaInicial() ? View.VISIBLE : View.GONE);
        findViewById(R.id.install_game_button).setVisibility(game != null ? View.GONE : View.VISIBLE);
        findViewById(R.id.secao_conta).setVisibility(aba == R.id.nav_conta ? View.VISIBLE : View.GONE);
        findViewById(R.id.tutorial_link).setVisibility(game != null ? View.VISIBLE : View.GONE);
        // (0.3.7) the essentials of "Início" (account, Twitch and queue, mods) come with the game; without it, only installing
        findViewById(R.id.inicio_essencial).setVisibility(game != null ? View.VISIBLE : View.GONE);

        populateConta();
        if (aba != R.id.nav_mods) populateChaveBr();
        populateLive();
        modsProntos = false;
        if (aba == R.id.nav_mods) populateMods(gameVersion);
        if (aba == R.id.nav_inicio) populateModsDoInicio();
        atualizarResumo(game != null);
    }

    // The "Among Us (mod)" shortcut is pinned on the home screen (the launcher tells the system; a launcher that does not answer
    // counts as "not there", and the button stays).
    private boolean atalhoNaTelaInicial() {
        try {
            for (androidx.core.content.pm.ShortcutInfoCompat atalho : androidx.core.content.pm.ShortcutManagerCompat
                    .getShortcuts(this, androidx.core.content.pm.ShortcutManagerCompat.FLAG_MATCH_PINNED)) {
                if (Atalho.ID.equals(atalho.getId())) return true;
            }
        } catch (Exception e) {
            Log.w(TAG, "nao li os atalhos da tela inicial: " + e.getClass().getSimpleName());
        }
        return false;
    }

    // every mod that is on was checked on this game version
    private boolean modsConferidos(String gameVersion) {
        for (ModsManager.Mod mod : catalogo) {
            if (!mod.hidden && ModsManager.isEnabled(this, mod) && !mod.supportsGame(gameVersion)) return false;
        }
        return true;
    }

    // The line above JOGAR: who the game logs in as and how many mods are on.
    private void atualizarResumo(boolean temJogo) {
        TextView resumo = findViewById(R.id.jogar_resumo);
        if (!temJogo) {
            resumo.setText(R.string.resumo_sem_jogo);
            return;
        }
        Conta.Login login = Conta.carregar(this);
        String quem = login != null && login.valido()
                ? (login.nome.isEmpty() ? getString(R.string.conta_sem_nome) : login.nome)
                : getString(R.string.resumo_convidado);
        int ligados = 0;
        for (ModsManager.Mod mod : catalogo) {
            // (06/12) every mod that runs and is on the list: the "Sempre ligado" ones count too
            if (mod.hidden ? mod.listed : ModsManager.isEnabled(this, mod)) ligados++;
        }
        String mods = ligados == 0 ? getString(R.string.resumo_sem_mods)
                : ligados == 1 ? getString(R.string.resumo_um_mod)
                : getString(R.string.resumo_mods_format, ligados);
        String linha = getString(R.string.resumo_format, quem, mods);
        boolean faltaBr = login != null && login.valido() && !ChaveBr.temChave(this);
        resumo.setText(faltaBr ? getString(R.string.resumo_falta_br, linha) : linha);

        // (21/12, login fácil; protótipo 01) the big button says the next step
        MaterialButton jogar = findViewById(R.id.play_button);
        if (login == null && Conta.nomeLembrado(this) == null && Conta.recusado(this) == null && !EntradaRapidaActivity.prefereConvidado(this)) {
            jogar.setText(R.string.login_folha_entrar);
        } else if (login != null && login.valido()) {
            jogar.setText(faltaBr ? jogarEm2Linhas(R.string.jogar_ligar_br) : getString(R.string.play));
        } else {
            jogar.setText(Conta.nomeLembrado(this) != null ? jogarEm2Linhas(R.string.jogar_entrar_de_novo) : getString(R.string.play));
        }
    }

    // "JOGAR" big and, under it, what else this tap does.
    private CharSequence jogarEm2Linhas(int segunda) {
        String jogar = getString(R.string.play);
        android.text.SpannableString texto = new android.text.SpannableString(jogar + "\n" + getString(segunda));
        int fim = texto.length();
        texto.setSpan(new android.text.style.RelativeSizeSpan(0.65f), jogar.length() + 1, fim, 0);
        texto.setSpan(new android.text.style.MetricAffectingSpan() {
            @Override public void updateMeasureState(android.text.TextPaint p) { p.setTypeface(android.graphics.Typeface.DEFAULT); }
            @Override public void updateDrawState(android.text.TextPaint p) { p.setTypeface(android.graphics.Typeface.DEFAULT); }
        }, jogar.length() + 1, fim, 0);
        return texto;
    }

    // ---- (21/12, login fácil; protótipo aprovado 14/12, folha 01) "Sua conta" in numbered steps: ✓ done, orange = the next one, lock = not yet ----

    private static final int DEPOIS = 0, AGORA = 1, FEITO = 2, TRAVADO = 3;

    private void pintarPassos() {
        Conta.Login login = Conta.carregar(this);
        boolean google = login != null && login.valido(), br = ChaveBr.temChave(this);
        pintarPasso(1, R.id.passo1_cartao, R.id.passo1_marca, R.id.passo1_barra, google ? FEITO : AGORA);
        pintarPasso(2, R.id.passo2_cartao, R.id.passo2_marca, R.id.passo2_barra, br ? FEITO : google ? AGORA : DEPOIS);
        pintarPasso(3, R.id.passo3_cartao, R.id.passo3_marca, R.id.passo3_barra, !br ? TRAVADO : twitchLigada ? FEITO : DEPOIS);
        ((TextView) findViewById(R.id.passo3_titulo)).setTextColor(ContextCompat.getColor(this, br ? R.color.cricri_texto : R.color.cricri_secundario));
        // the mini steps start with JOGAR: they make sense once the Google login is there
        findViewById(R.id.chave_br_passos).setVisibility(google && !br ? View.VISIBLE : View.GONE);
        int prontos = (google ? 1 : 0) + (br ? 1 : 0);
        TextView selo = findViewById(R.id.passos_selo);
        selo.setText(prontos == 2 ? getString(R.string.passos_todos) : getString(R.string.passos_prontos, prontos));
        int cor = ContextCompat.getColor(this, prontos > 0 ? R.color.cricri_passo_feito : R.color.cricri_secundario);
        selo.setTextColor(cor);
        ((android.graphics.drawable.GradientDrawable) selo.getBackground().mutate())
                .setStroke(Math.max(1, Math.round(getResources().getDisplayMetrics().density)), cor);
    }

    private void pintarPasso(int numero, int cartao, int marca, int barra, int estado) {
        findViewById(cartao).setBackgroundResource(estado == AGORA ? R.drawable.bg_cartao_passo_agora : R.drawable.bg_cartao_passo);
        int fundo = estado == FEITO ? R.color.cricri_passo_feito : estado == AGORA ? R.color.cricri_accent : R.color.cricri_tile;
        findViewById(barra).setBackgroundTintList(ContextCompat.getColorStateList(this, fundo));
        android.view.ViewGroup bola = findViewById(marca);
        bola.setBackgroundTintList(ContextCompat.getColorStateList(this, fundo));
        android.widget.ImageView desenho = (android.widget.ImageView) bola.getChildAt(0);
        TextView texto = (TextView) bola.getChildAt(1);
        boolean comDesenho = estado == FEITO || estado == TRAVADO;
        desenho.setVisibility(comDesenho ? View.VISIBLE : View.GONE);
        texto.setVisibility(comDesenho ? View.GONE : View.VISIBLE);
        if (comDesenho) {
            desenho.setImageResource(estado == FEITO ? R.drawable.ic_passo_feito : R.drawable.ic_cadeado);
            desenho.setImageTintList(ContextCompat.getColorStateList(this, estado == FEITO ? R.color.cricri_sobre_feito : R.color.cricri_secundario));
        } else {
            texto.setText(String.valueOf(numero));
            texto.setTextColor(ContextCompat.getColor(this, estado == AGORA ? R.color.cricri_sobre_accent : R.color.cricri_texto));
        }
        bola.setContentDescription(estado == FEITO ? getString(R.string.passo_feito)
                : getString(estado == TRAVADO ? R.string.passo_travado : R.string.passo_numero, numero));
    }

    private static final int AVISAR_MINUTOS = 10;

    // "Conta": who the game will log in as. The token itself is never shown.
    private void populateConta() {
        Conta.Login login = Conta.carregar(this);
        TextView avatar = findViewById(R.id.conta_avatar);
        TextView nome = findViewById(R.id.conta_nome);
        TextView status = findViewById(R.id.conta_status);
        MaterialButton entrar = findViewById(R.id.conta_entrar);
        String[] recusado = login == null ? Conta.recusado(this) : null;
        // The last account, kept after its login expires: "Entrar de novo" goes straight back to it.
        String lembrado = Conta.nomeLembrado(this);
        boolean naConta = aba == R.id.nav_conta;
        int corStatus = R.color.cricri_warning;
        String nomeConta;
        entrar.setVisibility(View.VISIBLE);
        if (login != null && login.valido()) {
            nomeConta = login.nome.isEmpty() ? getString(R.string.conta_sem_nome) : login.nome;
            String hora = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(login.expiraEmMs));
            status.setText(getString(naConta ? R.string.conta_passo_format : R.string.conta_valido_format, hora));
            corStatus = 0;
            // (11/11, ele: "menos complexidade") a login that is valid asks for nothing: the action is JOGAR. "Renovar" left the
            // screen and lives in the ⋮ of the account ("Renovar o login").
            entrar.setVisibility(View.GONE);
            // (21/12) about to expire: say it before, with the button, so the next JOGAR does not stop for the login
            long minutos = (login.expiraEmMs - System.currentTimeMillis()) / 60_000L;
            if (minutos < AVISAR_MINUTOS) {
                status.setText(getResources().getQuantityString(R.plurals.conta_vence_em, (int) minutos, (int) minutos));
                corStatus = R.color.cricri_warning;
                entrar.setText(R.string.conta_renovar_curto);
                entrar.setVisibility(View.VISIBLE);
            }
        } else if (recusado != null) {
            nomeConta = recusado[0].isEmpty() ? getString(R.string.conta_sem_nome) : recusado[0];
            String motivo = recusado[1].trim();
            status.setText(motivo.isEmpty() || motivo.length() > 40 ? getString(R.string.conta_recusado_curto)
                    : getString(R.string.conta_recusado_format, motivo));
            entrar.setText(R.string.conta_entrar_de_novo);
        } else if (login != null || lembrado != null) {
            String n = login != null ? login.nome : lembrado;
            nomeConta = n.isEmpty() ? getString(R.string.conta_sem_nome) : n;
            status.setText(R.string.conta_vencido_curto);
            entrar.setText(R.string.conta_entrar_de_novo);
        } else {
            nomeConta = null;
            status.setText(naConta ? R.string.conta_passo_convidado : R.string.conta_convidado_status);
            corStatus = 0;
            entrar.setText(R.string.conta_entrar_curto);
        }
        nome.setText(nomeConta != null ? nomeConta : getString(R.string.conta_convidado_nome));
        avatar.setText(nomeConta != null && !nomeConta.isEmpty() ? nomeConta.substring(0, 1).toUpperCase() : "?");
        // amber only when something needs doing (expired or refused); otherwise the normal secondary text
        status.setTextColor(corStatus != 0 ? ContextCompat.getColor(this, corStatus) : corSecundaria());
        TextView trocar = findViewById(R.id.conta_trocar);
        trocar.setText(nomeConta != null ? R.string.conta_trocar : R.string.conta_ajuda);
        trocar.setContentDescription(getString(R.string.conta_mais));
        trocar.setOnClickListener(this::menuDaConta);
        pintarPassos();
    }

    private int corSecundaria() {
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.textColorSecondary, tv, true);
        return tv.resourceId != 0 ? ContextCompat.getColor(this, tv.resourceId) : tv.data;
    }

    // "Entrar": the first time, say what will happen (the step people miss is the ✓); after that, go.
    private void entrar() {
        if (Conta.nomeLembrado(this) != null) {
            Toast.makeText(this, R.string.login_lembrete, Toast.LENGTH_LONG).show();
            abrirLoginDoGoogle();
            return;
        }
        explicarLogin(false);
    }

    // The sheet with the 3 steps, from the account row (the game does not open by itself after it).
    private void explicarLogin(boolean dica) {
        FolhaDoLogin.mostrar(this, Conta.nomeLembrado(this) != null, false, dica, this::abrirLoginDoGoogle, null, null);
    }

    private void menuDaConta(View ancora) {
        android.widget.PopupMenu menu = new android.widget.PopupMenu(this, ancora);
        Conta.Login atual = Conta.carregar(this);
        // with a valid login the "Renovar" button is not on the screen any more: it is the first item here
        if (atual != null && atual.valido()) menu.getMenu().add(0, 4, 0, R.string.conta_renovar);
        if (atual != null || Conta.nomeLembrado(this) != null) menu.getMenu().add(0, 5, 0, R.string.conta_menu_outra);
        menu.getMenu().add(0, 1, 1, R.string.conta_menu_como);
        menu.getMenu().add(0, 2, 2, R.string.conta_menu_colar);
        boolean temConta = atual != null || Conta.recusado(this) != null || Conta.nomeLembrado(this) != null;
        if (temConta) menu.getMenu().add(0, 3, 3, R.string.conta_menu_sair);
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 4:
                    entrar();
                    return true;
                case 5:
                    if (abrirLoginDoGoogle(true)) Toast.makeText(this, R.string.login_lembrete, Toast.LENGTH_LONG).show();
                    return true;
                case 1:
                    explicarLogin(true);
                    return true;
                case 2:
                    colarEndereco();
                    return true;
                case 3:
                    Conta.sair(this);
                    EntradaRapidaActivity.preferirConvidado(this);   // the toast says "O jogo entra como convidado": JOGAR must do just that
                    Toast.makeText(this, R.string.conta_sair_feito, Toast.LENGTH_SHORT).show();
                    refresh();
                    return true;
                default:
                    return false;
            }
        });
        menu.show();
    }

    private boolean abrirLoginDoGoogle() {
        return abrirLoginDoGoogle(false);
    }

    private boolean abrirLoginDoGoogle(boolean outraConta) {
        EntradaRapidaActivity.marcarVoltarParaAConta(this, aba == R.id.nav_conta);
        if (Conta.abrirLogin(this, outraConta)) return true;
        Toast.makeText(this, R.string.conta_sem_navegador, Toast.LENGTH_LONG).show();
        return false;
    }

    // ---- the CRICRI BR mod key (tools/ChaveBr): pasted from the site, kept encrypted ----

    private void populateChaveBr() {
        boolean tem = ChaveBr.temChave(this);
        ((TextView) findViewById(R.id.chave_br_status)).setText(tem ? R.string.chave_br_ligada : R.string.chave_br_sem);
        MaterialButton botao = findViewById(R.id.chave_br_botao);
        String aguardando = tem ? null : dev.allofus.fusioncore.tools.ConectarBr.linkEmAndamento();
        // The account links by itself in the first CRICRI BR lobby (the card says so, with the 3 steps). The button exists only while a link
        // opened on the site waits to be confirmed ("Abrir site"); starting one is in "Como funciona?" → "Ligar pelo site". (11/11, ele: "menos complexidade") A linked account shows "Ligada" and nothing to press: erasing
        // the key was a filled "Apagar" beside it, the loudest thing of the block, done in one tap with no question; it is in the ⋮ now.
        botao.setVisibility(aguardando != null ? View.VISIBLE : View.GONE);
        View mais = findViewById(R.id.chave_br_mais);
        mais.setVisibility(tem ? View.VISIBLE : View.GONE);
        mais.setOnClickListener(this::menuDaChaveBr);
        // (06/12) the level needs the CRICRI BR account: without it the line above says so and the button logs in
        findViewById(R.id.conta_nivel).setVisibility(tem ? View.VISIBLE : View.GONE);
        TextView outroJeito = findViewById(R.id.chave_br_colar_link);
        outroJeito.setVisibility(tem ? View.GONE : View.VISIBLE);
        outroJeito.setOnClickListener(v -> { colarChaveBr(); populateChaveBr(); });
        TextView ajuda = findViewById(R.id.chave_br_ajuda_link);
        ajuda.setVisibility(tem ? View.GONE : View.VISIBLE);
        ajuda.setOnClickListener(v -> comoLigarBr());
        botao.setOnClickListener(v -> conectarOuAbrirSite());
        populateTwitchBr(tem);
        pintarPassos();
        atualizarResumo(versaoDoJogo != null);   // the key came or went: the big button says the next step
        findViewById(R.id.live_guia_link).setOnClickListener(v -> mostrarGuiaDaLive());
    }

    // "Como funciona?": it links by itself; the site is the other way (one confirmation there), and the key by hand is the last one.
    private void comoLigarBr() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.chave_br_ajuda)
                .setMessage(R.string.chave_br_como_texto)
                .setPositiveButton(R.string.chave_br_pelo_site, (d, w) -> conectarOuAbrirSite())
                .setNegativeButton(R.string.conta_fechar, null)
                .show();
    }

    private void conectarOuAbrirSite() {
        String link = dev.allofus.fusioncore.tools.ConectarBr.linkEmAndamento();
        if (link != null && !ChaveBr.temChave(this)) abrirNoNavegador(link);
        else if (!ChaveBr.temChave(this)) conectarBr();
        populateChaveBr();
    }

    // (0.3.7) The Twitch block in "Início" has no "Conectar" of the CRICRI BR above it: without that account its own button does
    // the same as the one in "Conta" (in "Conta" it stays hidden: the real one is right there).
    private void botaoConectarDoInicio() {
        MaterialButton conectar = findViewById(R.id.twitch_br_conectar);
        boolean semChaveNoInicio = !ChaveBr.temChave(this) && aba != R.id.nav_conta;
        conectar.setVisibility(semChaveNoInicio ? View.VISIBLE : View.GONE);
        // (06/12) "Ligue o CRICRI BR primeiro..." only in "Conta": in "Início" the button below already says it
        findViewById(R.id.twitch_br_status).setVisibility(semChaveNoInicio ? View.GONE : View.VISIBLE);
        conectar.setText(dev.allofus.fusioncore.tools.ConectarBr.linkEmAndamento() != null
                ? R.string.chave_br_abrir_de_novo : R.string.twitch_conectar_br);
        conectar.setOnClickListener(v -> conectarOuAbrirSite());
    }

    // ---- (17/11, ele: "vai ter um guia simples de como jogar em live, ali no login da twitch e pra jogar em live tem que ativar todos os
    // mods") Poucos passos e o botão que liga todos os mods de uma vez, dizendo se falta algum chegar do site. ----

    private void mostrarGuiaDaLive() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.live_guia_titulo)
                .setMessage(R.string.live_guia_texto)
                .setNegativeButton(R.string.conta_fechar, null)
                .setPositiveButton(R.string.live_guia_ativar, (d, w) -> ativarTodosOsMods())
                .show();
    }

    // Liga todos os mods da lista (os escondidos já ficam ligados) e conta os do catálogo do site que ainda não chegaram a este celular.
    private void ativarTodosOsMods() {
        int ligados = 0;
        java.util.Set<String> aqui = new java.util.HashSet<>();
        for (ModsManager.Mod m : ModsManager.catalog(this)) {
            aqui.add(m.id);
            if (m.hidden || !m.listed) continue;
            if (!ModsManager.isEnabled(this, m)) ModsManager.setEnabled(this, m, true);
            ligados++;
        }
        java.util.List<String> faltam = new java.util.ArrayList<>();
        ModsRemotos.Catalogo site = ModsRemotos.atual(this);
        if (site != null) {
            for (org.json.JSONObject e : site.mods) {
                String id = e.optString("id", "");
                if (e.optBoolean("retirado", false) || id.isEmpty() || aqui.contains(id)) continue;
                if (!e.optBoolean("listed", !e.optBoolean("hidden", false))) continue;
                faltam.add(e.optString("name", id));
            }
        }
        refresh();
        String texto = faltam.isEmpty() ? getString(R.string.live_guia_todos_ligados, ligados)
                : getString(R.string.live_guia_faltam, ligados, android.text.TextUtils.join(", ", faltam));
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.live_guia_titulo)
                .setMessage(texto)
                .setPositiveButton(R.string.conta_fechar, null)
                .show();
        if (!faltam.isEmpty()) ModsRemotos.verificar(this, true, () -> {
            if (!isFinishing()) refresh();
        });
    }

    // ---- (17/11) the Twitch of the CRICRI BR account (tools/TwitchBr): linked here, in the system browser; the server ties it to the key ----

    private boolean twitchLigada;
    private boolean foiLigarTwitch;
    private String twitchNome = "";

    // The name once linked, or "Ligar a Twitch". Asked again on every return to the home screen (the browser comes back through onResume).
    private void populateTwitchBr(boolean temChave) {
        // (26/11) its own row under CRICRI BR, always on screen: without the CRICRI BR account it is faded and says to link that first
        // (the Twitch lives in that account); with it, the account's Twitch shows up by itself ("Ligada: nome") or LIGAR appears
        TextView status = findViewById(R.id.twitch_br_status);
        MaterialButton ligar = findViewById(R.id.twitch_br_ligar);
        View bloco = findViewById(R.id.bloco_twitch);
        status.setTextColor(corSecundaria());
        botaoConectarDoInicio();
        if (!temChave) {
            twitchLigada = false;
            bloco.setAlpha(1f);
            status.setText(R.string.twitch_precisa_br);
            ligar.setVisibility(View.GONE);
            return;
        }
        bloco.setAlpha(1f);
        if (!twitchLigada) status.setText(R.string.twitch_conferindo);
        ligar.setOnClickListener(v -> ligarTwitch());
        dev.allofus.fusioncore.tools.TwitchBr.estado(this, e -> {
            if (isDestroyed() || !ChaveBr.temChave(this)) return;
            twitchLigada = e.conhecido && e.ligada;
            twitchNome = e.nome;
            if (!e.conhecido) status.setText(R.string.twitch_sem_servidor);
            else if (e.ligada) {
                status.setText(getString(R.string.twitch_ligada_na_br, e.nome.isEmpty() ? "sim" : e.nome));
                status.setTextColor(ContextCompat.getColor(this, R.color.cricri_ok));
            } else status.setText(foiLigarTwitch ? R.string.twitch_voltou_sem_ligar : R.string.twitch_nao_ligada);
            ligar.setVisibility(e.conhecido && !e.ligada ? View.VISIBLE : View.GONE);
            pintarPassos();
        });
    }

    private void ligarTwitch() {
        View botao = findViewById(R.id.twitch_br_ligar);
        botao.setEnabled(false);   // two quick taps would open the browser twice
        dev.allofus.fusioncore.tools.TwitchBr.ligar(this, r -> {
            botao.setEnabled(true);
            if (isDestroyed()) return;
            if (r.url != null) {
                foiLigarTwitch = true;   // back without it, the line says what usually goes wrong
                Toast.makeText(this, R.string.twitch_br_abrindo, Toast.LENGTH_LONG).show();
                abrirNoNavegador(r.url);
            } else {
                Toast.makeText(this, r.problema != null && !r.problema.isEmpty() ? r.problema : getString(R.string.twitch_br_erro), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void confirmarDesligarTwitch() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.twitch_br_desligar_titulo)
                .setMessage(getString(R.string.twitch_br_desligar_texto, twitchNome))
                .setNegativeButton(R.string.conta_fechar, null)
                .setPositiveButton(R.string.twitch_br_desligar_sim, (d, w) -> dev.allofus.fusioncore.tools.TwitchBr.desligar(this, ok -> {
                    if (isDestroyed()) return;
                    Toast.makeText(this, ok ? R.string.twitch_br_desligada : R.string.twitch_br_erro, Toast.LENGTH_SHORT).show();
                    populateChaveBr();
                }))
                .show();
    }

    // The ⋮ of a linked CRICRI BR account: the one thing left to do with it.
    private void menuDaChaveBr(View ancora) {
        android.widget.PopupMenu menu = new android.widget.PopupMenu(this, ancora);
        menu.getMenu().add(0, 1, 0, R.string.chave_br_apagar);
        if (twitchLigada) menu.getMenu().add(0, 2, 1, R.string.twitch_br_desligar);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 2) {
                confirmarDesligarTwitch();
                return true;
            }
            ChaveBr.apagar(this);
            Toast.makeText(this, R.string.chave_br_apagada, Toast.LENGTH_SHORT).show();
            populateChaveBr();
            populateLive();
            return true;
        });
        menu.show();
    }

    // One tap: the site confirms in this phone's browser and the key arrives by itself. Pasting by hand stays as the fallback.
    private void conectarBr() {
        View botao = findViewById(R.id.chave_br_botao);
        View doInicio = findViewById(R.id.twitch_br_conectar);
        botao.setEnabled(false);   // two quick taps would open the site twice
        doInicio.setEnabled(false);
        mostrarLigando();
        Toast.makeText(this, R.string.chave_br_abrindo, Toast.LENGTH_LONG).show();
        dev.allofus.fusioncore.tools.ConectarBr.comecar(this, url -> {
            abrirNoNavegador(url);
            botao.setEnabled(true);
            doInicio.setEnabled(true);
            if (!isDestroyed()) { populateChaveBr(); mostrarLigando(); }
        }, como -> {
            botao.setEnabled(true);
            doInicio.setEnabled(true);
            if (isDestroyed()) return;
            if (como == dev.allofus.fusioncore.tools.ConectarBr.CONECTADA) ligandoPronto(); else fecharLigando();
            populateChaveBr();
            switch (como) {
                case dev.allofus.fusioncore.tools.ConectarBr.CONECTADA:
                    populateChaveBr();
                    populateLive();
                    retomarFilaPendente();
                    if (folhaDoLink != null && folhaDoLink.isShowing()) consultarLink();
                    break;
                case dev.allofus.fusioncore.tools.ConectarBr.RECUSADA:
                    Toast.makeText(this, R.string.chave_br_recusada, Toast.LENGTH_LONG).show();
                    break;
                case dev.allofus.fusioncore.tools.ConectarBr.VENCEU:
                    Toast.makeText(this, R.string.chave_br_venceu, Toast.LENGTH_LONG).show();
                    break;
                default:
                    Toast.makeText(this, R.string.chave_br_sem_servidor, Toast.LENGTH_LONG).show();
                    break;
            }
        });
    }

    // ---- (0.3.7, ele: "faça o botao logar no cricribr ... com tela de carregamento") The app's own loading screen over everything
    // while the CRICRI BR account links: "Ligando sua conta…" from the tap until the key arrives, then "Conta ligada". It is the
    // same link as before (ConectarBr: the site confirms in the browser); what the fast one through the game needs is in
    // docs/LOGAR-RAPIDO.md. ----

    View telaLigando;

    void mostrarLigando() {
        if (telaLigando == null) {
            android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
            telaLigando = LayoutInflater.from(this).inflate(R.layout.view_ligando, decor, false);
            decor.addView(telaLigando);
            Utilities.applyWindowInsets(telaLigando, 0);
            telaLigando.requestApplyInsets();
            telaLigando.findViewById(R.id.ligando_cancelar).setOnClickListener(v -> cancelarLigando());
            telaLigando.findViewById(R.id.ligando_abrir).setOnClickListener(v -> {
                String link = dev.allofus.fusioncore.tools.ConectarBr.linkEmAndamento();
                if (link != null) abrirNoNavegador(link);
            });
        }
        // the site's page is known: back from the browser without confirming, the same page opens again from here
        telaLigando.findViewById(R.id.ligando_abrir).setVisibility(
                dev.allofus.fusioncore.tools.ConectarBr.linkEmAndamento() != null ? View.VISIBLE : View.GONE);
    }

    void ligandoPronto() {
        if (telaLigando == null) return;
        View tela = telaLigando;
        tela.findViewById(R.id.ligando_progresso).setVisibility(View.GONE);
        tela.findViewById(R.id.ligando_texto).setVisibility(View.GONE);
        tela.findViewById(R.id.ligando_abrir).setVisibility(View.GONE);
        TextView titulo = tela.findViewById(R.id.ligando_titulo);
        titulo.setText(R.string.ligando_pronto);
        titulo.setTextColor(ContextCompat.getColor(this, R.color.cricri_ok));
        MaterialButton fechar = tela.findViewById(R.id.ligando_cancelar);
        fechar.setText(R.string.conta_fechar);
        fechar.setOnClickListener(v -> fecharLigando());
        // long enough to read; the button is there for who does not want to wait
        tela.postDelayed(() -> { if (telaLigando == tela) fecharLigando(); }, 2500);
    }

    private void cancelarLigando() {
        // "Conta ligada" on screen: there is nothing to cancel any more
        if (!ChaveBr.temChave(this)) dev.allofus.fusioncore.tools.ConectarBr.cancelar();
        findViewById(R.id.chave_br_botao).setEnabled(true);
        findViewById(R.id.twitch_br_conectar).setEnabled(true);
        fecharLigando();
        populateChaveBr();
    }

    void fecharLigando() {
        if (telaLigando == null) return;
        ((android.view.ViewGroup) telaLigando.getParent()).removeView(telaLigando);
        telaLigando = null;
    }

    // ---- (06/12, ele: "tbm tava precisando de uma central de notificaçoes do cricrimods") The notification center: the bell in the
    // header with the count of new notices, and the sheet (tools/TelaDaCentral) that reads the server's /api/mod/avisos. ----

    private static final long SINO_INTERVALO_MS = 60_000L;
    private long sinoOlhadoEm;
    private dev.allofus.fusioncore.tools.CentralDeAvisos.Leitura ultimaDoSino;

    private void abrirCentralDeAvisos() {
        dev.allofus.fusioncore.tools.CentralDeAvisos.fecharNoAndroid(this);
        dev.allofus.fusioncore.tools.TelaDaCentral.abrir(this, this::abrirDestinoDoAviso, () -> atualizarSino(true));
    }

    private boolean avisosSePedidos(Intent intent) {
        if (intent != null && intent.getBooleanExtra(EXTRA_ABRIR_SABADO, false)) {
            // (06/12) the Sábado CriCri notice: straight to its sheet
            intent.removeExtra(EXTRA_ABRIR_SABADO);
            dev.allofus.fusioncore.tools.TelaDoSabado.abrir(this, this::abrirDestinoDoAviso);
            return true;
        }
        if (intent == null || !intent.getBooleanExtra(EXTRA_ABRIR_AVISOS, false)) return false;
        intent.removeExtra(EXTRA_ABRIR_AVISOS);
        abrirCentralDeAvisos();
        return true;
    }

    private void abrirDestinoDoAviso(String destino) {
        if (dev.allofus.fusioncore.tools.CentralDeAvisos.NO_APP_CONTA.equals(destino)) {
            ((MaterialButtonToggleGroup) findViewById(R.id.navegacao)).check(R.id.nav_conta);
        } else if (dev.allofus.fusioncore.tools.TelaDaCentral.SABADO.equals(destino)) {
            dev.allofus.fusioncore.tools.TelaDoSabado.abrir(this, this::abrirDestinoDoAviso);
        } else if (dev.allofus.fusioncore.tools.TelaDoSabado.ABRIR_O_JOGO.equals(destino)) {
            if (findGame() != null) jogar();
        } else if (destino.startsWith("/") && !destino.startsWith("//")) {
            abrirNoNavegador(BuildConfig.SITE_URL + destino);
        }
    }

    /** The bell's count: asks the server at most once a minute (or right away after the sheet changed what was read). */
    private void atualizarSino(boolean soContar) {
        if (soContar || System.currentTimeMillis() - sinoOlhadoEm < SINO_INTERVALO_MS || !ChaveBr.temChave(this)) {
            desenharSino();
            return;
        }
        sinoOlhadoEm = System.currentTimeMillis();
        dev.allofus.fusioncore.tools.CentralDeAvisos.buscar(this, l -> {
            if (l.ok() || l.semConta()) ultimaDoSino = l;
            if (!isFinishing()) desenharSino();
        });
    }

    private void desenharSino() {
        TextView contagem = findViewById(R.id.avisos_contagem);
        View sino = findViewById(R.id.avisos_button);
        if (contagem == null || sino == null) return;
        dev.allofus.fusioncore.tools.CentralDeAvisos.Leitura l = ultimaDoSino;
        int novos = l == null || !l.ok() || !ChaveBr.temChave(this) ? 0
                : dev.allofus.fusioncore.tools.CentralDeAvisos.naoLidas(this, l.avisos);
        contagem.setText(novos > 9 ? "9+" : String.valueOf(novos));
        contagem.setVisibility(novos > 0 ? View.VISIBLE : View.GONE);
        sino.setContentDescription(novos > 0 ? getString(R.string.avisos_sino_novos, novos) : getString(R.string.avisos_sino));
    }

    private void abrirNoNavegador(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.chave_sem_navegador, Toast.LENGTH_LONG).show();
        }
    }

    private void comoPegarChaveBr() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.chave_como_titulo)
                .setView(R.layout.dialog_chave_como)
                .setPositiveButton(R.string.chave_abrir_site, (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://cricribr.com.br/conta")));
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(this, R.string.chave_sem_navegador, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.conta_fechar, null)
                .show();
    }

    // the clipboard is read only on this tap
    private void colarChaveBr() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData clip = clipboard != null ? clipboard.getPrimaryClip() : null;
        CharSequence texto = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).coerceToText(this) : null;
        String chave = ChaveBr.limpar(texto);
        if (chave == null) {
            Toast.makeText(this, R.string.chave_br_invalida, Toast.LENGTH_LONG).show();
            comoPegarChaveBr();
            return;
        }
        try {
            ChaveBr.salvar(this, chave);
            if (clipboard != null && android.os.Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip();   // the key does not stay around for other apps
            Toast.makeText(this, R.string.chave_br_colada, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Log.w(TAG, "nao guardei a chave do CRICRI BR: " + e.getClass().getSimpleName());
            Toast.makeText(this, R.string.conta_erro_salvar, Toast.LENGTH_LONG).show();
        }
    }

    // ---- the habit of opening the plain game (tools/Atalho) ----

    private void oferecerAtalho() {
        Atalho.marcarOferecido(this);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.atalho_dica_titulo)
                .setMessage(R.string.atalho_dica_texto)
                .setPositiveButton(R.string.atalho_por, (d, w) -> pedirAtalho())
                .setNegativeButton(R.string.login_cancelar, null)
                .show();
    }

    private void pedirAtalho() {
        boolean pedido = Atalho.pedir(this);
        String fabricante = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(java.util.Locale.ROOT);
        boolean xiaomi = fabricante.contains("xiaomi") || fabricante.contains("redmi") || fabricante.contains("poco");
        if (pedido && !xiaomi) {
            Toast.makeText(this, R.string.atalho_pedido, Toast.LENGTH_LONG).show();
            return;
        }
        // Xiaomi/HyperOS drops the request silently unless the app may add home-screen shortcuts
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.atalho_xiaomi_titulo)
                .setMessage(pedido ? R.string.atalho_xiaomi_texto : R.string.atalho_negado_texto)
                .setPositiveButton(R.string.atalho_abrir_permissoes, (d, w) -> {
                    try {
                        startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", getPackageName(), null)));
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(this, R.string.atalho_negado_texto, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.conta_fechar, null)
                .show();
    }

    // JOGAR: with the login of an account the person uses expired (it lasts an hour), ask first, like the quick icon.
    // As a guest the game would empty the inventory and put the default outfit on (the plugin now puts it back).
    // "Entrar de novo" opens the login and the game starts by itself after the ✓.
    private void jogar() {
        Conta.Login login = Conta.carregar(this);
        String lembrado = Conta.nomeLembrado(this);
        boolean valido = login != null && login.valido();
        if (valido || (lembrado == null && EntradaRapidaActivity.prefereConvidado(this))) {
            maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
            return;
        }
        // (21/12) never signed in: the button says ENTRAR COM O GOOGLE and the sheet explains it once; as a guest, never asked again here
        if (lembrado == null) {
            FolhaDoLogin.mostrar(this, false, true, Conta.loginFoiPedido(this), this::entrarEDepoisJogar, () -> {
                EntradaRapidaActivity.preferirConvidado(this);
                atualizarResumo(true);
                maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
            }, null);
            return;
        }
        // (06/12) straight to the login tab: one tap on its ✓ and the game starts; the sheet only after a tab left without the ✓
        if (EntradaRapidaActivity.abrirLoginDireto(this)) return;
        FolhaDoLogin.mostrar(this, true, true, true, this::entrarEDepoisJogar, () -> maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE), null);
    }

    private void entrarEDepoisJogar() {
        EntradaRapidaActivity.marcarJogarDepoisDoLogin(this, true);
        if (abrirLoginDoGoogle()) Toast.makeText(this, R.string.login_lembrete, Toast.LENGTH_LONG).show();
        else EntradaRapidaActivity.marcarJogarDepoisDoLogin(this, false);
    }

    // Fallback for browsers whose share sheet doesn't list the app: copy the page's address, then tap here.
    private void colarEndereco() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData clip = clipboard != null ? clipboard.getPrimaryClip() : null;
        CharSequence texto = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).coerceToText(this) : null;
        if (texto == null || texto.length() == 0) {
            Toast.makeText(this, R.string.conta_colar_vazio, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Conta.Login login = Conta.extrair(texto.toString());
            Conta.salvar(this, login);
            refresh();
        } catch (Conta.Problema p) {
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle(R.string.conta_erro_title).setMessage(p.mensagem)
                    .setPositiveButton(R.string.conta_fechar, null).show();
        } catch (Exception e) {
            Toast.makeText(this, R.string.conta_erro_salvar, Toast.LENGTH_LONG).show();
        }
    }

    private PackageInfo findGame() {
        try {
            PackageManager pm = getPackageManager();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return pm.getPackageInfo(BuildConfig.TARGET_PACKAGE, PackageManager.PackageInfoFlags.of(0));
            }
            return pm.getPackageInfo(BuildConfig.TARGET_PACKAGE, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    static final int MODS_PARA_BUSCA = 12;

    private void populateMods(String gameVersion) {
        LinearLayout list = findViewById(R.id.mods_list);
        list.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        List<ModsManager.Mod> mods = catalogo;
        modsProntos = true;
        // (06/12) a search for a handful of mods is noise: the box shows up when the list gets long
        int naLista = 0;
        for (ModsManager.Mod m : mods) if (!m.hidden || m.listed) naLista++;
        int busca = naLista >= MODS_PARA_BUSCA ? View.VISIBLE : View.GONE;
        findViewById(R.id.mods_busca_caixa).setVisibility(busca);
        findViewById(R.id.mods_procurar).setVisibility(busca);
        if (mods.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.mods_empty);
            empty.setTag("");
            list.addView(empty);
            ((TextView) findViewById(R.id.mods_resultado)).setText(R.string.mods_empty);
            return;
        }

        // the version of each mod the first time it is in the list counts as seen; a newer one later lights "Atualizado"
        ModsManager.conhecer(this, mods);

        // the ones the person can switch first, then the ones that are part of the app
        List<ModsManager.Mod> ordem = new ArrayList<>();
        for (ModsManager.Mod mod : mods) if (mod.listed && !mod.hidden) ordem.add(mod);
        for (ModsManager.Mod mod : mods) if (mod.listed && mod.hidden) ordem.add(mod);

        for (ModsManager.Mod mod : ordem) list.addView(linhaDoMod(inflater, list, mod, gameVersion, false));
        emBreve(list, inflater);
        filtrarMods();
    }

    // (0.3.7) "Início": the mods the person can switch, one short row each (icon, name, switch). No photo and no description:
    // those are in the "Mods" tab and in the details, which the row opens as there.
    private void populateModsDoInicio() {
        LinearLayout list = findViewById(R.id.inicio_mods_lista);
        list.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        ModsManager.conhecer(this, catalogo);
        for (ModsManager.Mod mod : catalogo) {
            if (mod.listed && !mod.hidden) list.addView(linhaDoMod(inflater, list, mod, versaoDoJogo, true));
        }
    }

    private View linhaDoMod(LayoutInflater inflater, LinearLayout list, ModsManager.Mod mod, String gameVersion, boolean compacta) {
        {
            View row = inflater.inflate(R.layout.item_mod, list, false);
            ((ImageView) row.findViewById(R.id.mod_icone)).setImageResource(icone(mod.icon));
            if (compacta) row.setPadding(row.getPaddingLeft(), dp(2), row.getPaddingRight(), dp(2));
            else mostrarFoto(row.findViewById(R.id.mod_foto), row.findViewById(R.id.mod_icone), mod);
            ((TextView) row.findViewById(R.id.mod_name)).setText(mod.name);
            // (11/11, ele: "menos texto") who made it and the version are in the details sheet; the row names the author only when
            // the mod is not the app's own
            TextView autor = row.findViewById(R.id.mod_autor);
            autor.setText(autorEVersao(mod, R.string.mod_autor_format));
            boolean doApp = mod.author.isEmpty() || mod.author.equalsIgnoreCase(getString(R.string.autor_do_app));
            autor.setVisibility(doApp || compacta ? View.GONE : View.VISIBLE);
            ((TextView) row.findViewById(R.id.mod_description)).setText(mod.description);
            row.findViewById(R.id.mod_description).setVisibility(compacta ? View.GONE : View.VISIBLE);

            TextView warning = row.findViewById(R.id.mod_warning);
            if (gameVersion != null && !mod.supportsGame(gameVersion)) {
                // short on the row; the version number and what to do about it are in the details sheet
                warning.setText(R.string.mod_nao_conferido_curto);
                warning.setVisibility(View.VISIBLE);
            }

            MaterialSwitch toggle = row.findViewById(R.id.mod_switch);
            if (mod.hidden) {
                toggle.setVisibility(View.GONE);
                row.findViewById(R.id.mod_sempre).setVisibility(View.VISIBLE);
            } else {
                toggle.setChecked(ModsManager.isEnabled(this, mod));
                toggle.setContentDescription(mod.name);
                toggle.setOnCheckedChangeListener((button, checked) -> {
                    ModsManager.setEnabled(this, mod, checked);
                    // switched in "Início": the list of the "Mods" tab is drawn again when it opens
                    if (compacta) modsProntos = false;
                    atualizarResumo(gameVersion != null);
                });
            }
            // (13/11) updated since the person last looked: the mark stays until the row is tapped
            TextView novidade = row.findViewById(R.id.mod_novidade);
            novidade.setVisibility(ModsManager.temNovidade(this, mod) ? View.VISIBLE : View.GONE);
            // the row opens what the mod does; the switch alone turns it on and off
            row.setOnClickListener(v -> abrirDetalhes(mod, gameVersion, toggle, novidade));
            row.setTag(dev.allofus.fusioncore.tools.BuscaDeMods.normalizar(mod.name + " " + mod.description));
            return row;
        }
    }

    private void filtrarMods() {
        if (!modsProntos) return;
        LinearLayout lista = findViewById(R.id.mods_list);
        String termo = dev.allofus.fusioncore.tools.BuscaDeMods.normalizar(
                ((TextView) findViewById(R.id.mods_busca)).getText().toString());
        int encontrados = 0;
        for (int i = 0; i < lista.getChildCount(); i++) {
            View linha = lista.getChildAt(i);
            boolean mostrar = termo.isEmpty() || (linha.getTag() instanceof String && ((String) linha.getTag()).contains(termo));
            linha.setVisibility(mostrar ? View.VISIBLE : View.GONE);
            if (mostrar) encontrados++;
        }
        ((TextView) findViewById(R.id.mods_resultado)).setText(encontrados == 0
                ? getString(R.string.mods_sem_resultado) : termo.isEmpty() ? getString(R.string.mods_dica)
                : getString(R.string.mods_resultado, encontrados));
    }

    // CriCri, 11/11: "eu nao quero liberar nada da oficina ainda, é pra ficar em breve ela". Only a card: no switch, no download, nothing of
    // the Oficina inside the app.
    private void emBreve(LinearLayout list, LayoutInflater inflater) {
        View row = inflater.inflate(R.layout.item_mod, list, false);
        ((ImageView) row.findViewById(R.id.mod_icone)).setImageResource(R.drawable.ic_mod_padrao);
        ((TextView) row.findViewById(R.id.mod_name)).setText(R.string.oficina_nome);
        ((TextView) row.findViewById(R.id.mod_description)).setText(R.string.oficina_descricao);
        row.findViewById(R.id.mod_switch).setVisibility(View.GONE);
        TextView selo = row.findViewById(R.id.mod_sempre);
        selo.setText(R.string.oficina_em_breve);
        selo.setVisibility(View.VISIBLE);
        row.setAlpha(0.6f);
        row.setTag(dev.allofus.fusioncore.tools.BuscaDeMods.normalizar(getString(R.string.oficina_nome)));
        row.setContentDescription(getString(R.string.oficina_nome) + ", " + getString(R.string.oficina_em_breve));
        list.addView(row);
    }

    // The icons drawn for each mod (res/drawable/ic_mod_*). A switch instead of getIdentifier: the resource
    // shrinker keeps only what the code names.
    static int icone(String chave) {
        switch (chave) {
            case "replay": return R.drawable.ic_mod_replay;
            case "otimizacao": return R.drawable.ic_mod_otimizacao;
            case "conta": return R.drawable.ic_mod_conta;
            case "servidor": return R.drawable.ic_mod_servidor;
            case "menu": return R.drawable.ic_mod_menu;
            default: return R.drawable.ic_mod_padrao;
        }
    }

    // (04/12, ele: "coloque fotos nos mods ... quem olha nao entende") The photo of each mod (res/drawable-nodpi/foto_mod_*, 1280x720
    // WebP made from real pictures of the game, CriCri-Fotos-Mods), tied to the mod's stable id. The catalog's optional
    // "imagem" names one of these keys for a mod this APK does not know by id; an unknown key or none = no photo (the row of before).
    // A switch, like icone(): the resource shrinker keeps only what the code names.
    static int foto(String id, String imagem) {
        String chave = imagem != null && !imagem.isEmpty() ? imagem : chaveDaFoto(id);
        switch (chave) {
            case "replay": return R.drawable.foto_mod_replay;
            case "servidor": return R.drawable.foto_mod_servidor;
            case "otimizacao": return R.drawable.foto_mod_otimizacao;
            case "conta": return R.drawable.foto_mod_conta;
            case "among-arms": return R.drawable.foto_mod_among_arms;
            case "primeira-pessoa": return R.drawable.foto_mod_primeira_pessoa;
            case "mundo-invertido": return R.drawable.foto_mod_mundo_invertido;
            case "retro": return R.drawable.foto_mod_retro;
            case "voz": return R.drawable.foto_mod_voz;
            case "espectro": return R.drawable.foto_mod_espectro;
            case "roleta": return R.drawable.foto_mod_roleta;
            default: return 0;
        }
    }

    /** The photo key of a mod the APK knows (its id never changes; the name and the icon can). */
    static String chaveDaFoto(String id) {
        switch (id == null ? "" : id) {
            case "com.cricri.replay": return "replay";
            case "br.com.cricribr.servidor": return "servidor";
            case "br.com.cricribr.otimizacao": return "otimizacao";
            case "br.com.cricribr.conta": return "conta";
            case "com.cricri.arms": return "among-arms";
            default: return "";
        }
    }

    /** The photo on top (and no small icon) when the mod has one; otherwise the icon, as before. */
    private static void mostrarFoto(ImageView foto, ImageView iconeDoMod, ModsManager.Mod mod) {
        int res = foto(mod.id, mod.imagem);
        if (res == 0) {
            foto.setVisibility(View.GONE);
            iconeDoMod.setVisibility(View.VISIBLE);
            return;
        }
        dev.allofus.fusioncore.tools.FotosDosMods.carregar(foto, res, foto.getId() == R.id.mod_foto ? 640 : 1280);
        foto.setVisibility(View.VISIBLE);
        iconeDoMod.setVisibility(View.GONE);
    }

    private String autorEVersao(ModsManager.Mod mod, int formato) {
        String autor = mod.author.isEmpty() ? getString(R.string.app_name) : mod.author;
        String texto = getString(formato, autor, mod.version);
        // (13/11) with the day in the catalog, the details' "Atualizado hoje" already says it
        return mod.remoto && mod.atualizado.isEmpty() ? texto + getString(R.string.mod_do_site) : texto;
    }

    // The details of one mod, from the bottom of the screen: when it was updated and what came (when the catalog says), what it
    // does, where it is in the game, the game version it was checked on and its switch (the same as the row's).
    private void abrirDetalhes(ModsManager.Mod mod, String gameVersion, MaterialSwitch chaveDaLinha, View seloDaLinha) {
        // opened: the row's "Atualizado" has done its job
        ModsManager.marcarVisto(this, mod);
        seloDaLinha.setVisibility(View.GONE);

        var folha = new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        View v = LayoutInflater.from(this).inflate(R.layout.sheet_mod, null, false);
        ((ImageView) v.findViewById(R.id.sheet_icone)).setImageResource(icone(mod.icon));
        mostrarFoto(v.findViewById(R.id.sheet_foto), v.findViewById(R.id.sheet_icone), mod);
        ((TextView) v.findViewById(R.id.sheet_nome)).setText(mod.name);
        ((TextView) v.findViewById(R.id.sheet_autor)).setText(autorEVersao(mod, R.string.sheet_autor_format));
        ((TextView) v.findViewById(R.id.sheet_resumo)).setText(mod.description);
        mostrarNovidades(v, mod);

        LinearLayout itens = v.findViewById(R.id.sheet_itens);
        for (String item : mod.details) itens.addView(itemComMarca(item));
        v.findViewById(R.id.sheet_titulo_itens).setVisibility(mod.details.isEmpty() ? View.GONE : View.VISIBLE);
        v.findViewById(R.id.sheet_titulo_onde).setVisibility(mod.where.isEmpty() ? View.GONE : View.VISIBLE);
        TextView onde = v.findViewById(R.id.sheet_onde);
        onde.setText(mod.where);
        onde.setVisibility(mod.where.isEmpty() ? View.GONE : View.VISIBLE);

        TextView compat = v.findViewById(R.id.sheet_compat);
        if (gameVersion != null && !mod.supportsGame(gameVersion)) {
            compat.setText(getString(R.string.mod_not_checked_format, gameVersion));
            compat.setTextColor(ContextCompat.getColor(this, R.color.cricri_warning));
        } else if (!mod.gameVersions.isEmpty()) {
            compat.setText(getString(R.string.sheet_compat_format, mod.gameVersions.get(mod.gameVersions.size() - 1)));
        } else {
            compat.setVisibility(View.GONE);
        }

        TextView estado = v.findViewById(R.id.sheet_estado);
        MaterialSwitch chave = v.findViewById(R.id.sheet_chave);
        if (mod.hidden) {
            estado.setText(R.string.sheet_parte_do_app);
            estado.setTextColor(corSecundaria());
            chave.setVisibility(View.GONE);
        } else {
            boolean ligado = ModsManager.isEnabled(this, mod);
            chave.setChecked(ligado);
            chave.setContentDescription(mod.name);
            estado.setText(ligado ? R.string.sheet_ligado : R.string.sheet_desligado);
            chave.setOnCheckedChangeListener((b, marcado) -> {
                estado.setText(marcado ? R.string.sheet_ligado : R.string.sheet_desligado);
                // the row's switch saves it and updates the line above JOGAR
                if (chaveDaLinha.isChecked() != marcado) chaveDaLinha.setChecked(marcado);
            });
            v.findViewById(R.id.sheet_linha_chave).setOnClickListener(x -> chave.toggle());
        }
        folha.setContentView(v);
        v.findViewById(R.id.sheet_fechar).setOnClickListener(x -> folha.dismiss());
        folha.show();
        ultimaFolha = folha;
    }

    // for the tests: the details sheet on screen
    android.app.Dialog ultimaFolha;

    // (13/11) The block at the top of the details: "Atualizado hoje", the version and what came in it, one line each. Gone when the
    // catalog says neither (a mod inside the APK, a catalog from before the field).
    private void mostrarNovidades(View folha, ModsManager.Mod mod) {
        View bloco = folha.findViewById(R.id.sheet_novidades);
        String quando = quandoFoiAtualizado(mod.atualizado);
        if (quando == null && mod.novidades.isEmpty()) {
            bloco.setVisibility(View.GONE);
            return;
        }
        bloco.setVisibility(View.VISIBLE);
        ((TextView) folha.findViewById(R.id.sheet_novidades_quando)).setText(
                quando != null ? getString(R.string.novidades_atualizado_format, quando) : getString(R.string.novidades_sem_dia));
        ((TextView) folha.findViewById(R.id.sheet_novidades_versao)).setText(getString(
                mod.novidades.isEmpty() ? R.string.novidades_versao_format : R.string.novidades_o_que_chegou_format, mod.version));
        LinearLayout itens = folha.findViewById(R.id.sheet_novidades_itens);
        for (String frase : mod.novidades) itens.addView(itemComMarca(frase));
    }

    // "hoje", "ontem", "em 13/11" (with the year when it is not this year's); null without a valid day
    private String quandoFoiAtualizado(String dia) {
        java.util.Calendar hoje = java.util.Calendar.getInstance();
        Integer dias = ModsManager.diasDesde(dia, hoje);
        if (dias == null) return null;
        if (dias == 0) return getString(R.string.novidades_hoje);
        if (dias == 1) return getString(R.string.novidades_ontem);
        String[] p = dia.split("-");
        String data = p[2] + "/" + p[1] + (p[0].equals(String.valueOf(hoje.get(java.util.Calendar.YEAR))) ? "" : "/" + p[0]);
        return getString(R.string.novidades_em_format, data);
    }

    // One line of a list in the details, with its bullet. Hanging indent: the wrapped lines start under the text, not under the bullet.
    private TextView itemComMarca(String item) {
        TextView t = new TextView(this);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        String linha = getString(R.string.sheet_item_format, item);
        String marca = linha.substring(0, linha.length() - item.length());
        android.text.SpannableString recuado = new android.text.SpannableString(linha);
        recuado.setSpan(new android.text.style.LeadingMarginSpan.Standard(0, Math.round(t.getPaint().measureText(marca))),
                0, linha.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.setText(recuado);
        t.setTextColor(corPrimaria());
        t.setPadding(0, dp(8), 0, 0);
        return t;
    }

    private int corPrimaria() {
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.textColorPrimary, tv, true);
        return tv.resourceId != 0 ? ContextCompat.getColor(this, tv.resourceId) : tv.data;
    }

    private int dp(int valor) {
        return Math.round(valor * getResources().getDisplayMetrics().density);
    }

    // GPL-3.0 section 5(d): an interactive program shows its legal notices (copyright, no warranty,
    // the license and how to see it). This is also where the source address lives.
    private void showAbout() {
        String source = BuildConfig.SOURCE_URL.isEmpty() ? getString(R.string.about_source_missing) : BuildConfig.SOURCE_URL;
        // the game's version left the home screen (11/11, "menos texto"); it is here for whoever asks "qual a sua versão?"
        PackageInfo jogo = findGame();
        String versoes = BuildConfig.VERSION_NAME + (jogo != null ? " · Among Us " + jogo.versionName : "");
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.about_title)
                .setMessage(getString(R.string.about_text_format, versoes, source))
                .setPositiveButton(R.string.about_close, null)
                // (11/11, ele: "menos complexidade") two buttons, side by side: with three the dialog stacked them and the last one fell off
                // a normal screen. "Licenças" lists every piece of the app and its license (TERCEIROS.txt) and carries the "Ver licença"
                // button, which opens the GPL text.
                .setNegativeButton(R.string.about_third_party, (d, w) -> showTextAsset(R.string.about_third_party, "legal/TERCEIROS.txt", true))
                .show();
    }

    private void showTextAsset(int titleRes, String asset, boolean comVerLicenca) {
        String text;
        try (InputStream in = getAssets().open(asset)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = in.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
            text = out.toString("UTF-8");
        } catch (Exception e) {
            Log.e(TAG, "Failed to read " + asset, e);
            text = asset;
        }

        TextView view = new TextView(this);
        int pad = Math.round(getResources().getDisplayMetrics().density * 20f);
        view.setPadding(pad, pad / 2, pad, pad / 2);
        view.setTextSize(14f);
        view.setTextIsSelectable(true);
        view.setText(text);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(view);

        var dialogo = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(titleRes)
                .setView(scroll)
                .setPositiveButton(R.string.about_close, null);
        if (comVerLicenca) {
            dialogo.setNegativeButton(R.string.about_view_license, (d, w) -> showTextAsset(R.string.about_view_license, "legal/LICENSE.txt", false));
        }
        dialogo.show();
    }

    private void openGameStorePage() {
        Uri market = Uri.parse("market://details?id=" + BuildConfig.TARGET_PACKAGE);
        Uri web = Uri.parse("https://play.google.com/store/apps/details?id=" + BuildConfig.TARGET_PACKAGE);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, market));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, web));
            } catch (Exception inner) {
                Toast.makeText(this, R.string.no_store, Toast.LENGTH_LONG).show();
            }
        }
    }

    private void launchBootstrap(String packageName) {
        if (requestMetadataIfNeeded(packageName)) {
            return;
        }

        dev.allofus.fusioncore.tools.AbaDoLogin.soltar();   // the game needs the memory; also when playing as a guest after a tab left open

        Intent intent = new Intent(this, BootstrapActivity.class);
        intent.putExtra(BootstrapActivity.EXTRA_TARGET_PACKAGE, packageName);
        intent.putExtra(BootstrapActivity.EXTRA_USE_ORIGINAL_LIBUNITY,
                !FusionSettings.getUseUnstrippedLibUnityForGame(this, packageName));
        intent.putExtra(BootstrapActivity.EXTRA_USE_IL2CPP2MONO,
                FusionSettings.getUseIl2Cpp2Mono(this, packageName));

        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        //noinspection deprecation
        overridePendingTransition(0, 0);
        finish();
        //noinspection deprecation
        overridePendingTransition(0, 0);
    }

    private final ActivityResultLauncher<String[]> requestPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), isGrantedMap -> {
                for (Map.Entry<String, Boolean> entry : isGrantedMap.entrySet()) {
                    String permission = entry.getKey();
                    boolean isGranted = entry.getValue();

                    if (isGranted) {
                        Log.i(TAG, "Got permission: " +permission);
                    } else {
                        Log.e(TAG, "Permission denied: " +permission);
                    }
                }

                String packageName = pendingLaunchPackage;
                pendingLaunchPackage = null;
                if (packageName != null) {
                    launchBootstrap(packageName);
                }
            });

    private void maybeLaunchBootstrap(String packageName) {
        if (requestMetadataIfNeeded(packageName)) {
            return;
        }

        try {
            var packageInfo = getPackageManager().getPackageInfo(packageName, PackageManager.GET_PERMISSIONS);
            var perms = packageInfo.requestedPermissions;
            // CriCri Mods: Fusion Core asked for ALL the game's permissions on every launch, 1.2 s of a system screen
            // each time on the CriCri's phone (08/11), and most can never be granted to this app (ads, billing, ad
            // id): only the ones this app declares can be. Each is asked once; Android keeps the answer.
            var mine = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions;
            java.util.Set<String> declared = new java.util.HashSet<>();
            if (mine != null) java.util.Collections.addAll(declared, mine);
            var asked = getSharedPreferences("cricri_permissoes", MODE_PRIVATE);
            if (perms != null) {
                ArrayList<String> newPerms = new ArrayList<>();
                for (var p : perms) {
                    if (!declared.contains(p) || asked.getBoolean(p, false)) continue;
                    if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) {
                        newPerms.add(p);
                    }
                }

                if (!newPerms.isEmpty()) {
                    var edit = asked.edit();
                    for (var p : newPerms) edit.putBoolean(p, true);
                    edit.apply();
                    pendingLaunchPackage = packageName;
                    requestPermissionsLauncher.launch(newPerms.toArray(new String[0]));
                    return;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Failure getting package info for " + packageName, e);
        }

        launchBootstrap(packageName);
    }

    private final ActivityResultLauncher<String[]> pickMetadataLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                String packageName = pendingMetadataPackage;
                pendingMetadataPackage = null;
                if (uri == null || packageName == null) {
                    return;
                }

                new Thread(() -> {
                    boolean installed;
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        installed = in != null && GlobalMetadata.installOverride(in, packageName);
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to install metadata override for " + packageName, e);
                        installed = false;
                    }

                    boolean success = installed;
                    runOnUiThread(() -> {
                        if (success) {
                            maybeLaunchBootstrap(packageName);
                        } else {
                            Toast.makeText(this, getString(R.string.selector_metadata_invalid), Toast.LENGTH_LONG).show();
                        }
                    });
                }).start();
            });

    private boolean requestMetadataIfNeeded(String packageName) {
        if (FusionSettings.getUseIl2Cpp2Mono(this, packageName)) {
            return false;
        }
        if (GlobalMetadata.hasValidOverride(packageName)) {
            return false;
        }
        try {
            if (!GlobalMetadata.isEncrypted(getPackageManager().getApplicationInfo(packageName, 0))) {
                return false;
            }
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.selector_metadata_title)
                .setMessage(getString(R.string.selector_metadata_message))
                .setPositiveButton(R.string.selector_metadata_select, (dialog, which) -> {
                    pendingMetadataPackage = packageName;
                    pickMetadataLauncher.launch(new String[]{"*/*"});
                })
                .setNegativeButton(R.string.login_cancelar, null)
                .show();
        return true;
    }
}
