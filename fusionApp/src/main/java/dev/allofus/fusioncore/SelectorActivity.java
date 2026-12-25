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

import dev.allofus.fusioncore.inicio.EstadoDoInicio;
import dev.allofus.fusioncore.inicio.TelaInicial;
import dev.allofus.fusioncore.tools.Atalho;
import dev.allofus.fusioncore.tools.AtualizacaoDoApp;
import dev.allofus.fusioncore.hooks.GameRuntime;
import dev.allofus.fusioncore.tools.ChaveBr;
import dev.allofus.fusioncore.tools.Conta;
import dev.allofus.fusioncore.tools.CrashDetector;
import dev.allofus.fusioncore.tools.FilaBr;
import dev.allofus.fusioncore.tools.GlobalMetadata;
import dev.allofus.fusioncore.tools.Guia;
import dev.allofus.fusioncore.tools.ModsManager;
import dev.allofus.fusioncore.tools.ModsRemotos;
import dev.allofus.fusioncore.tools.Otimizacoes;
import dev.allofus.fusioncore.tools.SuporteBr;
import dev.allofus.fusioncore.tools.Utilities;
import dev.allofus.fusioncore.tools.VoltaSozinha;

// CriCri Mods: the home screen. One game (Among Us), the mods packaged in the app with an on/off switch each,
// and the PLAY button. The launch flow below (permissions, metadata, BootstrapActivity) is Fusion Core's.
public class SelectorActivity extends AppCompatActivity {
    private static final String TAG = "FusionCore";
    /** Sent by the "Jogar com mods" icon: press PLAY right away. */
    public static final String EXTRA_JOGAR_AGORA = "dev.allofus.fusioncore.JOGAR_AGORA";
    /** (24/12) o pedido de jogar veio dos Termos: o login pode ter vencido com a tela aberta, e aí renova antes, como no JOGAR. */
    public static final String EXTRA_DOS_TERMOS = "dev.allofus.fusioncore.DOS_TERMOS";

    private String pendingLaunchPackage;
    private String pendingMetadataPackage;
    public static final String EXTRA_ABA_CONTA = "dev.allofus.fusioncore.ABA_CONTA";
    /** (23/12) veio do "ENTRAR PELO APP" do site: além da aba Conta, pede o link e volta ao navegador já logado. */
    public static final String EXTRA_SITE_LOGADO = "dev.allofus.fusioncore.SITE_LOGADO";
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
        // (22/12) só o ENSAIO (pacote ...ensaio, nunca vai à Play) aceita o passo do céu pelo Intent, para medir no celular
        if (BuildConfig.APPLICATION_ID.endsWith(".ensaio")) dev.allofus.fusioncore.inicio.TelaInicial.ensaio(getIntent());
        GameRuntime.inicioPorCima = GameRuntime.jogoAberto();   // (22/12) opened on top of the running game: GameRuntime.voltarAoJogo
        Utilities.init(this);
        setContentView(R.layout.activity_selector);
        // (06/12, Play Store) fundo da abertura → cor lisa; boas-vindas + "Seus dados" na 1ª vez (BoasVindasActivity)
        BoasVindasActivity.aoAbrir(this);
        // Usa o Application desta tela: a factory padrão do Lifecycle 2.6 guarda um singleton
        // que, no Robolectric, pode apontar para o Application/cache de outro teste.
        atualizacao = new ViewModelProvider(this,
                new ViewModelProvider.AndroidViewModelFactory(getApplication())).get(AtualizacaoNaTela.class);
        inicio = new TelaInicial(this, findViewById(R.id.painel_inicio));
        montarInicio();
        atualizacao.mudancas.observe(this, ignorado -> {
            mostrarAtualizacao();
            continuarAtualizacao();
        });
        View root = findViewById(R.id.selector_root);
        Utilities.applyWindowInsets(root, 0);
        MaterialButtonToggleGroup nav = findViewById(R.id.navegacao);
        nav.addOnButtonCheckedListener((grupo, id, marcado) -> { if (marcado) mudarAba(id); });
        findViewById(R.id.conta_nivel).setOnClickListener(v -> abrirNivel());
        findViewById(R.id.ajustes_button).setOnClickListener(v -> abrirAjustes());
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
        if (savedInstanceState != null) {
            aba = savedInstanceState.getInt("aba", R.id.nav_inicio);
            ligandoPara = savedInstanceState.getInt("ligandoPara");
        }
        if (getIntent().getBooleanExtra(EXTRA_ABA_CONTA, false)) {
            aba = R.id.nav_conta;
            getIntent().removeExtra(EXTRA_ABA_CONTA);
        }
        nav.check(aba);
        mudarAba(aba);
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (telaLigando != null) cancelarLigando();
                else if (aba != R.id.nav_inicio) nav.check(R.id.nav_inicio);
                else { setEnabled(false); getOnBackPressedDispatcher().onBackPressed(); }
            }
        });

        findViewById(R.id.play_button).setOnClickListener(v -> jogar());
        findViewById(R.id.install_game_button).setOnClickListener(v -> openGameStorePage());
        findViewById(R.id.pagina_voltar).setOnClickListener(v -> abrirAba(R.id.nav_inicio));
        findViewById(R.id.avisos_button).setOnClickListener(v -> abrirCentralDeAvisos());
        findViewById(R.id.conta_entrar).setOnClickListener(v -> entrar());

        CrashDetector.init(this);
        lancandoAgora = jogarSePedido(getIntent());
        if (filaSePedida(getIntent())) lancandoAgora = true;
        if (linkSePedido(getIntent())) lancandoAgora = true;
        if (avisosSePedidos(getIntent())) lancandoAgora = true;
        if (getIntent().getBooleanExtra(EXTRA_SITE_LOGADO, false)) lancandoAgora = true;   // o guia não abre por cima de quem só veio buscar o link
        siteSePedido(getIntent());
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
        siteSePedido(intent);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("aba", aba);
        out.putInt("ligandoPara", ligandoPara);
        super.onSaveInstanceState(out);
    }

    // ---- (22/12, ele aprovou a folha 1: "Pode fazer") The new first screen (inicio/TelaInicial paints it, inicio/EstadoDoInicio decides
    // what it says). Every touch calls what the app already did; MODS and CONTA open the screens of before. ----

    TelaInicial inicio;
    private FilaBr.Consulta filaVista;
    private boolean vendoSeAbriu;
    private android.net.ConnectivityManager.NetworkCallback ouvindoARede;

    private void montarInicio() {
        inicio.montar();
        inicio.achar(R.id.atualizacao_atualizar).setOnClickListener(v -> atualizarApp());
        inicio.achar(R.id.atualizacao_depois).setOnClickListener(v -> {
            if (atualizacao.oferta == null || atualizacao.ocupada()) return;
            AtualizacaoDoApp.adiar(this, atualizacao.oferta);
            atualizacao.apk = null;
            atualizacao.pronto = false;
            refresh();
        });
        inicio.achar(R.id.inicio_avisos).setOnClickListener(v -> abrirCentralDeAvisos());
        inicio.achar(R.id.inicio_ajuda).setOnClickListener(v -> {
            if (findGame() != null) mostrarGuia();
            else new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.inicio_ajuda_sem_jogo_titulo)
                    .setMessage(R.string.inicio_ajuda_sem_jogo)
                    .setPositiveButton(R.string.guia_entendi, null)
                    .show();
        });
        inicio.achar(R.id.inicio_jogar).setOnClickListener(v -> {
            if (findGame() == null) openGameStorePage();
            else jogar();
        });
        inicio.achar(R.id.inicio_legenda).setOnClickListener(v -> {
            if (inicio.estado().link == EstadoDoInicio.Link.JOGAR_SEM_CONTA) jogarSemConta();
            else if (inicio.estado().link == EstadoDoInicio.Link.ENTRAR) entrar();
        });
        inicio.achar(R.id.inicio_acao).setOnClickListener(v -> {
            if (inicio.estado().acao == EstadoDoInicio.Acao.ENTRAR_NA_FILA && filaVista != null && filaVista.live != null) {
                entrarNaFila(filaVista.live.id, false);
                return;
            }
            // TENTAR DE NOVO and VER SE ABRIU: ask again, and say so when nothing changed (a tap never looks dead)
            if (semInternet()) Toast.makeText(this, R.string.inicio_ainda_sem_internet, Toast.LENGTH_SHORT).show();
            vendoSeAbriu = inicio.estado().acao == EstadoDoInicio.Acao.VER_A_FILA;
            refresh();
            perguntarSituacao();
        });
        inicio.achar(R.id.inicio_mods).setOnClickListener(v -> abrirAba(R.id.nav_mods));
        inicio.achar(R.id.inicio_conta).setOnClickListener(v -> abrirAba(R.id.nav_conta));
        inicio.achar(R.id.inicio_aviso_fila).setOnClickListener(v -> {
            if (inicio.estado().avisoDaFila == EstadoDoInicio.AvisoDaFila.CONTA_CAIU) abrirAba(R.id.nav_conta);
            else populateLive();
        });
        inicio.achar(R.id.inicio_op_assistir).setOnClickListener(v -> {
            FilaBr.Live live = liveComLink();
            if (live != null) abrirNoNavegador(live.url);
        });
        inicio.achar(R.id.inicio_equipe).setOnClickListener(v -> abrirSuporte(false));
        inicio.achar(R.id.inicio_op_equipe).setOnClickListener(v -> abrirSuporte(false));
        inicio.achar(R.id.inicio_castigo_botao).setOnClickListener(v -> CastigoActivity.abrir(this));
        inicio.achar(R.id.inicio_op_tutorial).setOnClickListener(v -> abrirTutorial());
        View tutorial = findViewById(R.id.inicio_tutorial);
        if (tutorial != null) tutorial.setOnClickListener(v -> abrirTutorial());
        inicio.achar(R.id.inicio_op_atalho).setOnClickListener(v -> pedirAtalho());
        inicio.achar(R.id.inicio_op_live).setOnClickListener(v -> mostrarGuiaDaLive());
        inicio.achar(R.id.inicio_op_nivel).setOnClickListener(v -> abrirNivel());
        inicio.achar(R.id.inicio_op_ajustes).setOnClickListener(v -> abrirAjustes());
        inicio.achar(R.id.inicio_op_sobre).setOnClickListener(v -> showAbout());
    }

    // (23/12) NÃO SEI O QUE FAZER: o vídeo na parte do passo de agora
    private void abrirTutorial() {
        Tutorial.abrir(this, Tutorial.parte(inicio.estado().situacao));
        pintarTutorial();
    }

    private void pintarTutorial() { inicio.pintarTutorial(Tutorial.visto(this), Tutorial.resumo(Tutorial.parte(inicio.estado().situacao))); }

    private void abrirAba(int id) { ((MaterialButtonToggleGroup) findViewById(R.id.navegacao)).check(id); }

    private FilaBr.Live liveComLink() {
        if (filaVista == null || !ChaveBr.temChave(this)) return null;
        FilaBr.Live live = filaVista.live != null ? filaVista.live : filaVista.pausada;
        return live != null && live.url != null ? live : null;
    }

    /** What the first screen says, from what the app knows now (no request here). */
    private void pintarInicio() {
        PackageInfo jogo = findGame();
        Conta.Login login = Conta.carregar(this);
        EstadoDoInicio.Dados d = new EstadoDoInicio.Dados();
        d.temJogo = jogo != null;
        d.semInternet = semInternet();
        d.loginValido = login != null && login.valido();
        d.jaEntrou = login != null || Conta.nomeLembrado(this) != null;
        d.loginRecusado = login == null && Conta.recusado(this) != null;
        d.escolheuSemConta = EntradaRapidaActivity.prefereConvidado(this);
        d.contaBr = ChaveBr.temChave(this);
        if (d.loginValido) {
            d.nome = login.nome;
            d.minutosDoLogin = (login.expiraEmMs - System.currentTimeMillis()) / 60_000L;
        }
        if (!d.loginValido && Conta.renovaSozinho(this)) {
            // (23/12, login automático) vencido, mas o JOGAR renova sem toque: não falta nada
            d.loginValido = true;
            d.nome = Conta.nomeLembrado(this);
        } else if (Conta.renovaSozinho(this)) d.minutosDoLogin = Long.MAX_VALUE;
        d.modsLigados = modsLigados();
        d.modsTestados = jogo == null || modsConferidos(jogo.versionName);
        if (filaVista != null) {
            FilaBr.Live live = filaVista.live != null ? filaVista.live : filaVista.pausada;
            d.respostaDaFila = filaVista.status;
            if (live != null) {
                d.fila = filaVista.live != null ? EstadoDoInicio.Fila.ABERTA : EstadoDoInicio.Fila.PAUSADA;
                d.aoVivo = live.aoVivo;
                d.naFila = live.euNaFila;
                d.pessoasNaFila = live.naFila;
                d.dono = live.nick;
                d.vip = filaVista.vip;
                d.meuLugar = filaVista.meuLugar;
            }
        }
        d.entrando = entrandoNaFila;
        dadosDoCastigo(d);
        inicio.pintar(new EstadoDoInicio(d), jogo == null ? null : getPackageManager().getApplicationIcon(jogo.applicationInfo));
        pintarTutorial();
        // the shortcut leaves the list once it is on the home screen; "Assistir" is there only while there is a live to watch
        inicio.achar(R.id.inicio_op_atalho).setVisibility(
                jogo != null && Atalho.suportado(this) && !atalhoNaTelaInicial() ? View.VISIBLE : View.GONE);
        inicio.achar(R.id.inicio_op_assistir).setVisibility(liveComLink() != null ? View.VISIBLE : View.GONE);
    }

    // ---- (24/12, folhas 1 e 2 aprovadas pelo CriCri) FALAR COM A EQUIPE and the red window SUSPENSO DO CRICRI BR. What is true of the
    // account comes from its own question (tools/SuporteBr), apart from the queue and the others: suspended, those answer 401. ----

    private void abrirSuporte(boolean aResposta) {
        startActivity(new Intent(this, SuporteActivity.class).putExtra(SuporteActivity.EXTRA_A_RESPOSTA, aResposta));
    }

    private void dadosDoCastigo(EstadoDoInicio.Dados d) {
        if (!d.contaBr) return;
        SuporteBr.Castigo castigo = SuporteBr.castigo(this);
        SuporteBr.Situacao situacao = SuporteBr.situacao(this);
        d.contaSemResposta = !SuporteBr.respondeu();
        d.respostas = SuporteBr.respostas(this);
        d.liberado = SuporteBr.aceitoSemVer(this) != null;
        d.eraSoOChat = SuporteBr.SILENCIO.equals(SuporteBr.ultimoTipo(this));
        if (castigo == null) return;
        d.castigo = SuporteBr.BANIMENTO.equals(castigo.tipo) ? EstadoDoInicio.Castigo.BANIDO
                : SuporteBr.SILENCIO.equals(castigo.tipo) ? EstadoDoInicio.Castigo.SEM_CHAT : EstadoDoInicio.Castigo.SUSPENSO;
        d.faltaDoCastigo = castigo.ate < 0 ? -1 : Math.max(0, castigo.ate - System.currentTimeMillis());
        d.revisao = situacao.apelo == null ? EstadoDoInicio.Revisao.NENHUMA
                : SuporteBr.ESPERANDO.equals(situacao.apelo.resultado) ? EstadoDoInicio.Revisao.ESPERANDO : EstadoDoInicio.Revisao.RESPONDIDA;
    }

    /** Asks what is true of the account (at most once a minute, off the screen's thread) and paints it. JOGAR never waits for it. */
    private void perguntarSituacao() {
        if (semInternet()) return;
        SuporteBr.perguntar(this, () -> {
            if (isDestroyed() || isFinishing()) return;
            pintarInicio();
            if (SuporteBr.contaCaiu(this) != pintouCaiu) populateChaveBr();
        });
    }

    // "Você volta em 2 dias e 5 horas" goes down with the screen open; at zero the window leaves by itself.
    private final Runnable relogioDoCastigo = this::andarRelogioDoCastigo;

    private void andarRelogioDoCastigo() {
        View raiz = findViewById(R.id.selector_root);
        raiz.removeCallbacks(relogioDoCastigo);
        if (inicio.estado() != null && inicio.estado().janelaDoCastigo() && inicio.estado().faltaDoCastigo() >= 0) {
            pintarInicio();
            if (SuporteBr.castigo(this) == null) perguntarSituacao();
        }
        raiz.postDelayed(relogioDoCastigo, 30_000L);
    }

    private int modsLigados() {
        int ligados = 0;
        for (ModsManager.Mod mod : catalogo) {
            // (06/12) every mod that runs and is on the list: the "Sempre ligado" ones count too
            if (mod.hidden ? mod.listed : ModsManager.isEnabled(this, mod)) ligados++;
        }
        return ligados;
    }

    private boolean semInternet() {
        try {
            android.net.ConnectivityManager cm = getSystemService(android.net.ConnectivityManager.class);
            return cm != null && cm.getActiveNetwork() == null;
        } catch (RuntimeException e) {
            return false;   // when the phone does not say, the screen does not claim it is offline
        }
    }

    /** The Wi-Fi came back (or left) with the screen open: SEM INTERNET goes away by itself. */
    private void ouvirARede() {
        if (ouvindoARede != null) return;
        android.net.ConnectivityManager cm = getSystemService(android.net.ConnectivityManager.class);
        if (cm == null) return;
        ouvindoARede = new android.net.ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(android.net.Network rede) { mudou(); }
            @Override public void onLost(android.net.Network rede) { mudou(); }
            private void mudou() {
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing() || inicio.estado() == null) return;
                    boolean antes = inicio.estado().situacao == EstadoDoInicio.Situacao.SEM_INTERNET;
                    if (antes != semInternet()) {
                        refresh();
                        perguntarSituacao();
                    }
                });
            }
        };
        try { cm.registerDefaultNetworkCallback(ouvindoARede); }
        catch (RuntimeException e) { ouvindoARede = null; }
    }

    private void pararDeOuvirARede() {
        if (ouvindoARede == null) return;
        try { getSystemService(android.net.ConnectivityManager.class).unregisterNetworkCallback(ouvindoARede); }
        catch (RuntimeException ignorado) { }
        ouvindoARede = null;
    }

    /** This screen does not restart when the phone turns or the Android letter grows: the first screen is laid out again. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration nova) {
        super.onConfigurationChanged(nova);
        if (inicio == null) return;
        boolean aberto = inicio.maisAberto();
        int passoDoGuia = Guia.tirar(this);
        montarInicio();
        if (aberto) inicio.mostrarMais(true);
        mostrarAtualizacao();
        pintarInicio();
        desenharSino();
        // the guide measures where each part is: only after the new layout is on the screen
        if (passoDoGuia >= 0) findViewById(R.id.painel_inicio).post(() -> mostrarGuia(passoDoGuia));
    }

    // "Jogar sem conta": the same as the link of the login sheet. From here on JOGAR does not ask, and the screen says what is lost.
    private void jogarSemConta() {
        EntradaRapidaActivity.preferirConvidado(this);
        atualizarResumo(true);
        maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
    }

    private void abrirAjustes() {
        startActivity(new Intent(this, GameSettingsActivity.class).putExtra(GameSettingsActivity.EXTRA_PACKAGE_NAME, BuildConfig.TARGET_PACKAGE));
    }

    private void abrirNivel() { startActivity(new Intent(this, NivelContaActivity.class)); }

    private void mudarAba(int id) {
        aba = id;
        boolean noInicio = id == R.id.nav_inicio;
        findViewById(R.id.painel_inicio).setVisibility(noInicio ? View.VISIBLE : View.GONE);
        findViewById(R.id.painel_paginas).setVisibility(noInicio ? View.GONE : View.VISIBLE);
        if (!noInicio) ((TextView) findViewById(R.id.selector_title)).setText(getString(id == R.id.nav_mods ? R.string.mods_title : R.string.conta_title)
                .toUpperCase(new java.util.Locale("pt", "BR")));
        findViewById(R.id.painel_mods).setVisibility(id == R.id.nav_mods ? View.VISIBLE : View.GONE);
        findViewById(R.id.secao_conta).setVisibility(id == R.id.nav_conta ? View.VISIBLE : View.GONE);
        populateConta();
        if (id == R.id.nav_mods && !modsProntos) populateMods(versaoDoJogo);
        if (id == R.id.nav_conta) populateChaveBr();
        if (noInicio) pintarInicio();
        ((android.widget.ScrollView) findViewById(R.id.scroll)).scrollTo(0, 0);
    }

    private boolean jogarSePedido(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_JOGAR_AGORA, false)) return false;
        intent.removeExtra(EXTRA_JOGAR_AGORA);
        if (findGame() == null) return false;
        // (22/11) back from the login that "ENTRAR NA FILA" asked for: enter the queue first, then the game opens
        String fila = filaPendente();
        if (fila != null && ChaveBr.temChave(this) && !suspensaNaFila(true)) {
            entrarNaFila(fila, false);
            return true;
        }
        if (intent.getBooleanExtra(EXTRA_DOS_TERMOS, false)) jogar();
        else maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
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

    // The queue of the live in the window: only while there is one (asked again on every return to this screen). Meanwhile the screen keeps
    // what it last knew.
    private void populateLive() {
        if (findGame() == null || !ChaveBr.temChave(this)) {
            filaVista = null;
            pintarInicio();
            return;
        }
        pintarInicio();
        if (consultandoLive || semInternet()) return;
        consultandoLive = true;
        FilaBr.consultarAoVivo(this, consulta -> {
            consultandoLive = false;
            if (isDestroyed() || isFinishing()) return;
            filaVista = ChaveBr.temChave(this) ? consulta : null;
            pintarInicio();
            if (vendoSeAbriu && inicio.estado().situacao == EstadoDoInicio.Situacao.FILA_PAUSADA)
                Toast.makeText(this, R.string.inicio_ainda_em_pausa, Toast.LENGTH_SHORT).show();
            vendoSeAbriu = false;
        });
    }

    // Enter the queue of the live {@code id} and open the game. What is missing is asked first (the CRICRI BR key, the game login, the
    // key) and the entry waits, kept for 15 min: back from each of those, it goes on by itself. {@code automatico}: a retry on the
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
        if (suspensaNaFila(automatico)) return;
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
        pintarInicio();   // ENTRANDO…, and a second tap does nothing
        if (!automatico) Toast.makeText(this, R.string.live_entrando, Toast.LENGTH_SHORT).show();
        FilaBr.entrar(this, id, r -> {
            entrandoNaFila = false;
            if (isDestroyed() || isFinishing()) return;
            pintarInicio();
            if (r.ok) {
                esquecerFilaPendente();
                Toast.makeText(this, R.string.live_entrou, Toast.LENGTH_SHORT).show();
                populateLive();
                maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE);
                return;
            }
            if (r.semChave) {
                if (suspensaNaFila(automatico) || automatico) return;
                Toast.makeText(this, R.string.live_precisa_chave, Toast.LENGTH_LONG).show();
                conectarBr();
                return;
            }
            if (r.motivo.isEmpty() && automatico) return;   // no answer: try again on the next return
            esquecerFilaPendente();
            Toast.makeText(this, !r.problema.isEmpty() ? r.problema : getString(R.string.live_erro), Toast.LENGTH_LONG).show();
            populateLive();
        });
    }

    // Suspended, the queue refuses the key with a 401: nothing to link again, and no retry on every return. The red window says why.
    private boolean suspensaNaFila(boolean automatico) {
        if (!SuporteBr.suspensa(this)) return false;
        esquecerFilaPendente();
        if (!automatico) Toast.makeText(this, R.string.castigo_fila, Toast.LENGTH_LONG).show();
        return true;
    }

    // ---- (06/12, ele: "um sistema de criar link pra entrar na fila, que abre o cricrimods automaticamente pra quem tem, mostra o passo a
    // passo se precisar, com botões rápidos pra resolver, e se já tiver tudo, já abre o jogo entrando na fila") The live queue link
    // (LinkDaFilaActivity): a sheet with what is missing (tools/PassosDaFila), one quick button per item, and ENTRAR NA FILA. With
    // everything in place, or once the last item turns ✓ on the way back from the browser, it enters by itself and opens the game. ----

    public static final String EXTRA_LINK_DA_FILA = "dev.allofus.fusioncore.LINK_DA_FILA";
    /** (06/12) The Android notice of the notification center: opens the center sheet. */
    public static final String EXTRA_ABRIR_AVISOS = "dev.allofus.fusioncore.ABRIR_AVISOS";
    public static final String EXTRA_ABRIR_SABADO = "dev.allofus.fusioncore.ABRIR_SABADO";
    /** (24/12) "A equipe respondeu você", na barra do celular: abre a conversa. */
    public static final String EXTRA_ABRIR_SUPORTE = "dev.allofus.fusioncore.ABRIR_SUPORTE";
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

    // Back on this screen: a sheet that is open asks again (the key connected, the game installed); a link kept from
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

    // Back on this screen with an entry waiting (the key connected): go on with it.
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
        // (22/12, 40208) o céu da primeira tela anda só com ela na frente
        if (inicio != null) inicio.aberta(true);
        atualizarSino(false);
        perguntarSituacao();
        findViewById(R.id.selector_root).postDelayed(relogioDoCastigo, 30_000L);
        // (17/11) the "is live" notice: the periodic check, and (Android 13+) the notification permission, asked once with the key here
        dev.allofus.fusioncore.tools.AvisoDeLive.agendar(this);
        // (23/12) um pedido por vez: voltando dos ajustes do login, nada mais aparece; o aviso de live e o atalho esperam a próxima
        boolean ocupado = ligandoPara != 0;
        if (!ocupado && android.os.Build.VERSION.SDK_INT >= 33 && ChaveBr.temChave(this)
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !getSharedPreferences("aviso_de_live", MODE_PRIVATE).getBoolean("pediu", false)) {
            getSharedPreferences("aviso_de_live", MODE_PRIVATE).edit().putBoolean("pediu", true).apply();
            requestPermissions(new String[] { android.Manifest.permission.POST_NOTIFICATIONS }, 7201);
            ocupado = true;
        }
        // The game may have been installed or updated while we were in the background.
        refresh();
        aquecerLogin();
        voltouDosAjustesDoLogin();
        // (22/11) an entry in the queue waiting for the key goes on by itself on the way back
        retomarFilaPendente();
        // (06/12) the live queue link: the step-by-step asks again, or opens again if it was waiting
        retomarLink();
        // (07/12) Tester Fundador: once a day, with the CRICRI BR key, the server counts the closed-test days; the "you won" screen
        // shows once when the mark arrives (tools/TesterFundador)
        if (!GameRuntime.jogoAberto()) {
            dev.allofus.fusioncore.tools.TesterFundador.avisarEntrada(this, () -> TelaTesterFundador.mostrarSeGanhou(this));
        }
        // (24/12) o texto dos Termos do CRICRI BR, em segundo plano, para a tela de antes do JOGAR (TermosActivity)
        if (!GameRuntime.jogoAberto()) dev.allofus.fusioncore.tools.TermosBr.atualizar(this, () -> { if (!isFinishing() && !isDestroyed()) populateChaveBr(); });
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
        } else if (!lancandoAgora && !Guia.jaVisto(this)) {
            findViewById(R.id.selector_root).postDelayed(() -> {
                if (!isFinishing() && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) mostrarGuia();
            }, 450);
        } else if (!lancandoAgora && !ocupado && !GameRuntime.jogoAberto() && Atalho.horaDeOferecer(this) && findGame() != null
                && Atalho.suportado(this)) {
            // once, after the first game through the app: the shortcut that keeps the habit from opening the plain game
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

    @Override
    protected void onStart() {
        super.onStart();
        ouvirARede();
    }

    // (22/12, 40208) Any touch: the sky stopped after 2 minutes without one moves again.
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        if (inicio != null) inicio.tocou();
    }

    // (22/12, 40208) Something in front (the game, the login, another app): the sky of the first screen stops where it is.
    @Override
    protected void onPause() {
        super.onPause();
        if (inicio != null) inicio.aberta(false);
        findViewById(R.id.selector_root).removeCallbacks(relogioDoCastigo);
    }

    // Left for home, another app or the game: the browser is not needed. Left to open the login tab: it stays.
    @Override
    protected void onStop() {
        super.onStop();
        pararDeOuvirARede();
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
    private void mostrarGuia() { mostrarGuia(0); }

    private void mostrarGuia(int passo) {
        // without the game the one thing to do is on the button; the guide waits for the game (it is not marked as seen)
        if (findGame() == null) return;
        // (0.3.7, ele: "um tutorialzinho melhor e rapido de logar no google, twitch, e jogar comigo") three steps over the real parts of
        // the first screen; a step that is already done says "Feito". (22/12) The new screen: the big button, CONTA and the window, where
        // ENTRAR NA FILA shows up. The Twitch left the guide (the live is on YouTube now); (23/12) and left the app.
        if (aba != R.id.nav_inicio) abrirAba(R.id.nav_inicio);
        inicio.mostrarMais(false);
        Conta.Login login = Conta.carregar(this);
        // on a small phone with big letters the window takes the screen: its title stands for it, and the panel fits under it
        View janela = inicio.achar(R.id.inicio_janela);
        if (janela.getHeight() > findViewById(R.id.painel_inicio).getHeight() * 0.45f
                && getResources().getConfiguration().orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE)
            janela = inicio.achar(inicio.estado().janelaDoCastigo() ? R.id.inicio_castigo_titulo : R.id.inicio_titulo);
        Guia.mostrar(this, java.util.Arrays.asList(
                new Guia.Passo(inicio.achar(R.id.inicio_jogar), R.string.guia_google_titulo, R.string.guia_google_texto)
                        .feito(login != null && login.valido()),
                new Guia.Passo(inicio.achar(R.id.inicio_conta), R.string.guia_br_titulo, R.string.guia_br_texto)
                        .feito(ChaveBr.temChave(this)),
                new Guia.Passo(janela, R.string.guia_fila_titulo, R.string.guia_fila_texto)), passo);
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

        if (game != null) Log.i(TAG, "Among Us installed: " + gameVersion);
        // without the game, the one action becomes installing it: no account, no shortcut and no guide to offer yet
        findViewById(R.id.play_button).setVisibility(game != null ? View.VISIBLE : View.GONE);
        findViewById(R.id.install_game_button).setVisibility(game != null ? View.GONE : View.VISIBLE);
        findViewById(R.id.secao_conta).setVisibility(aba == R.id.nav_conta ? View.VISIBLE : View.GONE);

        populateConta();
        if (aba != R.id.nav_mods) populateChaveBr();
        populateLive();
        modsProntos = false;
        if (aba == R.id.nav_mods) populateMods(gameVersion);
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

    // The line above the JOGAR of Mods and Conta: who the game logs in as and how many mods are on. The first screen says the same in its
    // own way, so it is painted along.
    private void atualizarResumo(boolean temJogo) {
        TextView resumo = findViewById(R.id.jogar_resumo);
        if (!temJogo) {
            resumo.setText(R.string.resumo_sem_jogo);
            pintarInicio();
            return;
        }
        Conta.Login login = Conta.carregar(this);
        boolean entra = (login != null && login.valido()) || Conta.renovaSozinho(this);
        String nome = login != null ? login.nome : Conta.nomeLembrado(this);
        String quem = entra
                ? (nome == null || nome.isEmpty() ? getString(R.string.conta_sem_nome) : nome)
                : getString(R.string.resumo_convidado);
        int ligados = modsLigados();
        String mods = ligados == 0 ? getString(R.string.resumo_sem_mods)
                : ligados == 1 ? getString(R.string.resumo_um_mod)
                : getString(R.string.resumo_mods_format, ligados);
        String linha = getString(R.string.resumo_format, quem, mods);
        boolean faltaBr = entra && !brLigada();
        resumo.setText(faltaBr ? getString(R.string.resumo_falta_br, linha) : linha);

        // (21/12, login fácil; protótipo 01) the big button says the next step
        MaterialButton jogar = findViewById(R.id.play_button);
        if (login == null && Conta.nomeLembrado(this) == null && Conta.recusado(this) == null && !EntradaRapidaActivity.prefereConvidado(this)) {
            jogar.setText(R.string.login_folha_entrar);
        } else if ((login != null && login.valido()) || Conta.renovaSozinho(this)) {
            jogar.setText(faltaBr ? jogarEm2Linhas(R.string.jogar_ligar_br) : getString(R.string.play));
        } else {
            jogar.setText(Conta.nomeLembrado(this) != null ? jogarEm2Linhas(R.string.jogar_entrar_de_novo) : getString(R.string.play));
        }
        letraDoJogar(jogar);
        pintarInicio();
    }

    // (23/12) JOGAR grande; ENTRAR COM O GOOGLE no maior tamanho que cabe numa linha (letra do Android grande, celular pequeno).
    private void letraDoJogar(MaterialButton jogar) {
        String texto = jogar.getText().toString();
        jogar.setTextSize(30);
        if (texto.startsWith(getString(R.string.play))) return;
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        float cabe = m.widthPixels - 56 * m.density, largo = jogar.getPaint().measureText(texto);
        if (largo > cabe) jogar.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, jogar.getTextSize() * cabe / largo);
    }

    // "JOGAR" big and, under it, what else this tap does.
    private CharSequence jogarEm2Linhas(int segunda) {
        String jogar = getString(R.string.play);
        android.text.SpannableString texto = new android.text.SpannableString(jogar + "\n" + getString(segunda));
        int fim = texto.length();
        texto.setSpan(new android.text.style.RelativeSizeSpan(0.53f), jogar.length() + 1, fim, 0);
        android.graphics.Typeface letra = androidx.core.content.res.ResourcesCompat.getFont(this, R.font.barlow_bold);
        texto.setSpan(new android.text.style.MetricAffectingSpan() {
            @Override public void updateMeasureState(android.text.TextPaint p) { p.setTypeface(letra); }
            @Override public void updateDrawState(android.text.TextPaint p) { p.setTypeface(letra); }
        }, jogar.length() + 1, fim, 0);
        return texto;
    }

    // ---- (21/12, login fácil; protótipo aprovado 14/12, folha 01) "Sua conta" in numbered steps: ✓ done, orange = the next one, lock = not yet ----

    private static final int DEPOIS = 0, AGORA = 1, FEITO = 2, TRAVADO = 3;

    private void pintarPassos() {
        Conta.Login login = Conta.carregar(this);
        boolean google = (login != null && login.valido()) || Conta.renovaSozinho(this), br = brLigada();
        pintarPasso(1, R.id.passo1_cartao, R.id.passo1_marca, R.id.passo1_barra, google ? FEITO : AGORA);
        pintarPasso(2, R.id.passo2_cartao, R.id.passo2_marca, R.id.passo2_barra, br ? FEITO : google ? AGORA : DEPOIS);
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
        int fundo = estado == FEITO ? R.color.cricri_passo_feito : estado == AGORA ? R.color.cricri_agora : R.color.cricri_tile;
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
            texto.setTextColor(ContextCompat.getColor(this, estado == AGORA ? R.color.cricri_sobre_agora : R.color.cricri_texto));
        }
        bola.setContentDescription(estado == FEITO ? getString(R.string.passo_feito)
                : getString(estado == TRAVADO ? R.string.passo_travado : R.string.passo_numero, numero));
    }

    private static final int AVISAR_MINUTOS = 10;

    // "Conta": who the game will log in as. The token itself is never shown.
    private void populateConta() {
        Conta.Login login = Conta.carregar(this);
        TextView status = findViewById(R.id.conta_status);
        MaterialButton entrar = findViewById(R.id.conta_entrar);
        String[] recusado = login == null ? Conta.recusado(this) : null;
        // The last account, kept after its login expires: "Entrar de novo" goes straight back to it.
        String lembrado = Conta.nomeLembrado(this);
        int corStatus = R.color.cricri_warning;
        boolean temConta;
        entrar.setVisibility(View.VISIBLE);
        if (login != null && login.valido()) {
            temConta = true;
            String hora = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(login.expiraEmMs));
            status.setText(getString(R.string.conta_passo_format, hora));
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
            temConta = true;
            String motivo = recusado[1].trim();
            status.setText(motivo.isEmpty() || motivo.length() > 40 ? getString(R.string.conta_recusado_curto)
                    : getString(R.string.conta_recusado_format, motivo));
            entrar.setText(R.string.conta_entrar_de_novo);
        } else if (login != null || lembrado != null) {
            temConta = true;
            status.setText(R.string.conta_vencido_curto);
            entrar.setText(R.string.conta_entrar_de_novo);
        } else {
            temConta = false;
            status.setText(R.string.conta_passo_convidado);
            corStatus = 0;
            entrar.setText(R.string.conta_entrar_curto);
        }
        // (23/12, login automático) ligado: nada a fazer aqui, nem com o login vencido; desligado: o botão que ensina a ligar
        if (temConta && recusado == null && Conta.renovaSozinho(this)) {
            status.setText(R.string.conta_auto_ligado);
            corStatus = 0;
            entrar.setVisibility(View.GONE);
        }
        View auto = findViewById(R.id.conta_auto);
        auto.setVisibility(temConta && recusado == null && VoltaSozinha.existe(this) && !VoltaSozinha.ligada(this) ? View.VISIBLE : View.GONE);
        auto.setOnClickListener(v -> ligarEEntrar(FolhaDoLoginAutomatico.SO_LIGAR, false));
        // amber only when something needs doing (expired or refused); otherwise the normal secondary text
        status.setTextColor(corStatus != 0 ? ContextCompat.getColor(this, corStatus) : corSecundaria());
        TextView trocar = findViewById(R.id.conta_trocar);
        trocar.setText(temConta ? R.string.conta_trocar : R.string.conta_ajuda);
        trocar.setContentDescription(getString(R.string.conta_mais));
        trocar.setOnClickListener(this::menuDaConta);
        pintarPassos();
    }

    // ---- (23/12) o login automático (tools/VoltaSozinha) ----

    private static final String PREFS_LOGIN_AUTO = "cricri_login_auto";
    /** O que fazer na volta dos ajustes do Android (FolhaDoLoginAutomatico.SO_LIGAR...); 0 = não foi lá. */
    private int ligandoPara;

    /** Os 3 toques e, na volta, o login. {@code false}: não precisa ou este Android não tem (segue o jeito com o ✓). */
    private boolean ligarEEntrar(int depois, boolean faltou) {
        if (!VoltaSozinha.existe(this) || VoltaSozinha.ligada(this)) return false;
        FolhaDoLoginAutomatico.mostrar(this, depois, faltou, () -> {
            if (VoltaSozinha.abrirAjuste(this)) ligandoPara = depois;
            else entrarComOV(depois);
        }, () -> entrarComOV(depois));
        return true;
    }

    /** O jeito de sempre: a folha com o ✓ para quem nunca entrou; quem já entrou vai direto ao navegador. */
    private void entrarComOV(int depois) {
        if (depois == FolhaDoLoginAutomatico.SO_LIGAR) return;
        boolean jogar = depois == FolhaDoLoginAutomatico.ENTRAR_E_JOGAR;
        if (jogar && Conta.nomeLembrado(this) != null) renovarEJogar();
        else if (jogar) FolhaDoLogin.mostrar(this, false, true, Conta.loginFoiPedido(this), this::entrarEDepoisJogar, this::jogarSemConta, null);
        else explicarLogin(false);
    }

    /** De volta dos ajustes do Android: ligou, a conta do Google abre na hora; não ligou, a folha diz o que faltou. */
    private void voltouDosAjustesDoLogin() {
        int depois = ligandoPara;
        ligandoPara = 0;
        if (depois == 0) return;
        if (!VoltaSozinha.ligada(this)) {
            ligarEEntrar(depois, true);
            return;
        }
        Toast.makeText(this, R.string.login_auto_pronto, Toast.LENGTH_LONG).show();
        if (depois == FolhaDoLoginAutomatico.ENTRAR_E_JOGAR) entrarEDepoisJogar();
        else if (depois == FolhaDoLoginAutomatico.ENTRAR) abrirLoginDoGoogle();
    }

    /** No JOGAR com o login vencido, no máximo duas vezes: é na hora de entrar de novo que ele faz falta. */
    private boolean oferecerLoginAutomatico() {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS_LOGIN_AUTO, MODE_PRIVATE);
        int vezes = prefs.getInt("oferecido", 0);
        if (vezes >= 2 || !ligarEEntrar(FolhaDoLoginAutomatico.ENTRAR_E_JOGAR, false)) return false;
        prefs.edit().putInt("oferecido", vezes + 1).apply();
        return true;
    }

    /** O link já está ligado e nenhum login ficou pela metade: a conta do Google abre direto, sem explicar o ✓. */
    private boolean entraDireto() {
        return VoltaSozinha.ligada(this) && VoltaSozinha.soComLogin(this) && !Conta.loginFoiPedido(this);
    }

    private int corSecundaria() {
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.textColorSecondary, tv, true);
        return tv.resourceId != 0 ? ContextCompat.getColor(this, tv.resourceId) : tv.data;
    }

    // "Entrar": the first time, say what will happen (the step people miss is the ✓); after that, go.
    private void entrar() {
        if (Conta.nomeLembrado(this) != null) {
            Toast.makeText(this, EntradaRapidaActivity.lembreteDoLogin(this), Toast.LENGTH_LONG).show();
            abrirLoginDoGoogle();
            return;
        }
        if (entraDireto()) abrirLoginDoGoogle();
        else if (!ligarEEntrar(FolhaDoLoginAutomatico.ENTRAR, false)) explicarLogin(false);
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
                    if (abrirLoginDoGoogle(true)) Toast.makeText(this, EntradaRapidaActivity.lembreteDoLogin(this), Toast.LENGTH_LONG).show();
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
        EntradaRapidaActivity.esquecerConvidado(this);
        EntradaRapidaActivity.marcarVoltarParaAConta(this, aba == R.id.nav_conta);
        if (Conta.abrirLogin(this, outraConta)) return true;
        Toast.makeText(this, R.string.conta_sem_navegador, Toast.LENGTH_LONG).show();
        return false;
    }

    // ---- the CRICRI BR mod key (tools/ChaveBr): pasted from the site, kept encrypted ----

    /** (25/12) Com a chave aqui e o servidor dizendo que ela não vale, a conta NÃO está ligada: "Ligada" ao lado de "desligou" confundia. */
    private boolean brLigada() { return ChaveBr.temChave(this) && !SuporteBr.contaCaiu(this); }

    private boolean pintouCaiu;

    private void populateChaveBr() {
        boolean tem = brLigada();
        pintouCaiu = SuporteBr.contaCaiu(this);
        ((TextView) findViewById(R.id.chave_br_status)).setText(tem ? R.string.chave_br_ligada : pintouCaiu ? R.string.chave_br_caiu : R.string.chave_br_sem);
        MaterialButton botao = findViewById(R.id.chave_br_botao);
        String aguardando = tem ? null : dev.allofus.fusioncore.tools.ConectarBr.linkEmAndamento();
        // The account links by itself in the first CRICRI BR lobby (the card says so, with the 3 steps). The button exists only while a link
        // opened on the site waits to be confirmed ("Abrir site"); starting one is in "Como funciona?" → "Ligar pelo site". (11/11, ele: "menos complexidade") A linked account shows "Ligada" and nothing to press: erasing
        // the key was a filled "Apagar" beside it, the loudest thing of the block, done in one tap with no question; it is in the ⋮ now.
        botao.setVisibility(aguardando != null ? View.VISIBLE : View.GONE);
        View mais = findViewById(R.id.chave_br_mais);
        mais.setVisibility(ChaveBr.temChave(this) ? View.VISIBLE : View.GONE);
        mais.setOnClickListener(this::menuDaChaveBr);
        // (06/12) the level needs the CRICRI BR account: without it the line above says so and the button logs in
        findViewById(R.id.conta_nivel).setVisibility(tem ? View.VISIBLE : View.GONE);
        // (23/12) o site sem número e sem código: a conta deste celular já basta
        View site = findViewById(R.id.chave_br_site);
        site.setVisibility(tem ? View.VISIBLE : View.GONE);
        site.setOnClickListener(v -> abrirSiteLogado());
        TextView outroJeito = findViewById(R.id.chave_br_colar_link);
        outroJeito.setVisibility(tem ? View.GONE : View.VISIBLE);
        outroJeito.setOnClickListener(v -> { colarChaveBr(); populateChaveBr(); });
        TextView ajuda = findViewById(R.id.chave_br_ajuda_link);
        ajuda.setVisibility(tem ? View.GONE : View.VISIBLE);
        ajuda.setOnClickListener(v -> comoLigarBr());
        botao.setOnClickListener(v -> conectarOuAbrirSite());
        pintarPassos();
        atualizarResumo(versaoDoJogo != null);   // the key came or went: the big button says the next step
        findViewById(R.id.live_guia_link).setOnClickListener(v -> mostrarGuiaDaLive());
        // (24/12) rever ou retirar o aceite; sem o texto do servidor (ou sem login) a linha nem aparece
        TextView termos = findViewById(R.id.termos_link);
        termos.setVisibility(dev.allofus.fusioncore.tools.TermosBr.temOQueMostrar(this) ? View.VISIBLE : View.GONE);
        termos.setText(TermosActivity.estado(this));
        termos.setOnClickListener(v -> TermosActivity.abrirEmConta(this));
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

    private boolean pedindoSite;

    // "Abrir o site já logado" (tools/SiteLogado). Sem resposta do servidor, abre o site como antes, que ensina a entrar pelo jogo.
    private void abrirSiteLogado() {
        if (pedindoSite) return;
        if (!ChaveBr.temChave(this)) {
            Toast.makeText(this, R.string.chave_br_site_sem_conta, Toast.LENGTH_LONG).show();
            return;
        }
        pedindoSite = true;
        Toast.makeText(this, R.string.chave_br_site_abrindo, Toast.LENGTH_SHORT).show();
        dev.allofus.fusioncore.tools.SiteLogado.pedir(this, (link, motivo) -> {
            pedindoSite = false;
            if (isFinishing()) return;
            if (link != null) abrirNoNavegador(link);
            else if ("espere".equals(motivo)) Toast.makeText(this, R.string.chave_br_site_espere, Toast.LENGTH_LONG).show();
            // suspended, this answer is a 401 too: the site opens without asking to sign in again
            else if ("conta".equals(motivo)) abrirNoNavegador(BuildConfig.SITE_URL + (SuporteBr.suspensa(this) ? "/" : "/entrar"));
            else Toast.makeText(this, R.string.chave_br_sem_servidor, Toast.LENGTH_LONG).show();
        });
    }

    private void siteSePedido(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_SITE_LOGADO, false)) return;
        intent.removeExtra(EXTRA_SITE_LOGADO);
        abrirSiteLogado();
    }

    private void conectarOuAbrirSite() {
        String link = dev.allofus.fusioncore.tools.ConectarBr.linkEmAndamento();
        if (link != null && !brLigada()) abrirNoNavegador(link);
        else if (!brLigada()) conectarBr();
        populateChaveBr();
    }

    // ---- (17/11, ele: "vai ter um guia simples de como jogar em live, ali no login da twitch e pra jogar em live tem que ativar todos os
    // mods") Poucos passos e o botão que liga todos os mods de uma vez, dizendo se falta algum chegar do site. ----

    private void mostrarGuiaDaLive() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.live_guia_titulo)
                .setMessage(getString(filaVista == null || !ChaveBr.temChave(this) || filaVista.status != 200 ? R.string.live_fila_aqui
                        : filaVista.live != null ? R.string.inicio_live_agora_aberta
                        : filaVista.pausada != null ? R.string.inicio_live_agora_pausa : R.string.inicio_live_agora_fechada)
                        + "\n\n" + getString(R.string.live_guia_texto))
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

    // The ⋮ of a linked CRICRI BR account: the one thing left to do with it.
    private void menuDaChaveBr(View ancora) {
        android.widget.PopupMenu menu = new android.widget.PopupMenu(this, ancora);
        menu.getMenu().add(0, 1, 0, R.string.chave_br_apagar);
        menu.setOnMenuItemClickListener(item -> {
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
        botao.setEnabled(false);   // two quick taps would open the site twice
        mostrarLigando();
        Toast.makeText(this, R.string.chave_br_abrindo, Toast.LENGTH_LONG).show();
        dev.allofus.fusioncore.tools.ConectarBr.comecar(this, url -> {
            abrirNoNavegador(url);
            botao.setEnabled(true);
            if (!isDestroyed()) { populateChaveBr(); mostrarLigando(); }
        }, como -> {
            botao.setEnabled(true);
            if (isDestroyed()) return;
            if (como == dev.allofus.fusioncore.tools.ConectarBr.CONECTADA) ligandoPronto(); else fecharLigando();
            populateChaveBr();
            switch (como) {
                case dev.allofus.fusioncore.tools.ConectarBr.CONECTADA:
                    populateChaveBr();
                    populateLive();
                    perguntarSituacao();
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
        if (intent != null && intent.getBooleanExtra(EXTRA_ABRIR_SUPORTE, false)) {
            intent.removeExtra(EXTRA_ABRIR_SUPORTE);
            abrirSuporte(true);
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
        } else if (dev.allofus.fusioncore.tools.CentralDeAvisos.NO_APP_SUPORTE.equals(destino)) {
            abrirSuporte(true);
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
        dev.allofus.fusioncore.tools.CentralDeAvisos.Leitura l = ultimaDoSino;
        int novos = l == null || !l.ok() || !ChaveBr.temChave(this) ? 0
                : dev.allofus.fusioncore.tools.CentralDeAvisos.naoLidas(this, l.avisos);
        String quantos = novos > 9 ? "9+" : novos > 0 ? String.valueOf(novos) : "";
        String leitor = novos > 0 ? getString(R.string.avisos_sino_novos, novos) : getString(R.string.avisos_sino);
        TextView contagem = findViewById(R.id.avisos_contagem);
        contagem.setText(quantos);
        contagem.setVisibility(novos > 0 ? View.VISIBLE : View.GONE);
        findViewById(R.id.avisos_button).setContentDescription(leitor);
        inicio.avisos(quantos, leitor);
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
            if (entraDireto()) entrarEDepoisJogar();
            else if (!ligarEEntrar(FolhaDoLoginAutomatico.ENTRAR_E_JOGAR, false)) entrarComOV(FolhaDoLoginAutomatico.ENTRAR_E_JOGAR);
            return;
        }
        if (!oferecerLoginAutomatico()) renovarEJogar();
    }

    private void renovarEJogar() {
        // (06/12) straight to the login tab: one tap on its ✓ and the game starts; the sheet only after a tab left without the ✓
        if (EntradaRapidaActivity.abrirLoginDireto(this)) return;
        FolhaDoLogin.mostrar(this, true, true, true, this::entrarEDepoisJogar, () -> maybeLaunchBootstrap(BuildConfig.TARGET_PACKAGE), null);
    }

    private void entrarEDepoisJogar() {
        EntradaRapidaActivity.marcarJogarDepoisDoLogin(this, true);
        if (abrirLoginDoGoogle()) Toast.makeText(this, EntradaRapidaActivity.lembreteDoLogin(this), Toast.LENGTH_LONG).show();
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

        for (ModsManager.Mod mod : ordem) list.addView(linhaDoMod(inflater, list, mod, gameVersion));
        emBreve(list, inflater);
        filtrarMods();
    }

    private View linhaDoMod(LayoutInflater inflater, LinearLayout list, ModsManager.Mod mod, String gameVersion) {
        {
            View row = inflater.inflate(R.layout.item_mod, list, false);
            ((ImageView) row.findViewById(R.id.mod_icone)).setImageResource(icone(mod.icon));
            mostrarFoto(row.findViewById(R.id.mod_foto), row.findViewById(R.id.mod_icone), mod);
            ((TextView) row.findViewById(R.id.mod_name)).setText(mod.name);
            // (11/11, ele: "menos texto") who made it and the version are in the details sheet; the row names the author only when
            // the mod is not the app's own
            TextView autor = row.findViewById(R.id.mod_autor);
            autor.setText(autorEVersao(mod, R.string.mod_autor_format));
            boolean doApp = mod.author.isEmpty() || mod.author.equalsIgnoreCase(getString(R.string.autor_do_app));
            autor.setVisibility(doApp ? View.GONE : View.VISIBLE);
            ((TextView) row.findViewById(R.id.mod_description)).setText(mod.description);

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
        v.findViewById(R.id.sheet_video).setOnClickListener(x -> Tutorial.abrir(this, mod.hidden ? Tutorial.LOGIN : Tutorial.doMod(mod.id)));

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
        // (22/12) the first screen no longer carries the notices: all of them are here, the ones people look for first
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_sobre, null, false);
        ((TextView) v.findViewById(R.id.sobre_texto)).setText(getString(R.string.about_text_format, versoes, source));
        v.findViewById(R.id.sobre_politica).setOnClickListener(x -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.bv_politica_titulo)
                .setMessage(R.string.politica_privacidade_texto)
                .setPositiveButton(R.string.about_close, null)
                .show());
        // "Licenças" lists every piece of the app and its license (TERCEIROS.txt) and carries the "Ver licença" button, which opens the GPL.
        v.findViewById(R.id.sobre_licencas).setOnClickListener(x -> showTextAsset(R.string.about_third_party, "legal/TERCEIROS.txt", true));
        // (06/12) "Avaliar na Play Store": always there in the Play builds, no condition
        View avaliar = v.findViewById(R.id.avaliar_link);
        avaliar.setVisibility(dev.allofus.fusioncore.tools.PedidoDeAvaliacao.daPlay() ? View.VISIBLE : View.GONE);
        avaliar.setOnClickListener(x -> abrirPaginaNaLoja());
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.about_title)
                .setView(v)
                .setPositiveButton(R.string.about_close, null)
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
        Atalho.marcarJogou(this);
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
        // (24/12) os Termos do CRICRI BR aqui, com calma, e não no meio do jogo; aceito ou pulado, a tela volta com o mesmo pedido
        if (TermosActivity.antesDoJogo(this)) return;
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
