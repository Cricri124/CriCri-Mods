package dev.allofus.fusioncore.inicio;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import dev.allofus.fusioncore.R;
import dev.allofus.fusioncore.tools.SuporteBr;

/**
 * A primeira tela nova (22/12, folha 1 aprovada pelo CriCri): põe o layout em pé ou deitado no lugar dele, veste os fundos desenhados por
 * código e pinta o {@link EstadoDoInicio}. Não decide nada nem abre nada: os toques são ligados pelo SelectorActivity.
 */
public final class TelaInicial {
    private static final int PRETO = 0xFF121212;
    /** Tablet e tela larga: o conteúdo para de esticar aqui. */
    private static final int LARGURA_MAXIMA_EM_PE = 480, LARGURA_MAXIMA_DEITADO = 960;
    /** Deitado num celular baixo, o botão grande encolhe até aqui (em pé ele tem 87 dp no desenho). */
    private static final int MENOR_JOGAR_DEITADO = 76;

    private final Activity tela;
    private final ViewGroup lugar;
    private View raiz;
    private boolean deitado, maisAberto;
    private EstadoDoInicio estado;

    /** (22/12, 40208) O céu vivo: 12 quadros por segundo; o brilho do JOGAR a cada 8 s; a bateria e as animações do Android são olhadas
     *  a cada 1 s andando e a cada 2 s parado; 2 minutos sem toque, o céu para onde está (volta no toque ou ao abrir o app de novo). */
    public static final long QUADRO_MS = 83, BRILHO_A_CADA_MS = 8000, OLHAR_ANDANDO_MS = 1000, OLHAR_PARADO_MS = 2000, ESCONDIDA_MS = 500,
            PARA_SEM_TOQUE_MS = 2 * 60 * 1000L;
    // (22/12 15h30, medido no Redmi) A 20 quadros por segundo o app ia a 19–31% de um núcleo: cada quadro tem um custo fixo do Android
    // (Vulkan) e o vidro era o fundo do texto, então o texto com contorno era desenhado de novo a cada quadro. Agora o céu é uma view só
    // dele, atrás, e o texto e as luzes ficam guardados numa camada pronta (LAYER_TYPE_HARDWARE) enquanto o céu anda.
    /** Só no ENSAIO (pacote ...ensaio), para medir no celular sem montar de novo: o passo e a camada podem vir do Intent. */
    private static long quadroMs = QUADRO_MS;
    private static boolean comCamada = true;

    public static void ensaio(@Nullable android.content.Intent i) {
        if (i == null) return;
        quadroMs = Math.max(16, i.getLongExtra("ceu_ms", QUADRO_MS));
        comCamada = i.getBooleanExtra("ceu_camada", true);
    }
    private DesenhoDoMenu.Vidro vidro;
    private DesenhoDoMenu.Brilho brilho;
    /** Entre o onResume e o onPause. */
    private boolean aberta;
    private long proximoBrilho, proximaOlhada, ultimoToque;
    private boolean economia;
    /** Parado por 2 minutos sem toque (não pelo onPause). */
    private boolean dormindo;
    private int quadros;
    private final Runnable passo = this::passo;

    public TelaInicial(Activity tela, ViewGroup lugar) {
        this.tela = tela;
        this.lugar = lugar;
    }

    /** Monta (ou monta de novo, quando o celular vira ou a letra do Android muda). Depois disto os toques precisam ser ligados de novo. */
    public void montar() {
        parar();   // antes de tirar a tela velha: o passo dela sai da fila do Android junto
        lugar.removeAllViews();
        Configuration c = tela.getResources().getConfiguration();
        deitado = c.orientation == Configuration.ORIENTATION_LANDSCAPE;
        raiz = LayoutInflater.from(tela).inflate(R.layout.view_inicio, lugar, false);
        lugar.setBackground(new DesenhoDoMenu.Parede(tela, deitado));
        vestir();
        centralizar(c.screenWidthDp);
        lugar.addView(raiz);
        mostrarMais(false);
        if (aberta) andar();
        if (deitado) {
            View.OnLayoutChangeListener caber = (v, esq, cima, dir, baixo, antes1, antes2, antes3, antes4) -> caberDeitado();
            achar(R.id.inicio_rolagem).addOnLayoutChangeListener(caber);
            achar(R.id.inicio_conteudo).addOnLayoutChangeListener(caber);
        }
    }

    /** (22/12, 40208) Deitado num celular baixo (o Redmi da prova tem 310 dp de altura útil; o desenho, 342), MAIS OPÇÕES ficava embaixo da
     *  dobra. Só quando a altura não dá, o botão grande encolhe o que falta (até {@link #MENOR_JOGAR_DEITADO} dp, com o ícone junto). Em pé e
     *  em tela alta fica a medida do desenho; com a letra do Android grande, o que não couber rola, como antes. */
    private void caberDeitado() {
        if (maisAberto) return;   // aberto, a lista desce e a tela rola até ela: o botão grande não muda por isso
        ScrollView rolagem = achar(R.id.inicio_rolagem);
        View jogar = achar(R.id.inicio_jogar), aviso = achar(R.id.inicio_aviso_fila);
        View ultimo = aviso.getVisibility() == View.VISIBLE ? aviso : achar(R.id.inicio_mais);
        if (rolagem.getHeight() == 0 || ultimo.getHeight() == 0 || jogar.getHeight() == 0) return;
        android.graphics.Rect r = new android.graphics.Rect(0, 0, ultimo.getWidth(), ultimo.getHeight());
        rolagem.offsetDescendantRectToMyCoords(ultimo, r);
        int sobra = rolagem.getHeight() - rolagem.getPaddingBottom() - dp(4) - r.bottom;
        Resources res = tela.getResources();
        int desenho = res.getDimensionPixelSize(R.dimen.inicio_jogar_altura);
        int altura = Math.max(Math.min(desenho, jogar.getHeight() + sobra), Math.min(desenho, dp(MENOR_JOGAR_DEITADO)));
        if (Math.abs(altura - jogar.getMinimumHeight()) <= 1) return;
        ImageView icone = achar(R.id.inicio_jogar_icone);
        int lado = Math.min(res.getDimensionPixelSize(R.dimen.inicio_jogar_icone), altura - dp(17));
        // depois do layout: mudar a medida no meio dele não vale
        jogar.post(() -> {
            jogar.setMinimumHeight(altura);
            ViewGroup.LayoutParams lp = icone.getLayoutParams();
            if (lp.width != lado || lp.height != lado) {
                lp.width = lado;
                lp.height = lado;
                icone.setLayoutParams(lp);
            }
        });
    }

    public <T extends View> T achar(int id) { return raiz.findViewById(id); }

    private void vestir() {
        achar(R.id.inicio_topo).setBackground(new DesenhoDoMenu.Caixa(tela, 0xFF292929, PRETO, 2.5f, 9, 0xFF0C0C0C, 3, 0, 0));
        achar(R.id.inicio_janela).setBackground(new DesenhoDoMenu.Janela(tela));
        vidro = new DesenhoDoMenu.Vidro(tela);
        achar(R.id.inicio_ceu_caixa).setBackground(vidro);
        for (int id : new int[] { R.id.inicio_avisos, R.id.inicio_ajuda }) {
            achar(id).setBackground(new DesenhoDoMenu.Caixa(tela, 0xFF4A7F79, PRETO, 2, 7).comFolga(4, 7));
        }
        // a arte inteira do nosso ícone (o ícone pronto vem com o recorte que cada celular faz)
        Drawable nosso = tela.getDrawable(R.drawable.icone_cricri_arte);
        if (nosso != null) this.<ImageView>achar(R.id.inicio_icone).setImageDrawable(new DesenhoDoMenu.Icone(tela, nosso, 7, 0));
        this.<TextView>achar(R.id.inicio_nome).setText(tela.getString(R.string.app_name).toUpperCase(new java.util.Locale("pt", "BR")));
        achar(R.id.bloco_atualizacao).setBackground(new DesenhoDoMenu.Caixa(tela, 0xFF15181F, 0xFF0B0D10, 3, 11, 0, 0, 0xFF3B424E, 1.5f));
        achar(R.id.inicio_mods).setBackground(new DesenhoDoMenu.Botao(tela, DesenhoDoMenu.Cor.TEAL));
        achar(R.id.inicio_conta).setBackground(new DesenhoDoMenu.Botao(tela, DesenhoDoMenu.Cor.TEAL));
        View capa = raiz.findViewById(R.id.inicio_tutorial_capa);   // só em pé; deitado o tutorial fica em MAIS OPÇÕES
        if (capa != null) {
            ehBotao(achar(R.id.inicio_tutorial));
        }
        achar(R.id.inicio_equipe).setBackground(new DesenhoDoMenu.Botao(tela, DesenhoDoMenu.Cor.CINZA));
        View jogar = achar(R.id.inicio_jogar);
        jogar.setBackground(new DesenhoDoMenu.Botao(tela, DesenhoDoMenu.Cor.AGUA));
        // o brilho que passa fica por cima, junto do desenho do toque (que continua igual)
        brilho = new DesenhoDoMenu.Brilho(tela);
        Drawable toque = jogar.getForeground();
        jogar.setForeground(toque == null ? brilho : new LayerDrawable(new Drawable[] { toque, brilho }));
        achar(R.id.inicio_mais_lista).setBackground(
                new DesenhoDoMenu.Caixa(tela, 0xFF15181F, 0xFF0B0D10, 3, 11, 0, 0, 0xFF3B424E, 1.5f).retaEmCima());
        View pe = raiz.findViewById(R.id.inicio_pe);   // só em pé: deitado, o botão grande fica na coluna da direita
        if (pe != null) pe.setBackground(new DesenhoDoMenu.Pe(tela));

        Drawable vip = tela.getDrawable(R.drawable.ic_inicio_estrela);
        if (vip != null) {
            vip.setBounds(0, 0, dp(16), dp(16));
            this.<TextView>achar(R.id.inicio_selo_vip).setCompoundDrawablesRelative(vip, null, null, null);
        }

        opcao(R.id.inicio_op_tutorial, R.drawable.ic_inicio_tocar, R.string.inicio_op_tutorial);
        achar(R.id.inicio_op_tutorial).setVisibility(capa == null ? View.VISIBLE : View.GONE);
        ehBotao(achar(R.id.inicio_op_tutorial));
        opcao(R.id.inicio_op_equipe, R.drawable.ic_suporte_balao, R.string.suporte_op_falar);
        achar(R.id.inicio_op_equipe).setVisibility(deitado ? View.VISIBLE : View.GONE);
        opcao(R.id.inicio_op_assistir, R.drawable.ic_inicio_live, R.string.inicio_op_assistir);
        opcao(R.id.inicio_op_atalho, R.drawable.ic_inicio_atalho, R.string.inicio_op_atalho);
        opcao(R.id.inicio_op_live, R.drawable.ic_inicio_live, R.string.inicio_op_live);
        opcao(R.id.inicio_op_nivel, R.drawable.ic_inicio_estrela, R.string.inicio_op_nivel);
        opcao(R.id.inicio_op_ajustes, R.drawable.ic_inicio_ajustes, R.string.inicio_op_ajustes);
        opcao(R.id.inicio_op_sobre, R.drawable.ic_inicio_sobre, R.string.inicio_op_sobre);
        achar(R.id.inicio_op_assistir).setVisibility(View.GONE);

        for (int id : new int[] { R.id.inicio_avisos, R.id.inicio_ajuda, R.id.inicio_acao, R.id.inicio_mods, R.id.inicio_conta, R.id.inicio_mais,
                R.id.inicio_jogar, R.id.inicio_op_assistir, R.id.inicio_op_atalho, R.id.inicio_op_live, R.id.inicio_op_nivel,
                R.id.inicio_op_ajustes, R.id.inicio_op_sobre, R.id.inicio_equipe, R.id.inicio_op_equipe, R.id.inicio_castigo_botao }) ehBotao(achar(id));
        achar(R.id.inicio_mais).setOnClickListener(v -> mostrarMais(!maisAberto));
    }

    /** (23/12) NÃO SEI O QUE FAZER: com a parte do vídeo do passo de agora até ser aberto uma vez ({@code visto}); depois, uma linha fina. */
    public void pintarTutorial(boolean visto, int resumo) {
        View cartao = raiz.findViewById(R.id.inicio_tutorial);
        if (cartao == null) return;
        cartao.setBackground(visto ? new DesenhoDoMenu.Botao(tela, DesenhoDoMenu.Cor.CINZA)
                : new DesenhoDoMenu.Caixa(tela, 0xFF15181F, PRETO, 3, 11, 0, 0, 0xFFF7C71F, 2.5f));
        TextView sub = achar(R.id.inicio_tutorial_sub);
        sub.setText(resumo);
        sub.setVisibility(visto ? View.GONE : View.VISIBLE);
        View capa = achar(R.id.inicio_tutorial_capa);
        ViewGroup.LayoutParams lp = capa.getLayoutParams();
        lp.width = dp(visto ? 34 : 84);
        lp.height = dp(visto ? 34 : 58);
        capa.setLayoutParams(lp);
        ((ViewGroup) capa).getChildAt(0).setVisibility(visto ? View.GONE : View.VISIBLE);
        capa.setBackground(visto ? null : new DesenhoDoMenu.Caixa(tela, 0xFF0B0D10, PRETO, 2.5f, 7));
        cartao.setContentDescription(tela.getString(R.string.inicio_tutorial) + ". " + tela.getString(resumo));
    }

    private void opcao(int linha, int icone, int nome) {
        View v = achar(linha);
        ((ImageView) v.findViewById(R.id.opcao_icone)).setImageResource(icone);
        ((TextView) v.findViewById(R.id.opcao_nome)).setText(nome);
        v.setContentDescription(tela.getString(nome));
        v.findViewById(R.id.opcao_nome).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private void centralizar(int larguraDp) {
        int sobra = Math.max(0, larguraDp - (deitado ? LARGURA_MAXIMA_DEITADO : LARGURA_MAXIMA_EM_PE)) / 2;
        if (sobra == 0) return;
        View conteudo = achar(R.id.inicio_conteudo);
        conteudo.setPadding(dp(sobra), conteudo.getPaddingTop(), dp(sobra), conteudo.getPaddingBottom());
        View pe = raiz.findViewById(R.id.inicio_pe);
        if (pe != null) pe.setPadding(dp(sobra + 12), pe.getPaddingTop(), dp(sobra + 12), pe.getPaddingBottom());
    }

    // ------------------------------------------------------------------ pintar

    /** @param iconeDoJogo o ícone do Among Us INSTALADO neste celular, lido do Android agora (não vem no app); null sem o jogo */
    public void pintar(EstadoDoInicio e, @Nullable Drawable iconeDoJogo) {
        estado = e;
        // (22/12 15h20) o boneco do jogo pelo céu ficou de fora: na MIUI o ícone vem sem camadas (não aparecia) e, para ficar bonito,
        // pedia 15 quadros por segundo o tempo todo (CPU acima de 10%). O Vidro.boneco continua pronto para outra versão.
        Resources r = tela.getResources();
        mostrar(R.id.inicio_selos, e.seloDaLive);
        this.<TextView>achar(R.id.inicio_selo_live).setText(e.aoVivo() ? R.string.inicio_ao_vivo : R.string.inicio_fila_aberta);
        mostrar(R.id.inicio_selo_live, e.seloDaLive && (e.aoVivo() || e.situacao != EstadoDoInicio.Situacao.FILA_PAUSADA));
        mostrar(R.id.inicio_selo_vip, e.seloVip);
        escrever(R.id.inicio_titulo, r.getString(e.titulo));
        escrever(R.id.inicio_texto, e.texto(r));

        castigo(e, r);
        equipe(e.respostas(), r);

        // na live, no lugar das luzes entra o botão da fila (folha 1, "live")
        mostrar(R.id.inicio_luzes, !e.seloDaLive && !e.janelaDoCastigo());
        luz(R.id.inicio_luz_jogo, R.id.inicio_luz_jogo_icone, R.id.inicio_luz_jogo_nome, R.string.inicio_luz_jogo, e.jogo);
        luz(R.id.inicio_luz_conta, R.id.inicio_luz_conta_icone, R.id.inicio_luz_conta_nome, R.string.inicio_luz_conta, e.conta);
        luz(R.id.inicio_luz_mods, R.id.inicio_luz_mods_icone, R.id.inicio_luz_mods_nome, R.string.inicio_luz_mods, e.mods);

        View acao = achar(R.id.inicio_acao);
        acao.setVisibility(e.acao == EstadoDoInicio.Acao.NENHUMA ? View.GONE : View.VISIBLE);
        if (e.acao != EstadoDoInicio.Acao.NENHUMA) {
            boolean fila = e.acao == EstadoDoInicio.Acao.ENTRAR_NA_FILA;
            int nome = fila ? (e.entrando() ? R.string.inicio_entrando : R.string.inicio_entrar_na_fila)
                    : e.acao == EstadoDoInicio.Acao.VER_A_FILA ? R.string.inicio_ver_se_abriu : R.string.inicio_tentar;
            acao.setBackground(new DesenhoDoMenu.Botao(tela, fila ? DesenhoDoMenu.Cor.VERDE : DesenhoDoMenu.Cor.TEAL));
            escrever(R.id.inicio_acao_letra, r.getString(nome));
            acao.setContentDescription(r.getString(nome));
            acao.setEnabled(!e.entrando());
        }

        grande(e, iconeDoJogo, r);

        String mods = e.subMods(r), conta = e.subConta(r);
        escrever(R.id.inicio_mods_sub, mods);
        escrever(R.id.inicio_conta_sub, conta);
        achar(R.id.inicio_mods).setContentDescription(r.getString(R.string.inicio_mods) + ", " + mods);
        achar(R.id.inicio_conta).setContentDescription(r.getString(R.string.inicio_conta) + ", " + conta);

        TextView aviso = achar(R.id.inicio_aviso_fila);
        int texto = e.avisoDaFila == EstadoDoInicio.AvisoDaFila.SEM_RESPOSTA ? R.string.inicio_fila_sem_resposta
                : e.avisoDaFila == EstadoDoInicio.AvisoDaFila.ESPERE ? R.string.inicio_fila_espere
                : e.avisoDaFila == EstadoDoInicio.AvisoDaFila.CONTA_CAIU ? R.string.inicio_fila_conta_caiu : 0;
        aviso.setVisibility(texto == 0 ? View.GONE : View.VISIBLE);
        if (texto != 0) aviso.setText(texto);
    }

    /** (24/12, folha 2 aprovada) SUSPENSO DO CRICRI BR no lugar de TUDO PRONTO: o vidro fica vermelho e sem céu, e o JOGAR continua. */
    private void castigo(EstadoDoInicio e, Resources r) {
        boolean sim = e.janelaDoCastigo(), liberado = e.situacao == EstadoDoInicio.Situacao.LIBERADO, chat = e.situacao == EstadoDoInicio.Situacao.SEM_CHAT;
        View caixa = achar(R.id.inicio_ceu_caixa);
        if (sim) caixa.setBackgroundResource(liberado ? R.drawable.suporte_liberado_vidro : R.drawable.suporte_castigo_vidro);
        else if (caixa.getBackground() != vidro) caixa.setBackground(vidro);
        mostrar(R.id.inicio_castigo, sim);
        mostrar(R.id.inicio_titulo, !sim);
        mostrar(R.id.inicio_texto, !sim);
        if (!sim) return;
        this.<ImageView>achar(R.id.inicio_castigo_icone).setImageResource(liberado ? R.drawable.ic_inicio_certo : R.drawable.ic_suporte_martelo);
        escrever(R.id.inicio_castigo_titulo, deitado ? r.getString(e.titulo).replace('\n', ' ') : r.getString(e.titulo));
        mostrar(R.id.inicio_castigo_texto, liberado || chat);
        if (liberado || chat) escrever(R.id.inicio_castigo_texto, liberado ? e.texto(r) : r.getString(R.string.castigo_sem_chat_texto));
        mostrar(R.id.inicio_castigo_tempo, !liberado);
        long falta = e.faltaDoCastigo();
        mostrar(R.id.inicio_castigo_rotulo, falta >= 0);
        escrever(R.id.inicio_castigo_rotulo, r.getString(chat ? R.string.castigo_chat_volta_em : R.string.castigo_volta_em));
        escrever(R.id.inicio_castigo_falta, falta >= 0 ? SuporteBr.duracao(falta) : r.getString(R.string.castigo_sem_data));
        View botao = achar(R.id.inicio_castigo_botao);
        botao.setBackgroundResource(liberado ? R.drawable.peca_botao_teal : R.drawable.peca_botao_amarelo);
        this.<TextView>achar(R.id.inicio_castigo_botao).setTextColor(liberado ? 0xFFD6FFF8 : 0xFF241C00);
        String nome = r.getString(liberado ? R.string.castigo_ver_resposta : R.string.castigo_ver_motivo);
        escrever(R.id.inicio_castigo_botao, nome);
        botao.setContentDescription(nome);
        mostrar(R.id.inicio_castigo_legenda, !liberado);
        if (!liberado) escrever(R.id.inicio_castigo_legenda, e.texto(r));
    }

    /** FALAR COM A EQUIPE e quantas respostas esperam. Deitado, o botão mora em MAIS OPÇÕES e só sobe para cá quando há resposta. */
    private void equipe(int respostas, Resources r) {
        String quantas = respostas == 0 ? "" : r.getQuantityString(R.plurals.suporte_respostas, respostas, respostas);
        // celular estreito ou letra grande: só o número, para FALAR COM A EQUIPE continuar legível (o leitor de tela diz tudo)
        android.content.res.Configuration c = r.getConfiguration();
        boolean cabe = (deitado ? c.screenWidthDp / 2f : c.screenWidthDp) - 20 >= 290 * c.fontScale;
        mostrar(R.id.inicio_equipe, !deitado || respostas > 0);
        mostrar(R.id.inicio_equipe_numero, respostas > 0);
        escrever(R.id.inicio_equipe_numero, cabe ? quantas : String.valueOf(respostas));
        achar(R.id.inicio_equipe).setContentDescription(r.getString(R.string.suporte_op_falar) + (respostas == 0 ? "" : ", " + quantas));
    }

    private void grande(EstadoDoInicio e, @Nullable Drawable iconeDoJogo, Resources r) {
        boolean jogar = e.grande == EstadoDoInicio.Grande.JOGAR;
        ImageView icone = achar(R.id.inicio_jogar_icone);
        icone.setVisibility(jogar && iconeDoJogo != null ? View.VISIBLE : View.GONE);
        icone.setImageDrawable(iconeDoJogo == null ? null : new DesenhoDoMenu.Icone(tela, iconeDoJogo, 12, 2.5f));
        LetraDoMenu letra = achar(R.id.inicio_jogar_letra);
        letra.setGravity(iconeDoJogo == null ? Gravity.CENTER_HORIZONTAL : Gravity.END);
        mostrar(R.id.inicio_jogar_letra, jogar);
        mostrar(R.id.inicio_jogar_outra, !jogar);
        int nome = jogar ? R.string.inicio_jogar
                : e.grande == EstadoDoInicio.Grande.ENTRAR ? R.string.inicio_entrar_google : R.string.inicio_instalar;
        if (!jogar) escrever(R.id.inicio_jogar_outra, r.getString(nome));

        TextView legenda = achar(R.id.inicio_legenda);
        boolean link = e.link != EstadoDoInicio.Link.NENHUM;
        legenda.setText(link ? e.link == EstadoDoInicio.Link.ENTRAR ? R.string.inicio_link_entrar : R.string.inicio_jogar_sem_conta : e.legenda);
        legenda.setTextColor(link ? 0xFF93F4E2 : 0xFFCFE0DD);
        legenda.setPaintFlags(link ? legenda.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG : legenda.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
        // o texto comum tem o lugar do desenho; o link ganha os 48 dp do dedo
        legenda.setMinHeight(link ? dp(48) : 0);
        legenda.setPadding(0, link ? 0 : dp(4), 0, link ? 0 : dp(12));
        legenda.setClickable(link);
        legenda.setFocusable(link);
        // deitado, o desenho não tem a frase embaixo do JOGAR: só o link aparece (e "Os outros servidores continuam abertos", que a pessoa
        // suspensa precisa ler), e a frase fica para o leitor de tela
        legenda.setVisibility(deitado && !link && e.legenda != R.string.castigo_outros_servidores ? View.GONE : View.VISIBLE);
        legenda.setImportantForAccessibility(link ? View.IMPORTANT_FOR_ACCESSIBILITY_YES : View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        achar(R.id.inicio_jogar).setContentDescription(link ? r.getString(nome) : r.getString(nome) + ". " + r.getString(e.legenda));
    }

    private void luz(int caixa, int icone, int nome, int texto, EstadoDoInicio.Luz luz) {
        boolean certo = luz == EstadoDoInicio.Luz.CERTO, falta = luz == EstadoDoInicio.Luz.FALTA;
        View v = achar(caixa);
        v.setBackground(new DesenhoDoMenu.Caixa(tela, certo ? 0xFF12572C : falta ? 0xFFF7C71F : 0xFF2B2F36, 0xFF000000, 2.5f, 9));
        this.<ImageView>achar(icone).setImageResource(certo ? R.drawable.ic_inicio_certo : falta ? R.drawable.ic_inicio_falta : R.drawable.ic_inicio_cadeado);
        this.<TextView>achar(nome).setTextColor(certo ? 0xFFDCFFE6 : falta ? 0xFF241C00 : 0xFFAAB2BD);
        String s = tela.getString(texto);
        v.setContentDescription(tela.getString(certo ? R.string.inicio_luz_certo : falta ? R.string.inicio_luz_falta : R.string.inicio_luz_desligado, s));
        v.setFocusable(false);
        ViewCompat.setScreenReaderFocusable(v, true);
    }

    /** O número do sino; vazio esconde. */
    public void avisos(String quantos, String paraOLeitor) {
        TextView n = achar(R.id.inicio_avisos_numero);
        n.setText(quantos);
        n.setVisibility(quantos.isEmpty() ? View.GONE : View.VISIBLE);
        achar(R.id.inicio_avisos).setContentDescription(paraOLeitor);
    }

    public EstadoDoInicio estado() { return estado; }

    // ------------------------------------------------------------------ o céu vivo

    /**
     * (22/12, 40208) A tela está na frente (onResume) ou não (onPause). O céu só anda com ela na frente e visível; no onPause ele para
     * onde está, sem nenhum passo na fila do Android.
     */
    public void aberta(boolean sim) {
        aberta = sim;
        if (sim) andar();
        else parar();
    }

    private void andar() {
        if (raiz == null || vidro == null) return;
        raiz.removeCallbacks(passo);
        long agora = SystemClock.uptimeMillis();
        vidro.voltou(agora);
        proximoBrilho = Math.max(proximoBrilho, agora + BRILHO_A_CADA_MS);
        proximaOlhada = 0;
        ultimoToque = agora;
        dormindo = false;
        passo();
    }

    /** Qualquer toque na tela (SelectorActivity.onUserInteraction): o céu parado por falta de toque volta a andar. */
    public void tocou() {
        ultimoToque = SystemClock.uptimeMillis();
        if (dormindo && aberta) andar();
    }

    public boolean dormindo() { return dormindo; }

    private void parar() {
        if (raiz != null) raiz.removeCallbacks(passo);
        camada(false);
    }

    /** O texto e as luzes do vidro numa camada pronta enquanto o céu anda: o quadro do céu não desenha as letras de novo. */
    private void camada(boolean sim) {
        if (raiz == null) return;
        View conteudo = achar(R.id.inicio_vidro);
        int tipo = sim && comCamada ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE;
        if (conteudo.getLayerType() != tipo) conteudo.setLayerType(tipo, null);
    }

    private void passo() {
        if (!aberta || raiz == null || vidro == null) return;
        long agora = SystemClock.uptimeMillis();
        if (agora >= proximaOlhada) {
            economia = deveFicarParado();
            proximaOlhada = agora + (economia ? OLHAR_PARADO_MS : OLHAR_ANDANDO_MS);
        }
        if (economia) {
            // bateria em economia ou animações desligadas: o desenho parado da folha 1, olhando de novo de vez em quando
            if (vidro.andando() || brilho.correndo()) {
                vidro.parado();
                brilho.apagar();
                vidro.invalidateSelf();
                brilho.invalidateSelf();
            }
            camada(false);
            raiz.postDelayed(passo, OLHAR_PARADO_MS);
            return;
        }
        if (!raiz.isShown()) {
            // outra aba na frente: nada desenha, só confere de novo daqui a pouco
            raiz.postDelayed(passo, ESCONDIDA_MS);
            return;
        }
        if (agora - ultimoToque >= PARA_SEM_TOQUE_MS && !vidro.cadenteNoAr() && !brilho.correndo()) {
            // 2 minutos sem toque: o céu para onde está, sem nada no meio do caminho, até um toque ou o app abrir de novo
            dormindo = true;
            camada(false);
            return;
        }
        quadros++;
        // brilhava: para apagar o último quadro do brilho quando ele acaba (senão a faixa fica parada no fim do botão)
        boolean brilhava = brilho.correndo();
        brilho.tempo(agora);
        if (!podeBrilhar()) {
            brilho.apagar();
            proximoBrilho = Math.max(proximoBrilho, agora + BRILHO_A_CADA_MS);
        } else if (!brilho.correndo() && agora >= proximoBrilho) {
            // uma coisa de cada vez: com a estrela cadente no céu ou o guia explicando a tela, o brilho espera
            if (vidro.cadenteNoAr() || guiaNaTela()) proximoBrilho = agora + 500;
            else {
                brilho.comecar(agora);
                proximoBrilho = agora + BRILHO_A_CADA_MS;
            }
        }
        vidro.tempo(agora, !brilho.correndo());
        vidro.invalidateSelf();
        if (brilhava || brilho.correndo()) brilho.invalidateSelf();
        camada(true);
        raiz.postOnAnimationDelayed(passo, quadroMs);
    }

    /** O brilho do JOGAR só com tudo pronto para jogar: o botão grande é JOGAR, nada pede outro toque e o guia não está na tela. */
    private boolean podeBrilhar() {
        EstadoDoInicio e = estado;
        if (e == null || e.grande != EstadoDoInicio.Grande.JOGAR || e.acao != EstadoDoInicio.Acao.NENHUMA || maisAberto) return false;
        if (e.titulo != R.string.inicio_pronto && e.titulo != R.string.inicio_pode_jogar) return false;
        return achar(R.id.inicio_jogar).isShown();
    }

    /** O balão do guia (Guia) está explicando a tela: olhado só quando o brilho ia passar, a cada 6 s. */
    private boolean guiaNaTela() {
        return tela.getWindow() != null && tela.getWindow().getDecorView().findViewWithTag("cricri_guia") != null;
    }

    /** Bateria em economia ou animações desligadas no Android (Programador > escala de animação, ou a acessibilidade). */
    private boolean deveFicarParado() {
        PowerManager energia = (PowerManager) tela.getSystemService(android.content.Context.POWER_SERVICE);
        if (energia != null && energia.isPowerSaveMode()) return true;
        if (Build.VERSION.SDK_INT >= 26) return !ValueAnimator.areAnimatorsEnabled();
        return Settings.Global.getFloat(tela.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
    }

    /** Para os testes e o vídeo de prova. */
    public DesenhoDoMenu.Vidro vidro() { return vidro; }

    public DesenhoDoMenu.Brilho brilho() { return brilho; }

    /** Quantos passos o céu deu (para os testes: parado, não cresce). */
    public int quadros() { return quadros; }

    // ------------------------------------------------------------------ mais opções

    public boolean maisAberto() { return maisAberto; }

    public void mostrarMais(boolean abrir) {
        maisAberto = abrir;
        View botao = achar(R.id.inicio_mais), lista = achar(R.id.inicio_mais_lista);
        lista.setVisibility(abrir ? View.VISIBLE : View.GONE);
        botao.setBackground(new DesenhoDoMenu.Botao(tela, DesenhoDoMenu.Cor.CINZA, abrir));
        botao.setPadding(botao.getPaddingLeft(), dp(3), botao.getPaddingRight(), dp(abrir ? 7 : 10));   // aberto, sem a sombra
        botao.setMinimumHeight(tela.getResources().getDimensionPixelSize(R.dimen.inicio_mais_altura) - dp(abrir ? 3 : 0));
        achar(R.id.inicio_mais_seta).setRotation(abrir ? 180 : 0);
        botao.setContentDescription(tela.getString(R.string.inicio_mais));
        ViewCompat.setStateDescription(botao, tela.getString(abrir ? R.string.inicio_mais_aberto : R.string.inicio_mais_fechado));
        if (abrir) {
            ScrollView rolagem = achar(R.id.inicio_rolagem);
            View bloco = (View) botao.getParent();
            // a lista toda na tela: o botão sobe até onde der
            rolagem.post(() -> {
                if (!maisAberto) return;
                android.graphics.Rect r = new android.graphics.Rect(0, 0, bloco.getWidth(), bloco.getHeight());
                rolagem.offsetDescendantRectToMyCoords(bloco, r);
                rolagem.smoothScrollTo(0, Math.min(r.top - dp(6), Math.max(0, r.bottom + dp(14) - rolagem.getHeight())));
            });
        }
    }

    // ------------------------------------------------------------------ ajuda

    private void escrever(int id, String texto) {
        TextView t = achar(id);
        // a mesma frase não é dita de novo pelo leitor de tela a cada volta para o app
        if (!texto.contentEquals(t.getText())) t.setText(texto);
    }

    private void mostrar(int id, boolean sim) { achar(id).setVisibility(sim ? View.VISIBLE : View.GONE); }

    private int dp(float v) { return Math.round(v * tela.getResources().getDisplayMetrics().density); }

    /** Estas peças são caixas com desenho: o leitor de tela precisa dizer "botão". */
    private static void ehBotao(View v) {
        v.setClickable(true);
        v.setFocusable(true);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
    }
}
