package dev.allofus.fusioncore.tools;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.text.NumberFormat;
import java.util.Locale;

import dev.allofus.fusioncore.R;

/**
 * A folha do Sábado CriCri (06/12/2026), desenhada a partir do {@code GET /api/mod/sabado}: o evento ao vivo (ou o próximo, com a
 * contagem regressiva pela hora do servidor), a meta da comunidade, a parte da conta, as recompensas, as regras, o PARTICIPAR e, depois
 * do fim, o resumo do último com o que a conta ganhou. O app não troca de sala sozinho: o PARTICIPAR dá o código, que vai copiado.
 */
public final class TelaDoSabado {
    /** Destino que a folha pede para a tela (o mesmo da central) e o "abrir o jogo". */
    public static final String ABRIR_O_JOGO = "app:jogar";

    private final Activity tela;
    private final TelaDaCentral.Destino destino;
    private final BottomSheetDialog folha;
    @Nullable private SabadoDoApp.Leitura leitura;
    private boolean pedindo;

    private TelaDoSabado(Activity tela, TelaDaCentral.Destino destino) {
        this.tela = tela;
        this.destino = destino;
        folha = new BottomSheetDialog(tela);
        folha.setContentView(R.layout.sheet_sabado);
        folha.getBehavior().setSkipCollapsed(true);
        folha.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
    }

    public static TelaDoSabado abrir(Activity tela, TelaDaCentral.Destino destino) {
        SabadoDoApp.fecharNoAndroid(tela);
        TelaDoSabado t = new TelaDoSabado(tela, destino);
        t.folha.show();
        t.desenhar();
        SabadoDoApp.buscar(tela, l -> {
            t.leitura = l;
            if (t.folha.isShowing()) t.desenhar();
        });
        return t;
    }

    BottomSheetDialog folha() {
        return folha;
    }

    void mostrar(SabadoDoApp.Leitura l) {
        leitura = l;
        desenhar();
    }

    private void desenhar() {
        TextView estado = folha.findViewById(R.id.sabado_estado);
        TextView nome = folha.findViewById(R.id.sabado_nome);
        TextView sub = folha.findViewById(R.id.sabado_sub);
        LinearProgressIndicator barra = folha.findViewById(R.id.sabado_barra);
        TextView meta = folha.findViewById(R.id.sabado_meta);
        LinearLayout corpo = folha.findViewById(R.id.sabado_corpo);
        MaterialButton participar = folha.findViewById(R.id.sabado_participar);
        MaterialButton acao = folha.findViewById(R.id.sabado_acao);
        if (estado == null || nome == null || sub == null || barra == null || meta == null || corpo == null || participar == null
                || acao == null) return;
        corpo.removeAllViews();
        barra.setVisibility(View.GONE);
        meta.setVisibility(View.GONE);
        participar.setVisibility(View.GONE);
        acao.setVisibility(View.GONE);
        estado.setText("");
        nome.setText(R.string.sabado_titulo);

        SabadoDoApp.Leitura l = leitura;
        if (l == null) {
            sub.setText(R.string.sabado_buscando);
            return;
        }
        if (l.semConta() && SuporteBr.suspensa(tela)) {
            sub.setText(R.string.castigo_sabado);   // (24/12) suspensa, o servidor responde o mesmo 401: a conta continua ligada
            return;
        }
        if (l.semConta()) {
            sub.setText(R.string.sabado_sem_conta);
            acao.setText(R.string.avisos_ligar_conta);
            acao.setOnClickListener(v -> {
                folha.dismiss();
                destino.abrir(CentralDeAvisos.NO_APP_CONTA);
            });
            acao.setVisibility(View.VISIBLE);
            return;
        }
        if (!l.ok()) {
            sub.setText(R.string.sabado_sem_rede);
            acao.setText(R.string.avisos_tentar_de_novo);
            acao.setOnClickListener(v -> {
                leitura = null;
                desenhar();
                SabadoDoApp.buscar(tela, nova -> {
                    leitura = nova;
                    if (folha.isShowing()) desenhar();
                });
            });
            acao.setVisibility(View.VISIBLE);
            return;
        }

        SabadoDoApp.Evento e = l.evento;
        if (e != null) {
            desenharEvento(l, e, estado, nome, sub, barra, meta, corpo, participar);
            return;
        }
        if (l.resumo != null) {
            desenharResumo(l.resumo, estado, nome, sub, corpo);
            SabadoDoApp.resumoVisto(tela, l.resumo);
            return;
        }
        sub.setText(R.string.sabado_nada);
    }

    private void desenharEvento(SabadoDoApp.Leitura l, SabadoDoApp.Evento e, TextView estado, TextView nome, TextView sub,
                                LinearProgressIndicator barra, TextView meta, LinearLayout corpo, MaterialButton participar) {
        nome.setText(e.nome);
        if (e.aoVivo()) {
            estado.setText(e.ensaio ? R.string.sabado_ensaio : R.string.sabado_ao_vivo);
            long falta = l.faltaPara(e.fim);
            String quando = falta > 0 ? tela.getString(R.string.sabado_acaba_em, SabadoDoApp.duracao(falta)) : e.quando;
            sub.setText(juntar(quando, e.descricao));
        } else {
            estado.setText(R.string.sabado_proximo);
            long falta = l.faltaPara(e.inicio);
            String quando = falta > 0 ? tela.getString(R.string.sabado_comeca_em, SabadoDoApp.duracao(falta)) + " · " + e.quando : e.quando;
            sub.setText(juntar(quando, e.descricao));
        }

        if (e.meta > 0) {
            barra.setProgressCompat(e.porcento, false);
            barra.setContentDescription(tela.getString(R.string.sabado_objetivo, e.objetivo) + ". " + e.porcento + "%");
            barra.setVisibility(View.VISIBLE);
            meta.setText(juntar(tela.getString(R.string.sabado_objetivo, e.objetivo),
                    tela.getString(R.string.sabado_meta, numero(e.progresso), numero(e.meta), e.porcento, e.participantes)));
            meta.setVisibility(View.VISIBLE);
        } else if (!e.objetivo.isEmpty()) {
            meta.setText(tela.getString(R.string.sabado_objetivo, e.objetivo));
            meta.setVisibility(View.VISIBLE);
        }

        SabadoDoApp.Eu eu = l.eu;
        if (eu != null && eu.precisa > 0) {
            titulo(corpo, R.string.sabado_sua_parte);
            texto(corpo, tela.getString(R.string.sabado_sua_parte_texto, Math.min(eu.partidas, eu.precisa), eu.precisa)
                    + (eu.cumpriu ? "\n" + tela.getString(R.string.sabado_cumpriu) : ""));
        }
        if (!e.recompensas.isEmpty()) {
            titulo(corpo, R.string.sabado_recompensas);
            StringBuilder b = new StringBuilder();
            for (SabadoDoApp.Recompensa r : e.recompensas) {
                if (b.length() > 0) b.append('\n');
                String n = r.quantidade > 1 ? r.quantidade + " × " + r.nome : r.nome;
                b.append("• ").append(r.soComMeta ? tela.getString(R.string.sabado_so_com_meta, n) : n);
            }
            texto(corpo, b.toString());
        }
        if (!e.comoParticipar.isEmpty() || e.precisaDoMod) {
            titulo(corpo, R.string.sabado_como_participar);
            texto(corpo, juntar(maiuscula(e.comoParticipar), e.precisaDoMod ? tela.getString(R.string.sabado_precisa_mod) : ""));
        }
        if (!e.requisitos.isEmpty()) {
            titulo(corpo, R.string.sabado_regras);
            StringBuilder b = new StringBuilder();
            for (String r : e.requisitos) {
                if (b.length() > 0) b.append('\n');
                b.append("• ").append(r);
            }
            texto(corpo, b.toString());
        }

        if (e.aoVivo()) {
            participar.setVisibility(View.VISIBLE);
            participar.setEnabled(!pedindo);
            participar.setText(pedindo ? R.string.sabado_participando : R.string.sabado_participar);
            participar.setOnClickListener(v -> participar());
        }
    }

    private void desenharResumo(SabadoDoApp.Resumo r, TextView estado, TextView nome, TextView sub, LinearLayout corpo) {
        estado.setText(R.string.sabado_terminado);
        nome.setText(r.nome);
        String meta = r.meta <= 0 ? "" : tela.getString(r.metaBatida ? R.string.sabado_resumo_meta_batida : R.string.sabado_resumo_meta_nao,
                numero(r.progresso), numero(r.meta));
        sub.setText(juntar(meta, tela.getString(R.string.sabado_resumo_numeros, r.participantes, r.partidas)));
        if (r.euGanhei.isEmpty()) {
            texto(corpo, tela.getString(R.string.sabado_nao_ganhou));
            return;
        }
        titulo(corpo, R.string.sabado_voce_ganhou);
        StringBuilder b = new StringBuilder();
        for (String g : r.euGanhei) {
            if (b.length() > 0) b.append('\n');
            b.append("• ").append(g);
        }
        texto(corpo, b.toString());
    }

    private void participar() {
        if (pedindo) return;
        pedindo = true;
        desenhar();
        SabadoDoApp.participar(tela, p -> {
            pedindo = false;
            if (folha.isShowing()) desenhar();
            if (tela.isFinishing()) return;
            responder(p);
        });
    }

    void responder(SabadoDoApp.Participar p) {
        switch (p.modo) {
            case SabadoDoApp.Participar.ENTRAR:
                mostrarSala(p.codigo);
                return;
            case SabadoDoApp.Participar.JA_ESTA:
                aviso(tela.getString(R.string.sabado_ja_esta));
                return;
            case SabadoDoApp.Participar.GRAVACAO:
                aviso(tela.getString(R.string.sabado_gravacao));
                return;
            case SabadoDoApp.Participar.SEM_EVENTO:
                aviso(tela.getString(R.string.sabado_sem_evento));
                return;
            case SabadoDoApp.Participar.SEM_SALA:
                aviso(juntar(tela.getString(R.string.sabado_sem_sala), maiuscula(p.texto)));
                return;
            case SabadoDoApp.Participar.SEM_CONTA:
                aviso(tela.getString(R.string.sabado_sem_conta));
                return;
            default:
                aviso(tela.getString(R.string.sabado_participar_sem_rede));
        }
    }

    private void mostrarSala(String codigo) {
        boolean jogoAberto = dev.allofus.fusioncore.hooks.GameRuntime.jogoAberto();
        new MaterialAlertDialogBuilder(tela)
                .setTitle(tela.getString(R.string.sabado_sala_titulo, codigo))
                .setMessage(R.string.sabado_sala_texto)
                .setPositiveButton(jogoAberto ? R.string.sabado_copiar : R.string.sabado_copiar_e_jogar, (d, w) -> {
                    copiar(codigo);
                    if (jogoAberto) {
                        android.widget.Toast.makeText(tela, R.string.sabado_copiado, android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    folha.dismiss();
                    destino.abrir(ABRIR_O_JOGO);
                })
                .setNegativeButton(R.string.sabado_fechar, null)
                .show();
    }

    private void copiar(String codigo) {
        ClipboardManager cm = (ClipboardManager) tela.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(tela.getString(R.string.sabado_titulo), codigo));
    }

    private void aviso(String texto) {
        new MaterialAlertDialogBuilder(tela)
                .setTitle(R.string.sabado_titulo)
                .setMessage(texto)
                .setPositiveButton(R.string.sabado_fechar, null)
                .show();
    }

    private void titulo(LinearLayout corpo, int texto) {
        TextView t = new TextView(tela);
        t.setText(texto);
        t.setTextSize(17);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setTextColor(cor(android.R.attr.textColorPrimary));
        t.setPadding(0, dp(20), 0, 0);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        corpo.addView(t);
    }

    private void texto(LinearLayout corpo, String texto) {
        TextView t = new TextView(tela);
        t.setText(texto);
        t.setTextSize(15);
        t.setTextColor(cor(android.R.attr.textColorSecondary));
        t.setPadding(0, dp(4), 0, 0);
        t.setLineSpacing(dp(2), 1f);
        corpo.addView(t);
    }

    private int cor(int atributo) {
        android.util.TypedValue v = new android.util.TypedValue();
        tela.getTheme().resolveAttribute(atributo, v, true);
        return v.resourceId != 0 ? tela.getColor(v.resourceId) : v.data;
    }

    private int dp(int v) {
        return (int) (v * tela.getResources().getDisplayMetrics().density);
    }

    private static String numero(long n) {
        return NumberFormat.getIntegerInstance(new Locale("pt", "BR")).format(n);
    }

    static String maiuscula(String s) {
        if (s == null || s.isEmpty()) return "";
        String t = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        return t.endsWith(".") ? t : t + ".";
    }

    private static String juntar(String a, String b) {
        if (a == null || a.isEmpty()) return b == null ? "" : b;
        if (b == null || b.isEmpty()) return a;
        return a + "\n" + b;
    }
}
