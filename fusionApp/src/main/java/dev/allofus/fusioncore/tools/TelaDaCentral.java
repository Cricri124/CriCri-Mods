package dev.allofus.fusioncore.tools;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import dev.allofus.fusioncore.R;

/**
 * A folha da central de notificações (06/12/2026): os avisos da conta com a bolinha de novo, um filtro por tipo, "Marcar todas
 * como lidas", o toque que leva ao lugar certo ({@link CentralDeAvisos#destino}) e quais tipos chegam (a mesma escolha do
 * /notificacoes do site). Com o modo gravação valendo, o texto particular fica escondido até a pessoa tocar nele, como no mod.
 */
public final class TelaDaCentral {
    /** Para onde o toque leva (a tela decide: o navegador para o site, a aba Conta para {@link CentralDeAvisos#NO_APP_CONTA}). */
    public interface Destino {
        void abrir(String destino);
    }

    /** O destino do cartão do Sábado CriCri: a tela abre a {@link TelaDoSabado}. */
    public static final String SABADO = "app:sabado";

    private final Activity tela;
    private final Destino destino;
    private final Runnable mudou;
    private final BottomSheetDialog folha;
    private final Set<Long> mostrados = new HashSet<>();
    private CentralDeAvisos.Leitura leitura;
    @Nullable private SabadoDoApp.Leitura sabado;
    @Nullable private String filtro;
    private boolean buscando = true;

    private TelaDaCentral(Activity tela, Destino destino, Runnable mudou) {
        this.tela = tela;
        this.destino = destino;
        this.mudou = mudou;
        folha = new BottomSheetDialog(tela);
        folha.setContentView(R.layout.sheet_central_avisos);
        folha.getBehavior().setSkipCollapsed(true);
        folha.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        folha.setOnDismissListener(d -> mudou.run());
    }

    /** Abre a central. {@code mudou}: o que foi lido mudou (a bolinha do sino). */
    public static TelaDaCentral abrir(Activity tela, Destino destino, Runnable mudou) {
        TelaDaCentral t = new TelaDaCentral(tela, destino, mudou);
        t.folha.show();
        t.desenhar();
        t.buscar();
        return t;
    }

    BottomSheetDialog folha() {
        return folha;
    }

    private void buscar() {
        buscando = true;
        desenhar();
        CentralDeAvisos.buscar(tela, l -> {
            buscando = false;
            leitura = l;
            if (folha.isShowing()) desenhar();
            mudou.run();
        });
        SabadoDoApp.buscar(tela, s -> {
            sabado = s;
            if (folha.isShowing()) desenhar();
        });
    }

    void mostrarSabado(@Nullable SabadoDoApp.Leitura s) {
        sabado = s;
        desenhar();
    }

    /** O cartão do Sábado: ao vivo, o próximo, ou o resumo do último (com o que a conta ganhou). Sem nada para mostrar, some. */
    private void desenharSabado() {
        View cartao = folha.findViewById(R.id.avisos_sabado);
        TextView titulo = folha.findViewById(R.id.avisos_sabado_titulo);
        TextView linha = folha.findViewById(R.id.avisos_sabado_linha);
        if (cartao == null || titulo == null || linha == null) return;
        SabadoDoApp.Leitura s = sabado;
        if (s == null || !s.temAlgo()) {
            cartao.setVisibility(View.GONE);
            return;
        }
        SabadoDoApp.Evento e = s.evento;
        if (e != null) {
            titulo.setText(e.nome);
            if (e.aoVivo()) {
                linha.setText(R.string.sabado_cartao_ao_vivo);
            } else {
                long falta = s.faltaPara(e.inicio);
                linha.setText(falta > 0 ? tela.getString(R.string.sabado_comeca_em, SabadoDoApp.duracao(falta)) + " · " + e.quando : e.quando);
            }
        } else {
            SabadoDoApp.Resumo r = s.resumo;
            titulo.setText(r.nome);
            linha.setText(r.euGanhei.isEmpty() ? tela.getString(R.string.sabado_cartao_resumo)
                    : tela.getString(R.string.sabado_cartao_ganhou, String.join(", ", r.euGanhei)));
        }
        cartao.setContentDescription(tela.getString(R.string.sabado_titulo) + ". " + titulo.getText() + ". " + linha.getText());
        cartao.setOnClickListener(v -> {
            folha.dismiss();
            destino.abrir(SABADO);
        });
        cartao.setVisibility(View.VISIBLE);
    }

    void mostrar(CentralDeAvisos.Leitura l) {
        buscando = false;
        leitura = l;
        desenhar();
    }

    private void desenhar() {
        TextView sub = folha.findViewById(R.id.avisos_sub);
        ChipGroup filtros = folha.findViewById(R.id.avisos_filtros);
        LinearLayout lista = folha.findViewById(R.id.avisos_lista);
        MaterialButton acao = folha.findViewById(R.id.avisos_acao);
        MaterialButton todas = folha.findViewById(R.id.avisos_todas_lidas);
        LinearLayout tipos = folha.findViewById(R.id.avisos_tipos);
        if (sub == null || filtros == null || lista == null || acao == null || todas == null || tipos == null) return;
        lista.removeAllViews();
        filtros.removeAllViews();
        tipos.removeAllViews();
        acao.setVisibility(View.GONE);
        todas.setVisibility(View.GONE);
        mostrarTipos(false);
        View celularAntes = folha.findViewById(R.id.avisos_no_celular);
        if (celularAntes != null) celularAntes.setVisibility(View.GONE);
        desenharSabado();

        CentralDeAvisos.Leitura l = leitura;
        if (l == null) {
            sub.setText(R.string.avisos_buscando);
            return;
        }
        if (l.semConta()) {
            sub.setText(R.string.avisos_sem_conta);
            acao.setText(R.string.avisos_ligar_conta);
            acao.setOnClickListener(v -> {
                folha.dismiss();
                destino.abrir(CentralDeAvisos.NO_APP_CONTA);
            });
            acao.setVisibility(View.VISIBLE);
            return;
        }
        if (!l.ok()) {
            sub.setText(buscando ? R.string.avisos_buscando : R.string.avisos_sem_rede);
            if (!buscando) {
                acao.setText(R.string.avisos_tentar_de_novo);
                acao.setOnClickListener(v -> buscar());
                acao.setVisibility(View.VISIBLE);
            }
            return;
        }

        int novos = CentralDeAvisos.naoLidas(tela, l.avisos);
        sub.setText(l.guardada ? tela.getString(R.string.avisos_guardados)
                : l.avisos.isEmpty() ? tela.getString(R.string.avisos_nenhum)
                : novos == 0 ? tela.getString(R.string.avisos_tudo_lido)
                : tela.getResources().getQuantityString(R.plurals.avisos_novos, novos, novos));
        if (novos > 0) {
            todas.setVisibility(View.VISIBLE);
            todas.setOnClickListener(v -> {
                CentralDeAvisos.marcarTodas(tela, l.avisos);
                desenhar();
                mudou.run();
            });
        }

        // the filter: All + one chip per type that has a notice now
        Map<String, String> presentes = new LinkedHashMap<>();
        for (CentralDeAvisos.Aviso a : l.avisos) if (!presentes.containsKey(a.tipo)) presentes.put(a.tipo, curto(a.rotulo));
        if (filtro != null && !presentes.containsKey(filtro)) filtro = null;
        if (presentes.size() > 1) {
            filtros.addView(chip(tela.getString(R.string.avisos_filtro_todos), null));
            for (Map.Entry<String, String> e : presentes.entrySet()) filtros.addView(chip(e.getValue(), e.getKey()));
        }

        LayoutInflater inflater = LayoutInflater.from(tela);
        for (CentralDeAvisos.Aviso a : l.avisos) {
            if (filtro != null && !filtro.equals(a.tipo)) continue;
            View item = inflater.inflate(R.layout.item_aviso, lista, false);
            boolean lida = CentralDeAvisos.lida(tela, a.n);
            boolean escondido = a.particular && l.gravando && !mostrados.contains(a.n);
            item.findViewById(R.id.aviso_novo).setVisibility(lida ? View.INVISIBLE : View.VISIBLE);
            ((TextView) item.findViewById(R.id.aviso_tipo)).setText(curto(a.rotulo));
            ((TextView) item.findViewById(R.id.aviso_texto)).setText(escondido ? tela.getString(R.string.avisos_particular_escondido) : a.texto);
            TextView hora = item.findViewById(R.id.aviso_hora);
            hora.setText(a.onde.isEmpty() ? a.hora : a.hora + " · " + a.onde);
            item.setContentDescription((lida ? "" : tela.getString(R.string.avisos_novo_leitor) + " ") + a.rotulo + ". "
                    + (escondido ? tela.getString(R.string.avisos_particular_escondido) : a.texto) + ". " + a.hora);
            item.setOnClickListener(v -> tocar(a, escondido));
            lista.addView(item);
        }

        // which types arrive (the same choice as the site's /notificacoes)
        if (!l.tipos.isEmpty() && !l.guardada) {
            mostrarTipos(true);
            for (CentralDeAvisos.Tipo t : l.tipos) tipos.addView(linhaDoTipo(t));
            MaterialSwitch celular = folha.findViewById(R.id.avisos_no_celular);
            if (celular != null) {
                celular.setOnCheckedChangeListener(null);
                celular.setChecked(CentralDeAvisos.noCelular(tela));
                celular.setOnCheckedChangeListener((b, sim) -> CentralDeAvisos.mudarNoCelular(tela, sim));
                celular.setVisibility(View.VISIBLE);
            }
        }
    }

    private void tocar(CentralDeAvisos.Aviso a, boolean escondido) {
        CentralDeAvisos.marcarLida(tela, a.n);
        mudou.run();
        if (escondido) {
            mostrados.add(a.n);
            desenhar();
            return;
        }
        folha.dismiss();
        destino.abrir(CentralDeAvisos.destino(a.tipo));
    }

    /** "amigos (pedidos, sala pública, quem chegou)" vira "amigos" no filtro e no item (a explicação fica na lista de tipos). */
    static String curto(String rotulo) {
        int i = rotulo.indexOf(" (");
        return i > 0 ? rotulo.substring(0, i) : rotulo;
    }

    private Chip chip(String texto, @Nullable String tipo) {
        Chip c = new Chip(tela);
        c.setText(texto);
        c.setCheckable(true);
        c.setChecked(tipo == null ? filtro == null : tipo.equals(filtro));
        c.setOnClickListener(v -> {
            filtro = tipo;
            desenhar();
        });
        return c;
    }

    private View linhaDoTipo(CentralDeAvisos.Tipo t) {
        MaterialSwitch s = new MaterialSwitch(tela);
        s.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        s.setMinHeight((int) (48 * tela.getResources().getDisplayMetrics().density));
        s.setText(t.sempre ? tela.getString(R.string.avisos_tipo_sempre, t.rotulo) : t.rotulo);
        s.setChecked(t.ligado || t.sempre);
        s.setEnabled(!t.sempre);
        s.setOnCheckedChangeListener((b, ligado) -> {
            if (ligado == t.ligado) return;
            b.setEnabled(false);
            CentralDeAvisos.mudarTipo(tela, t.nome, ligado, r -> {
                if (r.ok()) {
                    mostrar(r);
                    return;
                }
                Toast.makeText(tela, r.status == 429 ? R.string.avisos_muitas_mudancas : R.string.avisos_nao_mudou, Toast.LENGTH_LONG).show();
                desenhar();
            });
        });
        return s;
    }

    private void mostrarTipos(boolean sim) {
        int v = sim ? View.VISIBLE : View.GONE;
        View titulo = folha.findViewById(R.id.avisos_tipos_titulo);
        View sub = folha.findViewById(R.id.avisos_tipos_sub);
        if (titulo != null) titulo.setVisibility(v);
        if (sub != null) sub.setVisibility(v);
    }
}
