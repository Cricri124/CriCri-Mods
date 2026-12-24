package dev.allofus.fusioncore;

import android.app.Application;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.NumberFormat;
import java.util.Locale;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio.Resultado;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio.Rota;
import dev.allofus.fusioncore.tools.ContaNivelRepositorio.Estado;
import dev.allofus.fusioncore.tools.DadosNivel;
import dev.allofus.fusioncore.tools.Utilities;

/** Nível do CRICRI BR; o login Google do Among Us é independente. */
public class NivelContaActivity extends AppCompatActivity {
    private Modelo modelo;
    private final NumberFormat numeros = NumberFormat.getNumberInstance(new Locale("pt", "BR"));

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_nivel_conta);
        Utilities.applyWindowInsets(findViewById(R.id.nivel_root), 0);
        ((MaterialToolbar) findViewById(R.id.nivel_toolbar)).setNavigationOnClickListener(v -> finish());
        modelo = new ViewModelProvider(this, new ViewModelProvider.AndroidViewModelFactory(getApplication())).get(Modelo.class);
        modelo.conta.observe(this, this::mostrarConta);
        modelo.fila.observe(this, this::mostrarFila);
        findViewById(R.id.nivel_tentar).setOnClickListener(v -> modelo.carregar(Rota.CONTA));
        findViewById(R.id.nivel_fila_tentar).setOnClickListener(v -> modelo.carregar(Rota.FILA));
        findViewById(R.id.nivel_abrir_conta).setOnClickListener(v -> {
            startActivity(new Intent(this, SelectorActivity.class).putExtra(SelectorActivity.EXTRA_ABA_CONTA, true)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        });
    }

    @Override protected void onResume() {
        super.onResume();
        modelo.carregar(Rota.CONTA);
        modelo.carregar(Rota.FILA);
    }

    public static final class Modelo extends AndroidViewModel {
        final MutableLiveData<Resultado> conta = new MutableLiveData<>();
        final MutableLiveData<Resultado> fila = new MutableLiveData<>();
        boolean contaOcupada, filaOcupada;
        public Modelo(Application app) { super(app); }
        void carregar(Rota rota) {
            if (rota == Rota.CONTA ? contaOcupada : filaOcupada) return;
            if (rota == Rota.CONTA) contaOcupada = true; else filaOcupada = true;
            MutableLiveData<Resultado> destino = rota == Rota.CONTA ? conta : fila;
            destino.setValue(null);
            ContaNivelRepositorio.consultar(getApplication(), rota, r -> {
                if (rota == Rota.CONTA) contaOcupada = false; else filaOcupada = false;
                destino.setValue(r);
            });
        }
    }

    private void mostrarConta(Resultado r) {
        findViewById(R.id.nivel_carregando).setVisibility(r == null ? View.VISIBLE : View.GONE);
        findViewById(R.id.nivel_tentar).setVisibility(r == null || r.estado == Estado.SEM_CONTA ? View.GONE : View.VISIBLE);
        findViewById(R.id.nivel_abrir_conta).setVisibility(r != null && (r.estado == Estado.SEM_CONTA || r.estado == Estado.RECUSADO) && !suspensa(r)
                ? View.VISIBLE : View.GONE);
        findViewById(R.id.nivel_dados).setVisibility(View.GONE);
        set(R.id.nivel_status, r == null ? getString(R.string.nivel_carregando) : getString(suspensa(r) ? R.string.castigo_nivel : mensagem(r.estado)));
        if (r == null || r.json == null) return;
        try {
            DadosNivel d = new DadosNivel(r.json);
            if (r.estado != Estado.PRONTO) set(R.id.nivel_status, getString(mensagem(r.estado)) + "\n" + getString(R.string.nivel_dados_antigos));
            findViewById(R.id.nivel_dados).setVisibility(View.VISIBLE);
            String nome = DadosNivel.texto(d.conta, "nick");
            set(R.id.nivel_nome, nome.isEmpty() ? getString(R.string.chave_br_titulo) : nome);
            set(R.id.nivel_valor, d.nivel == null ? getString(R.string.nivel_valor_ausente) : getString(R.string.nivel_valor, fmt(d.nivel)));
            set(R.id.nivel_xp, d.xp == null ? getString(R.string.nivel_xp_ausente) : getString(R.string.nivel_xp, fmt(d.xp)));
            LinearProgressIndicator progresso = findViewById(R.id.nivel_progresso);
            progresso.setVisibility(d.temProgresso() ? View.VISIBLE : View.GONE);
            progresso.setProgressCompat(d.progresso(), false);
            String avanco = d.temProgresso() ? getString(R.string.nivel_proximo, fmt(d.xpNesteNivel()), fmt(d.tamanhoDoNivel())) : getString(R.string.nivel_limite_ausente);
            set(R.id.nivel_proximo, avanco);
            progresso.setContentDescription(avanco);

            LinearLayout ranking = limpar(R.id.nivel_ranking);
            JSONObject rank = d.conta.optJSONObject("ranking");
            if (rank != null) {
                if (rank.has("deSempre")) linha(ranking, R.string.nivel_geral, posicao(d.rankingGeral));
                if (rank.has("daSemana")) linha(ranking, R.string.nivel_mes, posicao(d.rankingDoMes));
            }
            aviso(ranking, DadosNivel.texto(rank, "faltaDeSempre"));
            aviso(ranking, DadosNivel.texto(rank, "faltaDaSemana"));
            vazio(ranking, R.string.nivel_sem_dados);

            LinearLayout stats = limpar(R.id.nivel_numeros);
            JSONObject n = d.conta.optJSONObject("numeros");
            String[] keys = {"partidas","vitorias","abates","tarefas","mortes","expulsoes","partidasDeImpostor","vitoriasDeImpostor"};
            int[] labels = {R.string.nivel_stat_partidas,R.string.nivel_stat_vitorias,R.string.nivel_stat_abates,R.string.nivel_stat_tarefas,R.string.nivel_stat_mortes,R.string.nivel_stat_expulsoes,R.string.nivel_stat_impostor,R.string.nivel_stat_vitorias_impostor};
            for (int i=0; i<keys.length; i++) linhaNumero(stats, labels[i], DadosNivel.inteiro(n, keys[i]));
            linha(stats, R.string.nivel_stat_taxa, DadosNivel.texto(n, "taxa"));
            vazio(stats, R.string.nivel_numeros_vazios);

            LinearLayout raros = limpar(R.id.nivel_raros);
            JSONObject rr = d.conta.optJSONObject("raros");
            linhaNumero(raros,R.string.nivel_raros_pontos,DadosNivel.inteiro(rr,"pontos"));
            linhaNumero(raros,R.string.nivel_raros_vezes,DadosNivel.inteiro(rr,"vezes"));
            Long pos = DadosNivel.positivo(rr,"posicao");
            if (pos != null) linha(raros,R.string.nivel_geral,posicao(pos));
            linha(raros,R.string.nivel_raros_ultimo,DadosNivel.texto(rr,"ultimo"));
            JSONArray codigos = rr == null ? null : rr.optJSONArray("codigos");
            for (int i=0; codigos != null && i<Math.min(20,codigos.length()); i++) {
                JSONObject c = codigos.optJSONObject(i); Long vezes = DadosNivel.inteiro(c,"vezes");
                String codigo = DadosNivel.texto(c,"codigo");
                if (!codigo.isEmpty() && vezes != null) aviso(raros, codigo + " · " + fmt(vezes));
            }
            vazio(raros,R.string.nivel_raros_vazios);

            LinearLayout sorteio=limpar(R.id.nivel_sorteio);
            JSONObject ss=d.conta.optJSONObject("sorteio");
            linha(sorteio,R.string.nivel_sorteio_chance,DadosNivel.texto(ss,"chance"));
            linha(sorteio,R.string.nivel_sorteio_codigos,DadosNivel.textos(ss == null ? null : ss.optJSONArray("codigos")));
            vazio(sorteio,R.string.nivel_sorteio_vazio);
            LinearLayout perfil=limpar(R.id.nivel_perfil);
            // (07/12, pedido do CriCri) a data da conta do CRICRI BR e o selo do teste fechado
            linha(perfil,R.string.nivel_criada_em,dev.allofus.fusioncore.tools.TesterFundador.criadaEm(d.conta));
            if (dev.allofus.fusioncore.tools.TesterFundador.temMarca(d.conta)) aviso(perfil,getString(R.string.nivel_tester_fundador));
            else if (dev.allofus.fusioncore.tools.TesterFundador.temPendente(d.conta)) aviso(perfil,getString(R.string.nivel_tester_pendente));
            if (r.estado == Estado.PRONTO && dev.allofus.fusioncore.tools.TesterFundador.lembrarMarcaDaConta(this, d.conta)) {
                TelaTesterFundador.mostrarSeGanhou(this);
            }
            linha(perfil,R.string.nivel_codigo_amigo,DadosNivel.texto(d.conta,"codigoDeAmigo"));
            linha(perfil,R.string.nivel_selo,DadosNivel.texto(d.conta,"selo"));
            linha(perfil,R.string.nivel_canal,DadosNivel.texto(d.conta,"canal"));
            linha(perfil,R.string.nivel_tag,DadosNivel.texto(d.conta,"tag"));
            Object publico=d.conta.opt("nomeNoRanking");
            if (publico instanceof Boolean) linha(perfil,R.string.nivel_nome_ranking,getString((Boolean)publico ? R.string.sim : R.string.nao));
            vazio(perfil,R.string.nivel_sem_dados);
        } catch (Exception e) {
            findViewById(R.id.nivel_dados).setVisibility(View.GONE);
            set(R.id.nivel_status,getString(R.string.nivel_erro));
        }
    }

    private void mostrarFila(Resultado r) {
        LinearLayout linhas = limpar(R.id.nivel_fila_dados);
        findViewById(R.id.nivel_fila_tentar).setVisibility(r == null || r.estado == Estado.SEM_CONTA ? View.GONE : View.VISIBLE);
        set(R.id.nivel_fila_status, getString(r == null ? R.string.nivel_carregando : mensagem(r.estado)));
        // Fila antiga pode induzir a entrar no horário errado: só mostramos a consulta atual.
        if (r == null || r.json == null || r.estado != Estado.PRONTO) return;
        try {
            JSONObject fila = new JSONObject(r.json).optJSONObject("fila");
            if (fila == null) { set(R.id.nivel_fila_status,getString(R.string.nivel_fila_vazia)); return; }
            String estado=DadosNivel.texto(fila,"estado");
            int label = "chamado".equals(estado) ? R.string.nivel_fila_chamado : "embarque".equals(estado) ? R.string.nivel_fila_embarque : "nasala".equals(estado) ? R.string.nivel_fila_nasala : R.string.nivel_fila_esperando;
            set(R.id.nivel_fila_status,getString(label));
            linha(linhas,R.string.nivel_fila_criador,DadosNivel.texto(fila,"nick"));
            Long pos=DadosNivel.positivo(fila,"posicao");
            if(pos!=null)linha(linhas,R.string.nivel_fila_posicao,posicao(pos));
            linhaNumero(linhas,R.string.nivel_fila_total,DadosNivel.inteiro(fila,"total"));
            Double pontos=DadosNivel.numero(fila,"pontos");
            if(pontos!=null)linha(linhas,R.string.nivel_fila_pontos,numeros.format(pontos));
            else aviso(linhas,getString(R.string.nivel_fila_pontos_ausentes));
            Double chance=DadosNivel.numero(fila,"chance");
            if(chance!=null && chance<=1)linha(linhas,R.string.nivel_fila_chance,numeros.format(chance*100)+"%");
        } catch (Exception e) { set(R.id.nivel_fila_status,getString(R.string.nivel_erro)); }
    }

    /** (24/12) Suspensa, a conta recebe a mesma recusa e continua ligada: a tela não manda ligar de novo. */
    private boolean suspensa(Resultado r) { return r.estado == Estado.RECUSADO && dev.allofus.fusioncore.tools.SuporteBr.suspensa(this); }

    private static int mensagem(Estado estado) {
        switch(estado) {
            case PRONTO:return R.string.nivel_pronto;
            case SEM_CONTA:return R.string.nivel_sem_conta;
            case SEM_INTERNET:return R.string.nivel_sem_internet;
            case RECUSADO:return R.string.nivel_recusado;
            case INDISPONIVEL:return R.string.nivel_indisponivel;
            case AGUARDE:return R.string.nivel_aguarde;
            default:return R.string.nivel_erro;
        }
    }
    private String fmt(long n) { return numeros.format(n); }
    private String posicao(Long n) { return n == null ? getString(R.string.nivel_fora_ranking) : getString(R.string.nivel_posicao,fmt(n)); }
    private void set(int id,String valor) { ((TextView)findViewById(id)).setText(valor); }
    private LinearLayout limpar(int id) { LinearLayout l=findViewById(id);l.removeAllViews();return l; }
    private void linhaNumero(LinearLayout l,int label,Long n) { if(n!=null)linha(l,label,fmt(n)); }
    private void linha(LinearLayout l,int label,String valor) { if(!valor.isEmpty())aviso(l,getString(label)+": "+valor); }
    private void vazio(LinearLayout l,int texto) { if(l.getChildCount()==0)aviso(l,getString(texto)); }
    private void aviso(LinearLayout l,String valor) {
        if(valor.isEmpty())return;
        TextView t=new TextView(this);t.setTextAppearance(R.style.CriCri_Text_Body);t.setText(valor);
        t.setPadding(0,Math.round(8*getResources().getDisplayMetrics().density),0,0);t.setTextIsSelectable(true);
        l.addView(t,new LinearLayout.LayoutParams(-1,-2));
    }
}
