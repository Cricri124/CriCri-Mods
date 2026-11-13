using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Text.Json;
using System.Text.RegularExpressions;
using TMPro;
using UnityEngine;

namespace CriCriMods.Servidor
{
    // (13/11/2026, fase 4 do "site todo dentro do jogo": "trocar o site todo já dentro do jogo, organizado, sem botão espalhado") A janela
    // CONTA CRICRI BR ganha quatro abas embaixo, no lugar dos dois botões soltos: Conta (a de antes, com Estatísticas e, no PC, Chave da
    // conta), Avisos (as notificações dos últimos 7 dias e quais chegam no chat), Suporte (os pedidos, a conversa, responder, fechar e
    // abrir um novo, com a "Resposta rápida" das dúvidas antes de enviar) e Dúvidas (as perguntas frequentes do site). O botão do menu
    // ganha uma bolinha com quantos avisos novos chegaram.
    //
    // Tudo vem de /api/mod/avisos, /api/mod/suporte e /api/mod/duvidas, com a chave (contrato em docs/CONTRATO-DO-MOD-CRICRI.md do
    // servidor), e passa pelo TextoPuro. O particular (punição, suporte, denúncia) fica escondido com o modo gravação ligado, até tocar
    // em Mostrar. A caixa de escrever é a cópia da caixa "adicionar amigo" do jogo (a mesma que a busca de amigos usa e que já funciona
    // no PC e no celular). Nada de Harmony; nada de pacote do jogo.
    internal sealed partial class ContaCricriBr
    {
        static readonly Color Azul = new Color(0.42f, 0.69f, 1f, 1f);
        static readonly Color Laranja = new Color(0.98f, 0.45f, 0.09f, 1f);
        static readonly Color Apagado = new Color(0.30f, 0.31f, 0.35f, 1f);
        static readonly Color Escuro = new Color(0.07f, 0.08f, 0.10f, 1f);
        static readonly Color LetraEscura = new Color(0.04f, 0.10f, 0.05f, 1f);
        static readonly Regex IdDoPedido = new Regex("^[A-Z0-9]{8}$", RegexOptions.CultureInvariant);
        static readonly Regex EnderecoDoSite = new Regex("^/[a-z0-9/_#?=&-]{0,60}$", RegexOptions.CultureInvariant);

        const int AbaConta = 0, AbaAvisos = 1, AbaSuporte = 2, AbaDuvidas = 3;
        static readonly string[] NomesDasAbas = { "Conta", "Avisos", "Suporte", "Dúvidas" };
        const int MaxMensagemNoJogo = 600;      // o corpo do pedido ao servidor tem teto de 4 KB

        int _abaDaJanela;
        readonly List<GameObject> _abasDaJanela = new List<GameObject>();
        GameObject _moldeDoBotao;
        TextMeshPro _moldeDoTexto;
        int _desenhadaEm = -1;
        static int _versaoDaUi;
        bool _mostrarParticular;

        static int VersaoDaTela => _versaoDosDados + _versaoDosAvisos + _versaoDoSuporte + _versaoDasDuvidas + _versaoDaUi;

        void Redesenhar()
        {
            _versaoDaUi++;
            if (_janela != null && _janela.activeSelf) DesenharJanela();
        }

        // ---------------- as abas embaixo da janela ----------------

        void MontarAbasDaJanela(Transform copia)
        {
            var jogo = copia.Find("GameStatsButton");
            var funcoes = copia.Find("RoleStatsButton");
            if (jogo == null) return;
            // o molde das áreas de toque, antes de mexer em qualquer coisa
            jogo.gameObject.SetActive(false);
            _moldeDoBotao = Instantiate(jogo.gameObject, copia);
            _moldeDoBotao.name = "CriCriBr_MoldeDoBotao";
            jogo.gameObject.SetActive(true);
            var botoes = new List<Transform> { jogo };
            if (funcoes != null) botoes.Add(funcoes);
            while (botoes.Count < 4) botoes.Add(Instantiate(jogo.gameObject, copia).transform);
            // o Destroy da janela só tira os tradutores no fim do quadro: nas cópias feitas agora eles sairiam com o texto do jogo
            foreach (var b in botoes) foreach (var tr in b.GetComponentsInChildren<TextTranslatorTMP>(true)) DestroyImmediate(tr);
            foreach (var tr in _moldeDoBotao.GetComponentsInChildren<TextTranslatorTMP>(true)) DestroyImmediate(tr);
            for (int i = 0; i < 4; i++)
            {
                int aba = i;
                var b = botoes[i];
                b.gameObject.name = "CriCriBr_AbaDaConta_" + i;
                b.gameObject.SetActive(true);
                Botao(b, NomesDasAbas[i], () => TrocarAba(aba), -2.7f + i * 1.8f);
                b.localScale = new Vector3(1.1f, 1.1f, 1f);
                _abasDaJanela.Add(b.gameObject);
            }
        }

        void TrocarAba(int aba)
        {
            _abaDaJanela = aba;
            _problema = null;
            _confirmarFechar = false;
            if (aba == AbaAvisos) PedirAvisos(false);
            else if (aba == AbaSuporte) { PedirSuporte(false); PedirDuvidas(); }
            else if (aba == AbaDuvidas) PedirDuvidas();
            Redesenhar();
        }

        void PintarAbas()
        {
            for (int i = 0; i < _abasDaJanela.Count; i++)
            {
                var t = _abasDaJanela[i] != null ? _abasDaJanela[i].GetComponentInChildren<TextMeshPro>() : null;
                if (t == null) continue;
                string nome = NomesDasAbas[i];
                if (i == AbaAvisos && NovosAvisos > 0) nome += " (" + NovosAvisos + ")";
                if (i == AbaSuporte && _avisos != null && _avisos.Respondidos > 0) nome += " (" + _avisos.Respondidos + ")";
                t.text = nome;
                t.color = i == _abaDaJanela ? Ouro : Color.white;
            }
        }

        void FecharJanela()
        {
            if (_janela != null) _janela.SetActive(false);
            _mostrarParticular = false;
            _confirmarFechar = false;
        }

        // ---------------- peças com toque ----------------

        // Uma área de toque do tamanho certo: a cópia do botão de aba da janela com o desenho apagado (o desenho é nosso).
        GameObject Toque(Transform raiz, List<GameObject> p, Vector3 pos, Vector2 tam, Action acao)
        {
            if (_moldeDoBotao == null || acao == null) return null;
            var go = Instantiate(_moldeDoBotao, raiz);
            go.name = "CriCriBr_Toque";
            go.transform.localPosition = new Vector3(pos.x, pos.y, -2.6f);
            go.transform.localScale = Vector3.one;
            foreach (var r in go.GetComponentsInChildren<Renderer>(true)) r.enabled = false;
            var col = go.GetComponent<BoxCollider2D>();
            if (col == null) col = go.AddComponent<BoxCollider2D>();
            col.size = tam;
            col.offset = Vector2.zero;
            foreach (var outro in go.GetComponents<Collider2D>()) if (outro != col) outro.enabled = false;   // o botão de aba tem um círculo também
            var pb = go.GetComponent<PassiveButton>();
            if (pb != null)
            {
                var lista = new Il2CppInterop.Runtime.InteropTypes.Arrays.Il2CppReferenceArray<Collider2D>(1);
                lista[0] = col;
                pb.Colliders = lista;
                pb.OnClick = new UnityEngine.UI.Button.ButtonClickedEvent();
                pb.OnClick.AddListener(acao);
            }
            go.SetActive(true);
            p.Add(go);
            return go;
        }

        // Um botão nosso: a caixa, o texto e a área de toque. Sem ação: só o desenho (o "SEMPRE" das notificações obrigatórias).
        void BotaoNaJanela(Transform raiz, List<GameObject> p, string texto, Vector3 pos, Vector2 tam, Color fundo, Color letra, Action acao, float letraTam = 1.4f)
        {
            Caixa(raiz, p, new Vector3(pos.x, pos.y, -1.6f), tam, fundo);
            Texto(raiz, _moldeDoTexto, p, new Vector3(pos.x, pos.y, -2.2f), texto, letraTam, letra, TextAlignmentOptions.Center, new Vector2(tam.x - 0.12f, tam.y), true);
            Toque(raiz, p, pos, tam, acao);
        }

        // Texto que quebra em linhas (o Texto de sempre só quebra com caixa alta).
        TextMeshPro Paragrafo(Transform raiz, List<GameObject> p, Vector3 pos, string texto, float tam, Color cor, TextAlignmentOptions alin, Vector2 caixa, bool forte = false)
        {
            var t = Texto(raiz, _moldeDoTexto, p, pos, texto, tam, cor, alin, caixa, forte);
            t.enableWordWrapping = true;
            return t;
        }

        static void AbrirNoSite(string endereco)
        {
            if (endereco == null || !EnderecoDoSite.IsMatch(endereco)) return;
            try { Application.OpenURL(SalaApi.Site + endereco); } catch { }
        }

        // ================= AVISOS =================

        sealed class Aviso { public long N; public string Tipo = "", Rotulo = "", Texto = "", Hora = "", Onde = ""; public bool Particular; }
        sealed class TipoDeAviso { public string Nome = "", Rotulo = ""; public bool Ligado, Sempre; }
        sealed class Avisos
        {
            public bool Gravando;
            public int Respondidos, Abertos;
            public readonly List<Aviso> Itens = new List<Aviso>();
            public readonly List<TipoDeAviso> Tipos = new List<TipoDeAviso>();
        }

        static Avisos _avisos;
        static string _etagDosAvisos;
        static bool _pedindoAvisos, _mudandoTipo;
        static float _avisosEm = -999f;
        static int _codigoDosAvisos = -1, _versaoDosAvisos;
        static string _problemaDosAvisos;
        int _paginaDosAvisos;

        static void PedirAvisos(bool forcar)
        {
            if (_pedindoAvisos || (!forcar && Time.unscaledTime - _avisosEm < 90f)) return;
            _avisosEm = Time.unscaledTime;
#if PROCURAR_DE_MENTIRA
            if (_avisos == null) _avisos = AvisosDeMentira();
            _codigoDosAvisos = 200;
            ConferirPrimeiraVez();
            _versaoDosAvisos++;
#else
            _pedindoAvisos = SalaApi.LerRota("avisos", _avisos == null ? null : _etagDosAvisos, l =>
            {
                _pedindoAvisos = false;
                _codigoDosAvisos = l.Codigo;
                if (l.Corpo != null)
                {
                    using (l.Corpo) _avisos = LerAvisos(l.Corpo.RootElement);
                    _etagDosAvisos = l.Etag;
                    ConferirPrimeiraVez();
                }
                else if (l.Codigo != 304) _avisos = null;
                _versaoDosAvisos++;
            });
            if (!_pedindoAvisos) { _codigoDosAvisos = 0; _versaoDosAvisos++; }
#endif
        }

        static Avisos LerAvisos(JsonElement r)
        {
            var a = new Avisos { Gravando = r.TryGetProperty("gravando", out var g) && g.ValueKind == JsonValueKind.True };
            if (r.TryGetProperty("avisos", out var lista) && lista.ValueKind == JsonValueKind.Array)
                foreach (var i in lista.EnumerateArray())
                {
                    if (a.Itens.Count >= 20 || i.ValueKind != JsonValueKind.Object) break;
                    a.Itens.Add(new Aviso
                    {
                        N = i.TryGetProperty("n", out var n) && n.ValueKind == JsonValueKind.Number && n.TryGetInt64(out var nn) ? nn : 0,
                        Tipo = Texto(i, "tipo", 16), Rotulo = Texto(i, "rotulo", 50), Texto = Texto(i, "texto", 240), Hora = Texto(i, "hora", 16), Onde = Texto(i, "onde", 70),
                        Particular = i.TryGetProperty("particular", out var pa) && pa.ValueKind == JsonValueKind.True,
                    });
                }
            if (r.TryGetProperty("tipos", out var tipos) && tipos.ValueKind == JsonValueKind.Array)
                foreach (var t in tipos.EnumerateArray())
                {
                    if (a.Tipos.Count >= 10 || t.ValueKind != JsonValueKind.Object) break;
                    var nome = Texto(t, "nome", 16);
                    if (nome.Length == 0) continue;
                    a.Tipos.Add(new TipoDeAviso
                    {
                        Nome = nome, Rotulo = Texto(t, "rotulo", 50),
                        Ligado = t.TryGetProperty("ligado", out var li) && li.ValueKind == JsonValueKind.True,
                        Sempre = t.TryGetProperty("sempre", out var se) && se.ValueKind == JsonValueKind.True,
                    });
                }
            if (r.TryGetProperty("suporte", out var s) && s.ValueKind == JsonValueKind.Object)
            {
                a.Respondidos = Math.Max(0, Inteiro(s, "respondidos") ?? 0);
                a.Abertos = Math.Max(0, Inteiro(s, "abertos") ?? 0);
            }
            return a;
        }

        // O último aviso que a pessoa viu fica num arquivo pequeno na pasta de dados do jogo (fora da instalação e do BepInEx): a bolinha só
        // conta os de depois. A versão de teste não grava nada e começa com dois avisos novos.
#if PROCURAR_DE_MENTIRA
        static long _avisoVisto = 1763000000003;
#else
        static long _avisoVisto = long.MinValue;
#endif
        static string ArquivoDosVistos => Path.Combine(Application.persistentDataPath, "CriCri BR", "avisos-vistos.txt");

        static long AvisoVisto
        {
            get
            {
                if (_avisoVisto != long.MinValue) return _avisoVisto;
                try { _avisoVisto = File.Exists(ArquivoDosVistos) ? long.Parse(File.ReadAllText(ArquivoDosVistos).Trim(), CultureInfo.InvariantCulture) : -1; }
                catch { _avisoVisto = -1; }
                return _avisoVisto;
            }
        }

        static void GuardarVisto(long n)
        {
            if (n <= AvisoVisto) return;
            _avisoVisto = n;
#if !PROCURAR_DE_MENTIRA
            try
            {
                Directory.CreateDirectory(Path.GetDirectoryName(ArquivoDosVistos));
                File.WriteAllText(ArquivoDosVistos, n.ToString(CultureInfo.InvariantCulture));
            }
            catch { }
#endif
        }

        // Na primeira vez (sem o arquivo), o que já existia conta como visto: a bolinha é para o que chegar depois.
        static void ConferirPrimeiraVez()
        {
            if (AvisoVisto >= 0 || _avisos == null) return;
            GuardarVisto(_avisos.Itens.Count == 0 ? 0 : _avisos.Itens.Max(x => x.N));
        }

        static int NovosAvisos => _avisos == null || AvisoVisto < 0 ? 0 : _avisos.Itens.Count(x => x.N > AvisoVisto);

        static void MudarTipo(string nome, bool ligar)
        {
            if (_mudandoTipo || _avisos == null) return;
            var t = _avisos.Tipos.Find(x => x.Nome == nome);
            if (t == null || t.Sempre) return;
            _problemaDosAvisos = null;
            t.Ligado = ligar;   // já muda na tela; volta se o servidor recusar
            _versaoDosAvisos++;
#if PROCURAR_DE_MENTIRA
            return;
#else
            _mudandoTipo = true;
            bool foi = SalaApi.MandarRota("avisos/tipo", () => JsonSerializer.Serialize(new Dictionary<string, object> { ["tipo"] = nome, ["ligado"] = ligar }), l =>
            {
                _mudandoTipo = false;
                if (l.Corpo != null) { using (l.Corpo) _avisos = LerAvisos(l.Corpo.RootElement); _etagDosAvisos = null; }
                else
                {
                    var de = _avisos?.Tipos.Find(x => x.Nome == nome);
                    if (de != null) de.Ligado = !ligar;
                    _problemaDosAvisos = l.Problema ?? SalaApi.Aviso(l.Codigo);
                }
                _versaoDosAvisos++;
            });
            if (!foi) { _mudandoTipo = false; t.Ligado = !ligar; _problemaDosAvisos = SalaApi.Aviso(SalaApi.TemChave ? 429 : 0); _versaoDosAvisos++; }
#endif
        }

        static Color CorDoTipo(string tipo) => tipo switch
        {
            "suporte" => Azul,
            "denuncia" => Laranja,
            "punicao" => Vermelho,
            "rank" or "codigo" => Ouro,
            "boost" or "amigo" => Verde,
            "recorde" => Ciano,
            "live" => Vermelho,
            _ => Cinza,
        };

        static string Primeira(string s) => string.IsNullOrEmpty(s) ? s : char.ToUpper(s[0], CultureInfo.GetCultureInfo("pt-BR")) + s.Substring(1);

        void DesenharAvisos(Transform raiz)
        {
            var p = _pecasDaJanela;
            UsarCaixas(false, false, false);
            if (!SalaApi.TemChave) { Mensagem(raiz, _moldeDoTexto, p, SemChave()); return; }
            var a = _avisos;
            if (a == null) { Mensagem(raiz, _moldeDoTexto, p, _pedindoAvisos || _codigoDosAvisos < 0 ? "Carregando seus avisos…" : SalaApi.Aviso(_codigoDosAvisos)); return; }
            if (a.Itens.Count > 0) GuardarVisto(a.Itens.Max(x => x.N));

            // Esquerda: as notificações.
            Painel(raiz, p, new Vector3(-1.75f, 0.03f, -1f), new Vector2(4.9f, 3.85f));
            Texto(raiz, _moldeDoTexto, p, new Vector3(-1.75f, 1.75f, -2f), "Notificações dos últimos 7 dias", 1.8f, Color.white, TextAlignmentOptions.Center, new Vector2(4.6f, 0.32f), true);
            bool esconder = a.Gravando && !_mostrarParticular && a.Itens.Exists(x => x.Particular);
            float topo = 1.22f;
            if (esconder)
            {
                Texto(raiz, _moldeDoTexto, p, new Vector3(-2.45f, 1.42f, -2f), "Modo gravação: o particular fica escondido.", 1.2f, Cinza, TextAlignmentOptions.Left, new Vector2(3.2f, 0.26f), false);
                BotaoNaJanela(raiz, p, "Mostrar", new Vector3(-0.05f, 1.42f, -2f), new Vector2(1.1f, 0.28f), CartaoForte, Ouro, () => { _mostrarParticular = true; Redesenhar(); }, 1.2f);
                topo = 1.0f;
            }

            if (a.Itens.Count == 0)
                Paragrafo(raiz, p, new Vector3(-1.75f, 0.3f, -2f), "Nenhuma notificação nos últimos 7 dias.\nQuando a equipe responder o seu suporte, decidir uma denúncia sua ou um amigo aceitar o seu pedido, aparece aqui.", 1.4f, Cinza, TextAlignmentOptions.Center, new Vector2(4.3f, 1.4f));
            else
            {
                const int porPagina = 4;
                int paginas = (a.Itens.Count + porPagina - 1) / porPagina;
                _paginaDosAvisos = Mathf.Clamp(_paginaDosAvisos, 0, paginas - 1);
                for (int i = 0; i < porPagina; i++)
                {
                    int k = _paginaDosAvisos * porPagina + i;
                    if (k >= a.Itens.Count) break;
                    LinhaDoAviso(raiz, p, new Vector3(-1.75f, topo - i * 0.68f, -1.2f), a.Itens[k], esconder);
                }
                if (paginas > 1) Paginas(raiz, p, -1.75f, -1.6f, _paginaDosAvisos, paginas, d => { _paginaDosAvisos += d; Redesenhar(); }, "Mais novas", "Mais antigas");
            }

            // Direita: o que chega no chat do jogo (a mesma escolha do /notificacoes).
            Painel(raiz, p, new Vector3(2.55f, 0.03f, -1f), new Vector2(3.3f, 3.85f));
            Texto(raiz, _moldeDoTexto, p, new Vector3(2.55f, 1.75f, -2f), "Chegam no chat do jogo", 1.7f, Ouro, TextAlignmentOptions.Center, new Vector2(3.1f, 0.32f), true);
            if (a.Tipos.Count == 0)
                Paragrafo(raiz, p, new Vector3(2.55f, 0.6f, -2f), "As notificações no chat estão desligadas no servidor agora.", 1.3f, Cinza, TextAlignmentOptions.Center, new Vector2(3.0f, 0.8f));
            for (int i = 0; i < a.Tipos.Count && i < 8; i++)
            {
                var t = a.Tipos[i];
                float y = 1.36f - i * 0.38f;
                Texto(raiz, _moldeDoTexto, p, new Vector3(1.95f, y, -2f), Primeira(t.Rotulo), 1.2f, Color.white, TextAlignmentOptions.Left, new Vector2(1.95f, 0.34f), false);
                string estado = t.Sempre ? "SEMPRE" : t.Ligado ? "LIGADO" : "DESLIGADO";
                Color fundo = t.Sempre ? CartaoForte : t.Ligado ? Verde : Apagado;
                string nome = t.Nome;
                bool ligar = !t.Ligado;
                BotaoNaJanela(raiz, p, estado, new Vector3(3.6f, y, -2f), new Vector2(1.05f, 0.28f), fundo, t.Ligado && !t.Sempre ? LetraEscura : (t.Sempre ? Cinza : Color.white),
                    t.Sempre ? (Action)null : () => MudarTipo(nome, ligar), 1.1f);
            }
            string pe = _problemaDosAvisos ?? "Toque para ligar ou desligar.";
            Paragrafo(raiz, p, new Vector3(2.55f, -1.62f, -2f), pe, 1.1f, _problemaDosAvisos != null ? new Color(1f, 0.45f, 0.45f) : Cinza, TextAlignmentOptions.Center, new Vector2(3.1f, 0.46f));
        }

        void LinhaDoAviso(Transform raiz, List<GameObject> p, Vector3 pos, Aviso a, bool esconder)
        {
            const float largura = 4.7f, altura = 0.62f;
            var cor = CorDoTipo(a.Tipo);
            Caixa(raiz, p, pos, new Vector2(largura, altura), CartaoForte);
            Caixa(raiz, p, new Vector3(pos.x - largura / 2f + 0.05f, pos.y, pos.z - 0.05f), new Vector2(0.07f, altura - 0.1f), cor);
            float esq = pos.x - largura / 2f + 0.15f;
            Texto(raiz, _moldeDoTexto, p, new Vector3(esq + 1.6f, pos.y + 0.19f, -2f), Primeira(a.Rotulo), 1.2f, cor, TextAlignmentOptions.Left, new Vector2(3.2f, 0.22f), true);
            Texto(raiz, _moldeDoTexto, p, new Vector3(pos.x + largura / 2f - 0.65f, pos.y + 0.19f, -2f), a.Hora, 1.1f, Cinza, TextAlignmentOptions.Right, new Vector2(1.1f, 0.22f), false);
            bool oculto = esconder && a.Particular;
            Paragrafo(raiz, p, new Vector3(pos.x + 0.05f, pos.y - 0.03f, -2f), oculto ? "Particular: toque em Mostrar para ler." : a.Texto, 1.2f, oculto ? Cinza : Color.white, TextAlignmentOptions.Left, new Vector2(largura - 0.3f, 0.26f));
            Texto(raiz, _moldeDoTexto, p, new Vector3(pos.x + 0.05f, pos.y - 0.23f, -2f), a.Onde, 0.95f, Cinza, TextAlignmentOptions.Left, new Vector2(largura - 0.3f, 0.16f), false);
        }

        // "Mais novas · 1 de 3 · Mais antigas"
        void Paginas(Transform raiz, List<GameObject> p, float x, float y, int pagina, int paginas, Action<int> mudar, string antes, string depois)
        {
            if (pagina > 0) BotaoNaJanela(raiz, p, antes, new Vector3(x - 1.55f, y, -2f), new Vector2(1.3f, 0.28f), CartaoForte, Color.white, () => mudar(-1), 1.1f);
            Texto(raiz, _moldeDoTexto, p, new Vector3(x, y, -2f), (pagina + 1) + " de " + paginas, 1.1f, Cinza, TextAlignmentOptions.Center, new Vector2(1.2f, 0.26f), false);
            if (pagina < paginas - 1) BotaoNaJanela(raiz, p, depois, new Vector3(x + 1.55f, y, -2f), new Vector2(1.3f, 0.28f), CartaoForte, Color.white, () => mudar(1), 1.1f);
        }

#if PROCURAR_DE_MENTIRA
        static Avisos AvisosDeMentira()
        {
            var a = new Avisos { Gravando = true, Respondidos = 1, Abertos = 1 };
            long n = 1763000000000;
            a.Itens.Add(new Aviso { N = n + 5, Tipo = "suporte", Rotulo = "suporte respondido", Particular = true, Texto = "A equipe respondeu o seu pedido ZK4M8Q2P: abra o Suporte para ler.", Hora = "14:52", Onde = "chega no chat quando você entrar numa sala" });
            a.Itens.Add(new Aviso { N = n + 4, Tipo = "amigo", Rotulo = "amigos (pedidos, sala pública, quem chegou)", Texto = "Bia aceitou o seu pedido de amizade.", Hora = "13:10", Onde = "chegou no chat do jogo" });
            a.Itens.Add(new Aviso { N = n + 3, Tipo = "punicao", Rotulo = "aviso ou punição da equipe", Particular = true, Texto = "Você recebeu um aviso da equipe: flood no chat. Na próxima, silêncio de 1 hora.", Hora = "12/11 21:40", Onde = "no chat chegou só o aviso (modo gravação)" });
            a.Itens.Add(new Aviso { N = n + 2, Tipo = "rank", Rotulo = "rank (subiu, top 10, semana)", Texto = "Você subiu para o 12º lugar no ranking da semana!", Hora = "12/11 19:02", Onde = "chegou no chat do jogo" });
            a.Itens.Add(new Aviso { N = n + 1, Tipo = "denuncia", Rotulo = "denúncia sua decidida", Particular = true, Texto = "A sua denúncia contra Lucas foi decidida: virou punição. Obrigado por ajudar!", Hora = "11/11 16:20", Onde = "não chegou no chat (venceu antes de você entrar)" });
            foreach (var (nome, rotulo, ligado, sempre) in new[] { ("suporte", "suporte respondido", true, false), ("denuncia", "denúncia sua decidida", true, false), ("punicao", "aviso ou punição da equipe", true, true), ("rank", "rank (subiu, top 10, semana)", false, false), ("codigo", "código raro na sua sala", false, false), ("amigo", "amigos (pedidos, sala pública, quem chegou)", true, false) })
                a.Tipos.Add(new TipoDeAviso { Nome = nome, Rotulo = rotulo, Ligado = ligado, Sempre = sempre });
            return a;
        }
#endif

        // A bolinha vermelha no botão CONTA CRICRI BR do menu: quantos avisos novos.
        GameObject _bolinha;
        TextMeshPro _numeroDaBolinha;
        int _bolinhaDesenhada = -1;

        void AtualizarBolinha()
        {
            if (_botao == null) return;
            int n = NovosAvisos;
            if (n == _bolinhaDesenhada && _bolinha != null) return;
            _bolinhaDesenhada = n;
            if (_bolinha == null)
            {
                var texto = _botao.GetComponentInChildren<TextMeshPro>(true);
                var col = _botao.GetComponent<BoxCollider2D>();
                if (texto == null) return;
                float meio = col != null ? col.size.x / 2f : 1.6f, alto = col != null ? col.size.y / 2f : 0.3f;
                _bolinha = new GameObject("CriCriBr_Bolinha");
                _bolinha.layer = _botao.layer;
                _bolinha.transform.SetParent(_botao.transform, false);
                _bolinha.transform.localPosition = new Vector3(meio - 0.06f, alto - 0.04f, -1f);
                int ordem = 0;
                foreach (var r in _botao.GetComponentsInChildren<Renderer>(true)) ordem = Math.Max(ordem, r.sortingOrder);
                var sr = _bolinha.AddComponent<SpriteRenderer>();
                sr.sprite = ProcurarCricriBr.Pilula();
                sr.drawMode = SpriteDrawMode.Sliced;
                sr.size = new Vector2(0.34f, 0.34f);
                sr.color = Vermelho;
                sr.sortingOrder = ordem + 5;
                var t = Instantiate(texto.gameObject, _bolinha.transform);
                t.name = "Numero";
                // só o texto: o do botão vem com o AspectPosition do jogo, que o põe de volta no lugar dele (o número ia para fora da bolinha)
                foreach (var mb in t.GetComponents<MonoBehaviour>())
                    if (mb != null && mb.TryCast<TextMeshPro>() == null) DestroyImmediate(mb);
                for (int i = t.transform.childCount - 1; i >= 0; i--) DestroyImmediate(t.transform.GetChild(i).gameObject);
                t.transform.localPosition = new Vector3(0f, 0f, -0.1f);
                t.transform.localScale = Vector3.one;
                _numeroDaBolinha = t.GetComponent<TextMeshPro>();
                _numeroDaBolinha.enableAutoSizing = false;
                _numeroDaBolinha.fontSize = 2.2f;
                _numeroDaBolinha.alignment = TextAlignmentOptions.Center;
                _numeroDaBolinha.margin = Vector4.zero;
                _numeroDaBolinha.rectTransform.pivot = new Vector2(0.5f, 0.5f);
                _numeroDaBolinha.rectTransform.anchorMin = new Vector2(0.5f, 0.5f);
                _numeroDaBolinha.rectTransform.anchorMax = new Vector2(0.5f, 0.5f);
                _numeroDaBolinha.rectTransform.sizeDelta = new Vector2(0.34f, 0.34f);
                t.transform.localPosition = new Vector3(0f, 0f, -0.1f);
                _numeroDaBolinha.color = Color.white;
                _numeroDaBolinha.fontStyle = FontStyles.Bold;
                var mr = t.GetComponent<MeshRenderer>();
                if (mr != null) mr.sortingOrder = ordem + 6;
            }
            _bolinha.SetActive(n > 0);
            if (_numeroDaBolinha != null) _numeroDaBolinha.text = n > 9 ? "9+" : n.ToString(CultureInfo.InvariantCulture);
        }

        // ================= SUPORTE =================

        sealed class PedidoDoSuporte { public string Id = "", Assunto = "", Categoria = "", Rotulo = "", Estado = "", Hora = ""; public int Mensagens; }
        sealed class Escolha { public string Id = "", Rotulo = ""; }
        sealed class Suporte
        {
            public bool Gravando, PodeAbrir = true;
            public int MaxAbertos = 3;
            public readonly List<PedidoDoSuporte> Pedidos = new List<PedidoDoSuporte>();
            public readonly List<Escolha> Categorias = new List<Escolha>();
            public readonly List<Escolha> Contestaveis = new List<Escolha>();
        }
        sealed class MensagemDoSuporte { public bool Equipe; public string Texto = "", Hora = ""; }
        sealed class Conversa
        {
            public string Id = "", Assunto = "", Rotulo = "", Estado = "", Hora = "", Contesta = "";
            public int Total;
            public readonly List<MensagemDoSuporte> Mensagens = new List<MensagemDoSuporte>();
        }

        static Suporte _suporte;
        static string _etagDoSuporte;
        static bool _pedindoSuporte;
        static float _suporteEm = -999f;
        static int _codigoDoSuporte = -1, _versaoDoSuporte;
        static Conversa _conversa;
        static string _etagDaConversa;
        static bool _pedindoConversa;
        static int _codigoDaConversa = -1;

        string _vista = "lista";            // lista | pedido | novo
        string _pedidoAberto, _categoria, _problema, _recado, _sugestao;
        int _paginaDosPedidos, _voltaDaConversa, _contestaIndice;
        bool _enviando, _confirmarFechar;
        readonly List<string> _descartadas = new List<string>();

        static void PedirSuporte(bool forcar)
        {
            if (_pedindoSuporte || (!forcar && Time.unscaledTime - _suporteEm < 30f)) return;
            _suporteEm = Time.unscaledTime;
#if PROCURAR_DE_MENTIRA
            if (_suporte == null) _suporte = SuporteDeMentira();
            _codigoDoSuporte = 200;
            _versaoDoSuporte++;
#else
            _pedindoSuporte = SalaApi.LerRota("suporte", _suporte == null ? null : _etagDoSuporte, l =>
            {
                _pedindoSuporte = false;
                _codigoDoSuporte = l.Codigo;
                if (l.Corpo != null) { using (l.Corpo) _suporte = LerSuporte(l.Corpo.RootElement); _etagDoSuporte = l.Etag; }
                else if (l.Codigo != 304) _suporte = null;
                _versaoDoSuporte++;
            });
            if (!_pedindoSuporte) { _codigoDoSuporte = 0; _versaoDoSuporte++; }
#endif
        }

        static void PedirConversa(string id)
        {
            if (_pedindoConversa || id == null || !IdDoPedido.IsMatch(id)) return;
#if PROCURAR_DE_MENTIRA
            _conversa = ConversaDeMentira(id);
            _codigoDaConversa = 200;
            _versaoDoSuporte++;
#else
            string etag = _conversa != null && _conversa.Id == id ? _etagDaConversa : null;
            _pedindoConversa = SalaApi.LerRota("suporte/" + id, etag, l =>
            {
                _pedindoConversa = false;
                _codigoDaConversa = l.Codigo;
                if (l.Corpo != null) { using (l.Corpo) _conversa = LerConversa(l.Corpo.RootElement); _etagDaConversa = l.Etag; }
                else if (l.Codigo != 304) _conversa = null;
                _versaoDoSuporte++;
            });
            if (!_pedindoConversa) { _codigoDaConversa = 0; _versaoDoSuporte++; }
#endif
        }

        static Suporte LerSuporte(JsonElement r)
        {
            var s = new Suporte
            {
                Gravando = r.TryGetProperty("gravando", out var g) && g.ValueKind == JsonValueKind.True,
                PodeAbrir = !(r.TryGetProperty("podeAbrir", out var pa) && pa.ValueKind == JsonValueKind.False),
            };
            if (r.TryGetProperty("limites", out var li) && li.ValueKind == JsonValueKind.Object) s.MaxAbertos = Math.Max(1, Inteiro(li, "abertos") ?? 3);
            if (r.TryGetProperty("pedidos", out var ps) && ps.ValueKind == JsonValueKind.Array)
                foreach (var i in ps.EnumerateArray())
                {
                    if (s.Pedidos.Count >= 10 || i.ValueKind != JsonValueKind.Object) break;
                    var id = Texto(i, "id", 8).ToUpperInvariant();
                    if (!IdDoPedido.IsMatch(id)) continue;
                    s.Pedidos.Add(new PedidoDoSuporte
                    {
                        Id = id, Assunto = Texto(i, "assunto", 80), Categoria = Texto(i, "categoria", 16), Rotulo = Texto(i, "rotulo", 60),
                        Estado = Texto(i, "estado", 12), Hora = Texto(i, "hora", 16), Mensagens = Math.Max(0, Inteiro(i, "mensagens") ?? 0),
                    });
                }
            LerEscolhas(r, "categorias", s.Categorias, 8, 60);
            LerEscolhas(r, "contestaveis", s.Contestaveis, 21, 140);
            return s;
        }

        static void LerEscolhas(JsonElement r, string nome, List<Escolha> lista, int max, int tamanho)
        {
            if (!r.TryGetProperty(nome, out var a) || a.ValueKind != JsonValueKind.Array) return;
            foreach (var i in a.EnumerateArray())
            {
                if (lista.Count >= max || i.ValueKind != JsonValueKind.Object) break;
                var id = Texto(i, "id", 60);
                if (id.Length > 0) lista.Add(new Escolha { Id = id, Rotulo = Texto(i, "rotulo", tamanho) });
            }
        }

        static Conversa LerConversa(JsonElement r)
        {
            var c = new Conversa
            {
                Id = Texto(r, "id", 8).ToUpperInvariant(), Assunto = Texto(r, "assunto", 80), Rotulo = Texto(r, "rotulo", 60), Estado = Texto(r, "estado", 12),
                Hora = Texto(r, "hora", 16), Contesta = Texto(r, "contesta", 140), Total = Math.Max(0, Inteiro(r, "total") ?? 0),
            };
            if (r.TryGetProperty("mensagens", out var ms) && ms.ValueKind == JsonValueKind.Array)
                foreach (var m in ms.EnumerateArray())
                {
                    if (c.Mensagens.Count >= 30 || m.ValueKind != JsonValueKind.Object) break;
                    c.Mensagens.Add(new MensagemDoSuporte
                    {
                        Equipe = m.TryGetProperty("equipe", out var e) && e.ValueKind == JsonValueKind.True,
                        Texto = m.TryGetProperty("texto", out var t) && t.ValueKind == JsonValueKind.String ? TextoPuro.ComLinhas(t.GetString(), 2000) : "",
                        Hora = Texto(m, "hora", 16),
                    });
                }
            return c;
        }

        // Os nomes curtos dos assuntos nos botões (o nome inteiro do site aparece embaixo, no escolhido).
        static string Curto(Escolha c) => c.Id switch
        {
            "punicao" => "Apelo",
            "criador" => "Ser criador",
            "problema" => "Problema",
            "denuncia" => "Denunciar",
            "conta" => "Minha conta",
            "outro" => "Outro",
            _ => c.Rotulo.Length > 14 ? c.Rotulo.Substring(0, 14) : c.Rotulo,
        };

        void DesenharSuporte(Transform raiz)
        {
            var p = _pecasDaJanela;
            if (!SalaApi.TemChave) { UsarCaixas(false, false, false); Mensagem(raiz, _moldeDoTexto, p, SemChave()); return; }
            var s = _suporte;
            if (s == null)
            {
                UsarCaixas(false, false, false);
                Mensagem(raiz, _moldeDoTexto, p, _pedindoSuporte || _codigoDoSuporte < 0 ? "Carregando o seu suporte…" : SalaApi.Aviso(_codigoDoSuporte));
                return;
            }

            if (s.Gravando && !_mostrarParticular)
            {
                UsarCaixas(false, false, false);
                Texto(raiz, _moldeDoTexto, p, new Vector3(0f, 0.75f, -2f), "Modo gravação ligado", 2.6f, Ouro, TextAlignmentOptions.Center, new Vector2(6f, 0.45f), true);
                Paragrafo(raiz, p, new Vector3(0f, 0.15f, -2f), "O suporte é particular: fica escondido para não aparecer na live ou no vídeo.", 1.6f, Cinza, TextAlignmentOptions.Center, new Vector2(6.4f, 0.6f));
                BotaoNaJanela(raiz, p, "Mostrar mesmo assim", new Vector3(0f, -0.6f, -2f), new Vector2(2.6f, 0.42f), CartaoForte, Ouro, () => { _mostrarParticular = true; Redesenhar(); }, 1.5f);
                return;
            }

            if (_vista == "novo") DesenharNovo(raiz, s);
            else if (_vista == "pedido") DesenharConversa(raiz);
            else DesenharLista(raiz, s);
        }

        void DesenharLista(Transform raiz, Suporte s)
        {
            var p = _pecasDaJanela;
            UsarCaixas(false, false, false);
            Texto(raiz, _moldeDoTexto, p, new Vector3(-1.6f, 1.78f, -2f), "Seus pedidos de suporte", 2.1f, Color.white, TextAlignmentOptions.Left, new Vector2(5f, 0.36f), true);
            if (s.PodeAbrir) BotaoNaJanela(raiz, p, "Novo pedido", new Vector3(3.3f, 1.78f, -2f), new Vector2(1.7f, 0.38f), Verde, LetraEscura, AbrirNovo, 1.5f);
            else BotaoNaJanela(raiz, p, "Novo pedido", new Vector3(3.3f, 1.78f, -2f), new Vector2(1.7f, 0.38f), Apagado, Cinza,
                () => { _problema = "Você já tem " + s.MaxAbertos + " pedidos abertos. Espere a resposta ou feche um deles."; Redesenhar(); }, 1.5f);
            Recados(raiz, p, 1.4f);

            if (s.Pedidos.Count == 0)
            {
                Paragrafo(raiz, p, new Vector3(0f, 0.35f, -2f), "Nenhum pedido ainda.\nAntes de abrir, veja se a resposta já está em Dúvidas.", 1.6f, Cinza, TextAlignmentOptions.Center, new Vector2(6.4f, 0.9f));
                BotaoNaJanela(raiz, p, "Ver Dúvidas", new Vector3(0f, -0.6f, -2f), new Vector2(2f, 0.4f), CartaoForte, Color.white, () => TrocarAba(AbaDuvidas), 1.5f);
                return;
            }

            const int porPagina = 5;
            int paginas = (s.Pedidos.Count + porPagina - 1) / porPagina;
            _paginaDosPedidos = Mathf.Clamp(_paginaDosPedidos, 0, paginas - 1);
            for (int i = 0; i < porPagina; i++)
            {
                int k = _paginaDosPedidos * porPagina + i;
                if (k >= s.Pedidos.Count) break;
                LinhaDoPedido(raiz, p, new Vector3(0f, 1.0f - i * 0.56f, -1.2f), s.Pedidos[k]);
            }
            if (paginas > 1) Paginas(raiz, p, 0f, -1.68f, _paginaDosPedidos, paginas, d => { _paginaDosPedidos += d; Redesenhar(); }, "Mais novos", "Mais antigos");
            else Texto(raiz, _moldeDoTexto, p, new Vector3(0f, -1.68f, -2f), "A resposta da equipe aparece aqui e chega no chat do jogo.", 1.15f, Cinza, TextAlignmentOptions.Center, new Vector2(7.6f, 0.26f), false);
        }

        static (string, Color, Color) Estado(string estado) => estado switch
        {
            "respondido" => ("RESPONDIDO", Verde, LetraEscura),
            "aberto" => ("COM A EQUIPE", Azul, Escuro),
            _ => ("FECHADO", Apagado, Cinza),
        };

        void LinhaDoPedido(Transform raiz, List<GameObject> p, Vector3 pos, PedidoDoSuporte x)
        {
            const float largura = 8.2f, altura = 0.5f;
            Caixa(raiz, p, pos, new Vector2(largura, altura), x.Estado == "respondido" ? new Color(0.30f, 0.82f, 0.45f, 0.16f) : CartaoForte);
            var (nome, fundo, letra) = Estado(x.Estado);
            Etiqueta(raiz, _moldeDoTexto, p, new Vector3(-3.38f, pos.y, -1.5f), new Vector2(1.3f, 0.28f), nome, fundo, letra);
            Texto(raiz, _moldeDoTexto, p, new Vector3(-0.35f, pos.y + 0.1f, -2f), x.Assunto, 1.45f, Color.white, TextAlignmentOptions.Left, new Vector2(4.4f, 0.24f), true);
            Texto(raiz, _moldeDoTexto, p, new Vector3(-0.35f, pos.y - 0.13f, -2f), x.Rotulo + " · " + x.Hora + " · " + x.Mensagens + (x.Mensagens == 1 ? " mensagem" : " mensagens"), 1.05f, Cinza, TextAlignmentOptions.Left, new Vector2(4.4f, 0.2f), false);
            Texto(raiz, _moldeDoTexto, p, new Vector3(3.3f, pos.y, -2f), "#" + x.Id + "  Abrir", 1.15f, Ciano, TextAlignmentOptions.Right, new Vector2(1.5f, 0.24f), true);
            string id = x.Id;
            Toque(raiz, p, pos, new Vector2(largura, altura), () => AbrirPedido(id));
        }

        void Recados(Transform raiz, List<GameObject> p, float y, float x = 0f, float largura = 7.8f)
        {
            if (_problema != null) Paragrafo(raiz, p, new Vector3(x, y, -2f), _problema, 1.25f, new Color(1f, 0.45f, 0.45f), TextAlignmentOptions.Center, new Vector2(largura, 0.28f));
            else if (_recado != null) Paragrafo(raiz, p, new Vector3(x, y, -2f), _recado, 1.25f, Verde, TextAlignmentOptions.Center, new Vector2(largura, 0.28f));
        }

        void AbrirPedido(string id)
        {
            _vista = "pedido";
            _problema = null; _recado = null; _confirmarFechar = false;
            if (_conversa == null || _conversa.Id != id) { _conversa = null; _voltaDaConversa = 0; }
            _pedidoAberto = id;
            PedirConversa(id);
            Redesenhar();
        }

        void VoltarALista()
        {
            _vista = "lista";
            _problema = null; _confirmarFechar = false; _sugestao = null;
            PedirSuporte(true);
            Redesenhar();
        }

        void AbrirNovo()
        {
            _vista = "novo";
            _problema = null; _recado = null; _sugestao = null; _descartadas.Clear();
            PedirDuvidas();
            Redesenhar();
        }

        // ---- a conversa ----

        void DesenharConversa(Transform raiz)
        {
            var p = _pecasDaJanela;
            BotaoNaJanela(raiz, p, "Voltar", new Vector3(-3.55f, 1.8f, -2f), new Vector2(1.1f, 0.34f), CartaoForte, Color.white, VoltarALista, 1.3f);
            var c = _conversa;
            if (c == null || c.Id != _pedidoAberto)
            {
                UsarCaixas(false, false, false);
                Mensagem(raiz, _moldeDoTexto, p, _pedindoConversa || _codigoDaConversa < 0 ? "Carregando a conversa…" : SalaApi.Aviso(_codigoDaConversa));
                return;
            }

            bool fechado = c.Estado == "fechado";
            Texto(raiz, _moldeDoTexto, p, new Vector3(-0.55f, 1.85f, -2f), c.Assunto, 1.8f, Color.white, TextAlignmentOptions.Left, new Vector2(4.6f, 0.3f), true);
            Texto(raiz, _moldeDoTexto, p, new Vector3(-0.55f, 1.6f, -2f), c.Rotulo + " · #" + c.Id + (c.Contesta.Length > 0 ? " · contesta: " + c.Contesta : ""), 1.05f, Cinza, TextAlignmentOptions.Left, new Vector2(4.6f, 0.2f), false);
            var (nome, fundo, letra) = Estado(c.Estado);
            Etiqueta(raiz, _moldeDoTexto, p, new Vector3(2.4f, 1.8f, -1.5f), new Vector2(1.3f, 0.28f), nome, fundo, letra);
            if (!fechado)
                BotaoNaJanela(raiz, p, _confirmarFechar ? "Confirmar?" : "Fechar pedido", new Vector3(3.6f, 1.8f, -2f), new Vector2(1.05f, 0.3f), _confirmarFechar ? Vermelho : Apagado, Color.white,
                    () => { if (_confirmarFechar) MexerNoPedido("fechar", null); else { _confirmarFechar = true; Redesenhar(); } }, 1.05f);

            // As mensagens, de baixo (a mais nova) para cima, até encher; "Mais antigas" anda uma de cada vez.
            const float topo = 1.33f, fundoDaArea = -0.86f;
            float alturaLivre = topo - fundoDaArea;
            int fim = c.Mensagens.Count - _voltaDaConversa;
            var cabem = new List<int>();
            float usada = 0f;
            for (int i = fim - 1; i >= 0; i--)
            {
                float h = AlturaDaMensagem(c.Mensagens[i].Texto);
                if (cabem.Count > 0 && usada + h > alturaLivre) break;
                cabem.Insert(0, i);
                usada += h + 0.06f;
            }
            float y = topo;
            foreach (var i in cabem)
            {
                float h = Math.Min(AlturaDaMensagem(c.Mensagens[i].Texto), alturaLivre);
                Bolha(raiz, p, y - h / 2f, h, c.Mensagens[i]);
                y -= h + 0.06f;
            }
            bool temAntigas = cabem.Count > 0 && cabem[0] > 0;
            if (temAntigas) BotaoNaJanela(raiz, p, "Mais antigas", new Vector3(3.55f, 1.52f, -2.4f), new Vector2(1.1f, 0.24f), Apagado, Color.white, () => { _voltaDaConversa++; Redesenhar(); }, 1f);
            if (_voltaDaConversa > 0) BotaoNaJanela(raiz, p, "Mais novas", new Vector3(-3.55f, -1.0f, -2.4f), new Vector2(1.1f, 0.24f), Apagado, Color.white, () => { _voltaDaConversa = Math.Max(0, _voltaDaConversa - 1); Redesenhar(); }, 1f);
            if (!temAntigas && c.Total > c.Mensagens.Count)
                Texto(raiz, _moldeDoTexto, p, new Vector3(2.9f, 1.52f, -2f), "As mais antigas estão no site.", 1f, Cinza, TextAlignmentOptions.Center, new Vector2(5f, 0.2f), false);

            if (fechado)
            {
                UsarCaixas(false, false, false);
                Paragrafo(raiz, p, new Vector3(-1.2f, -1.38f, -2f), "Pedido fechado. Precisa de mais alguma coisa? Abra um novo.", 1.3f, Cinza, TextAlignmentOptions.Center, new Vector2(5.4f, 0.4f));
                if (_suporte == null || _suporte.PodeAbrir) BotaoNaJanela(raiz, p, "Novo pedido", new Vector3(3.1f, -1.38f, -2f), new Vector2(1.7f, 0.4f), Verde, LetraEscura, AbrirNovo, 1.4f);
                Recados(raiz, p, -1.0f, 0.4f, 5.5f);
                return;
            }

            UsarCaixas(false, false, true);
            BotaoNaJanela(raiz, p, _enviando ? "Enviando…" : "Enviar", new Vector3(3.45f, -1.38f, -2f), new Vector2(1.3f, 0.46f), _enviando ? Apagado : Verde, _enviando ? Cinza : LetraEscura, _enviando ? (Action)null : EnviarResposta, 1.5f);
            Recados(raiz, p, -1.0f, 0.4f, 5.5f);
        }

        // Quantas linhas uma mensagem ocupa na bolha (cerca de 86 letras por linha na largura da bolha), contando os parágrafos.
        static float AlturaDaMensagem(string texto)
        {
            int linhas = 0;
            foreach (var parte in (texto ?? "").Split('\n')) linhas += Math.Max(1, (int)Math.Ceiling(parte.Length / 86f));
            return 0.26f + Math.Min(linhas, 12) * 0.185f;
        }

        void Bolha(Transform raiz, List<GameObject> p, float y, float h, MensagemDoSuporte m)
        {
            const float largura = 6.4f;
            float x = m.Equipe ? -4.15f + largura / 2f : 4.15f - largura / 2f;
            Caixa(raiz, p, new Vector3(x, y, -1.2f), new Vector2(largura, h), m.Equipe ? CartaoForte : new Color(0.30f, 0.82f, 0.45f, 0.18f));
            if (m.Equipe) Caixa(raiz, p, new Vector3(x - largura / 2f + 0.05f, y, -1.25f), new Vector2(0.07f, h - 0.08f), Azul);
            Texto(raiz, _moldeDoTexto, p, new Vector3(x, y + h / 2f - 0.13f, -2f), (m.Equipe ? "Equipe CRICRI BR" : "Você") + " · " + m.Hora, 1.05f, m.Equipe ? Azul : Verde, TextAlignmentOptions.Left, new Vector2(largura - 0.3f, 0.18f), true);
            Paragrafo(raiz, p, new Vector3(x, y - 0.1f, -2f), m.Texto, 1.25f, Color.white, TextAlignmentOptions.TopLeft, new Vector2(largura - 0.3f, h - 0.3f));
        }

        void EnviarResposta()
        {
            if (_enviando || _caixaResposta == null) return;
            string texto = (_caixaResposta.Caixa.text ?? "").Trim();
            _problema = null; _recado = null;
            if (texto.Length < 2) { _problema = "Escreva a sua resposta na caixa."; Redesenhar(); return; }
            MexerNoPedido("responder", texto);
        }

        void MexerNoPedido(string acao, string texto)
        {
            var id = _pedidoAberto;
            if (_enviando || id == null || !IdDoPedido.IsMatch(id)) return;
            _problema = null; _recado = null; _confirmarFechar = false;
#if PROCURAR_DE_MENTIRA
            if (_conversa != null)
            {
                if (acao == "fechar") _conversa.Estado = "fechado";
                else { _conversa.Mensagens.Add(new MensagemDoSuporte { Equipe = false, Texto = texto, Hora = DateTime.Now.ToString("HH:mm", CultureInfo.InvariantCulture) }); _conversa.Total++; _conversa.Estado = "aberto"; _caixaResposta?.Caixa.SetText("", ""); }
            }
            _recado = acao == "fechar" ? "Pedido fechado." : "Mensagem enviada.";
            _versaoDoSuporte++;
#else
            _enviando = true;
            Redesenhar();
            bool foi = SalaApi.MandarRota("suporte/" + id + "/" + acao, () => texto == null ? "{}" : JsonSerializer.Serialize(new Dictionary<string, string> { ["texto"] = texto }), l =>
            {
                _enviando = false;
                if (l.Corpo != null)
                {
                    using (l.Corpo) _conversa = LerConversa(l.Corpo.RootElement);
                    _etagDaConversa = null;
                    _voltaDaConversa = 0;
                    if (acao == "responder") _caixaResposta?.Caixa.SetText("", "");
                    _recado = acao == "fechar" ? "Pedido fechado." : "Mensagem enviada. A resposta da equipe aparece aqui.";
                    PedirSuporte(true);
                }
                else _problema = l.Problema ?? SalaApi.Aviso(l.Codigo);
                _versaoDoSuporte++;
            });
            if (!foi) { _enviando = false; _problema = SalaApi.Aviso(SalaApi.TemChave ? 429 : 0); _versaoDoSuporte++; }
#endif
        }

        // ---- o pedido novo ----

        void DesenharNovo(Transform raiz, Suporte s)
        {
            var p = _pecasDaJanela;
            BotaoNaJanela(raiz, p, "Voltar", new Vector3(-3.55f, 1.8f, -2f), new Vector2(1.1f, 0.34f), CartaoForte, Color.white, VoltarALista, 1.3f);
            Texto(raiz, _moldeDoTexto, p, new Vector3(0.4f, 1.8f, -2f), "Novo pedido de suporte", 2.1f, Color.white, TextAlignmentOptions.Center, new Vector2(5f, 0.36f), true);

            if (_sugestao != null && AcharDuvida(_sugestao) is Duvida d)
            {
                UsarCaixas(false, false, false);
                RespostaRapida(raiz, d);
                return;
            }

            // Os assuntos do formulário do site, em botões.
            var cats = s.Categorias;
            float largura = 1.28f, passo = 1.36f, inicio = -(cats.Count - 1) * passo / 2f;
            for (int i = 0; i < cats.Count; i++)
            {
                var c = cats[i];
                bool esta = c.Id == _categoria;
                string id = c.Id;
                BotaoNaJanela(raiz, p, Curto(c), new Vector3(inicio + i * passo, 1.36f, -2f), new Vector2(largura, 0.34f), esta ? Ouro : CartaoForte, esta ? Escuro : Color.white,
                    () => { _categoria = id; _contestaIndice = 0; _problema = null; Redesenhar(); }, 1.25f);
            }
            var escolhida = cats.Find(x => x.Id == _categoria);
            float yLinha = 1.0f;
            if (escolhida == null)
                Texto(raiz, _moldeDoTexto, p, new Vector3(0f, yLinha, -2f), "Escolha o assunto do pedido.", 1.25f, Cinza, TextAlignmentOptions.Center, new Vector2(7.8f, 0.24f), false);
            else if (escolhida.Id == "punicao" && s.Contestaveis.Count > 0)
            {
                _contestaIndice = Mathf.Clamp(_contestaIndice, 0, s.Contestaveis.Count - 1);
                var ct = s.Contestaveis[_contestaIndice];
                Texto(raiz, _moldeDoTexto, p, new Vector3(0f, yLinha, -2f), "Contesto: " + ct.Rotulo, 1.15f, Ouro, TextAlignmentOptions.Center, new Vector2(6.3f, 0.26f), true);
                if (s.Contestaveis.Count > 1)
                {
                    BotaoNaJanela(raiz, p, "<", new Vector3(-3.75f, yLinha, -2f), new Vector2(0.5f, 0.28f), CartaoForte, Color.white, () => { _contestaIndice = (_contestaIndice + s.Contestaveis.Count - 1) % s.Contestaveis.Count; Redesenhar(); }, 1.3f);
                    BotaoNaJanela(raiz, p, ">", new Vector3(3.75f, yLinha, -2f), new Vector2(0.5f, 0.28f), CartaoForte, Color.white, () => { _contestaIndice = (_contestaIndice + 1) % s.Contestaveis.Count; Redesenhar(); }, 1.3f);
                }
            }
            else
                Texto(raiz, _moldeDoTexto, p, new Vector3(0f, yLinha, -2f), escolhida.Rotulo, 1.25f, Cinza, TextAlignmentOptions.Center, new Vector2(7.8f, 0.24f), false);

            if (_semCaixas)
            {
                UsarCaixas(false, false, false);
                Paragrafo(raiz, p, new Vector3(0f, 0f, -2f), "Não deu para abrir a caixa de escrever neste aparelho. Abra o pedido pelo site: cricribr.com.br/suporte", 1.5f, Cinza, TextAlignmentOptions.Center, new Vector2(6.6f, 0.8f));
                BotaoNaJanela(raiz, p, "Abrir o site", new Vector3(0f, -1.0f, -2f), new Vector2(2f, 0.4f), CartaoForte, Color.white, () => AbrirNoSite("/suporte"), 1.4f);
                return;
            }

            UsarCaixas(true, true, false);
            Texto(raiz, _moldeDoTexto, p, new Vector3(-3.65f, 0.6f, -2f), "Título", 1.3f, Cinza, TextAlignmentOptions.Left, new Vector2(1f, 0.24f), true);
            Texto(raiz, _moldeDoTexto, p, new Vector3(-3.65f, 0.2f, -2f), "Mensagem", 1.3f, Cinza, TextAlignmentOptions.Left, new Vector2(1f, 0.24f), true);
            Recados(raiz, p, -0.98f);
            BotaoNaJanela(raiz, p, "Ver Dúvidas", new Vector3(-2.9f, -1.42f, -2f), new Vector2(1.9f, 0.42f), CartaoForte, Color.white, () => TrocarAba(AbaDuvidas), 1.35f);
            BotaoNaJanela(raiz, p, _enviando ? "Enviando…" : "Enviar pedido", new Vector3(2.9f, -1.42f, -2f), new Vector2(2.2f, 0.46f), _enviando ? Apagado : Verde, _enviando ? Cinza : LetraEscura,
                _enviando ? (Action)null : () => EnviarNovo(false), 1.5f);
            Texto(raiz, _moldeDoTexto, p, new Vector3(0f, -1.76f, -2f), "Até " + s.MaxAbertos + " pedidos abertos · a resposta aparece aqui e chega no chat do jogo", 1.05f, Cinza, TextAlignmentOptions.Center, new Vector2(7.8f, 0.2f), false);
        }

        void RespostaRapida(Transform raiz, Duvida d)
        {
            var p = _pecasDaJanela;
            Painel(raiz, p, new Vector3(0f, -0.05f, -1f), new Vector2(8f, 3.1f));
            Etiqueta(raiz, _moldeDoTexto, p, new Vector3(-3.0f, 1.25f, -1.5f), new Vector2(1.7f, 0.3f), "RESPOSTA RÁPIDA", Ciano, Escuro);
            Paragrafo(raiz, p, new Vector3(0.6f, 1.25f, -2f), d.Pergunta, 1.55f, Color.white, TextAlignmentOptions.Left, new Vector2(5.4f, 0.46f), true);
            float y = 0.82f;
            foreach (var frase in d.Resposta)
            {
                if (y < -0.7f) break;
                float h = 0.12f + Math.Max(1, (int)Math.Ceiling(frase.Length / 95f)) * 0.25f;
                Paragrafo(raiz, p, new Vector3(0f, y - h / 2f + 0.12f, -2f), "· " + frase, 1.45f, new Color(0.85f, 0.87f, 0.9f), TextAlignmentOptions.TopLeft, new Vector2(7.5f, h));
                y -= h + 0.02f;
            }
            Texto(raiz, _moldeDoTexto, p, new Vector3(-1.2f, -1.42f, -2f), "Isso resolveu?", 1.6f, Color.white, TextAlignmentOptions.Right, new Vector2(2.4f, 0.3f), true);
            BotaoNaJanela(raiz, p, "Sim, resolveu", new Vector3(0.9f, -1.42f, -2f), new Vector2(1.8f, 0.42f), Verde, LetraEscura, () =>
            {
                _sugestao = null;
                _caixaAssunto?.Caixa.SetText("", "");
                _caixaMensagem?.Caixa.SetText("", "");
                _vista = "lista";
                _recado = "Que bom! Nada foi enviado.";
                Redesenhar();
            }, 1.35f);
            BotaoNaJanela(raiz, p, "Não, enviar", new Vector3(2.95f, -1.42f, -2f), new Vector2(1.8f, 0.42f), Apagado, Color.white, () => { _descartadas.Add(d.Id); _sugestao = null; EnviarNovo(true); }, 1.35f);
        }

        void EnviarNovo(bool semSugestao)
        {
            if (_enviando || _suporte == null) return;
            string assunto = (_caixaAssunto?.Caixa.text ?? "").Trim(), texto = (_caixaMensagem?.Caixa.text ?? "").Trim();
            _problema = null; _recado = null;
            if (_categoria == null) { _problema = "Escolha o assunto do pedido."; Redesenhar(); return; }
            if (assunto.Length < 3) { _problema = "Escreva um título para o pedido."; Redesenhar(); return; }
            if (texto.Length < 10) { _problema = "Conte um pouco mais (pelo menos 10 letras)."; Redesenhar(); return; }
            string categoria = _categoria;
            string contesta = categoria == "punicao" && _suporte.Contestaveis.Count > 0 ? _suporte.Contestaveis[Mathf.Clamp(_contestaIndice, 0, _suporte.Contestaveis.Count - 1)].Id : null;
#if PROCURAR_DE_MENTIRA
            if (!semSugestao && _duvidas != null && _duvidas.Count > 0 && !_descartadas.Contains(_duvidas[0].Id)) { _sugestao = _duvidas[0].Id; Redesenhar(); return; }
            var novo = new Conversa { Id = "NOVO" + (1000 + _suporte.Pedidos.Count), Assunto = assunto, Rotulo = categoria, Estado = "aberto", Hora = DateTime.Now.ToString("HH:mm", CultureInfo.InvariantCulture), Total = 1 };
            novo.Mensagens.Add(new MensagemDoSuporte { Texto = texto, Hora = novo.Hora });
            _suporte.Pedidos.Insert(0, new PedidoDoSuporte { Id = novo.Id, Assunto = assunto, Rotulo = categoria, Estado = "aberto", Hora = novo.Hora, Mensagens = 1 });
            Aberto(novo);
#else
            _enviando = true;
            Redesenhar();
            if (!semSugestao)
            {
                var descartadas = string.Join(",", _descartadas);
                bool pediu = SalaApi.MandarRota("suporte/sugestao", () => JsonSerializer.Serialize(new Dictionary<string, string> { ["categoria"] = categoria, ["assunto"] = assunto, ["texto"] = texto, ["descartadas"] = descartadas }), l =>
                {
                    string id = "";
                    if (l.Corpo != null) using (l.Corpo) id = Texto(l.Corpo.RootElement, "duvida", 60);
                    if (id.Length > 0 && AcharDuvida(id) != null) { _enviando = false; _sugestao = id; _versaoDoSuporte++; return; }
                    Mandar(categoria, assunto, texto, contesta);
                });
                if (!pediu) Mandar(categoria, assunto, texto, contesta);
                return;
            }
            Mandar(categoria, assunto, texto, contesta);
#endif
        }

        void Mandar(string categoria, string assunto, string texto, string contesta)
        {
            _enviando = true;
            var corpo = new Dictionary<string, string> { ["categoria"] = categoria, ["assunto"] = assunto, ["texto"] = texto };
            if (contesta != null) corpo["contesta"] = contesta;
            bool foi = SalaApi.MandarRota("suporte", () => JsonSerializer.Serialize(corpo), l =>
            {
                _enviando = false;
                if (l.Corpo != null)
                {
                    Conversa c;
                    using (l.Corpo) c = LerConversa(l.Corpo.RootElement);
                    Aberto(c);
                    PedirSuporte(true);
                }
                else _problema = l.Problema ?? SalaApi.Aviso(l.Codigo);
                _versaoDoSuporte++;
            });
            if (!foi) { _enviando = false; _problema = SalaApi.Aviso(SalaApi.TemChave ? 429 : 0); _versaoDoSuporte++; }
        }

        void Aberto(Conversa c)
        {
            _conversa = c;
            _etagDaConversa = null;
            _pedidoAberto = c.Id;
            _vista = "pedido";
            _voltaDaConversa = 0;
            _categoria = null;
            _caixaAssunto?.Caixa.SetText("", "");
            _caixaMensagem?.Caixa.SetText("", "");
            _recado = "Pedido enviado! A resposta da equipe aparece aqui e chega no chat do jogo.";
            _versaoDoSuporte++;
        }

#if PROCURAR_DE_MENTIRA
        static Suporte SuporteDeMentira()
        {
            var s = new Suporte { Gravando = false, PodeAbrir = true };
            s.Pedidos.Add(new PedidoDoSuporte { Id = "ZK4M8Q2P", Assunto = "A sala fecha quando eu entro pelo código", Categoria = "problema", Rotulo = "Problema ou bug", Estado = "respondido", Hora = "14:52", Mensagens = 2 });
            s.Pedidos.Add(new PedidoDoSuporte { Id = "H7XW2N5C", Assunto = "Quero ser criador de conteúdo", Categoria = "criador", Rotulo = "Quero ser criador de conteúdo (CC)", Estado = "aberto", Hora = "12/11 18:30", Mensagens = 1 });
            s.Pedidos.Add(new PedidoDoSuporte { Id = "P3R9T6LM", Assunto = "Mudar o nome no ranking", Categoria = "conta", Rotulo = "Minha conta ou meus dados", Estado = "fechado", Hora = "09/11 10:05", Mensagens = 4 });
            foreach (var (id, r) in new[] { ("punicao", "Apelo: contestar uma punição ou denúncia"), ("criador", "Quero ser criador de conteúdo (CC)"), ("problema", "Problema ou bug"), ("denuncia", "Denunciar um jogador"), ("conta", "Minha conta ou meus dados"), ("outro", "Outro assunto") })
                s.Categorias.Add(new Escolha { Id = id, Rotulo = r });
            s.Contestaveis.Add(new Escolha { Id = "punicao:abc", Rotulo = "Aviso de 12/11 21:40 (aviso) — valendo: flood no chat" });
            s.Contestaveis.Add(new Escolha { Id = "outro", Rotulo = "Outra coisa (explique no texto: expulsão, internet bloqueada…)" });
            return s;
        }

        static Conversa ConversaDeMentira(string id)
        {
            var c = new Conversa { Id = id, Assunto = "A sala fecha quando eu entro pelo código", Rotulo = "Problema ou bug", Estado = "respondido", Hora = "14:52", Total = 2 };
            c.Mensagens.Add(new MensagemDoSuporte { Texto = "Toda vez que eu entro numa sala pelo código ela fecha e volta para o menu. Já reinstalei o jogo e continua.", Hora = "14:10" });
            c.Mensagens.Add(new MensagemDoSuporte { Equipe = true, Texto = "Olá! Isso acontece quando o jogo está numa versão diferente da sala. Atualize o Among Us na loja e abra o CriCri Mods de novo.\nSe continuar, responda aqui com o código da sala.", Hora = "14:52" });
            return c;
        }
#endif

        // ================= DÚVIDAS =================

        sealed class Duvida
        {
            public string Id = "", Pergunta = "", Grupo = "";
            public readonly List<string> Resposta = new List<string>();
            public readonly List<KeyValuePair<string, string>> Links = new List<KeyValuePair<string, string>>();
        }

        static List<Duvida> _duvidas;
        static string _etagDasDuvidas;
        static bool _pedindoDuvidas;
        static float _duvidasEm = -999f;
        static int _codigoDasDuvidas = -1, _versaoDasDuvidas;
        string _duvidaAberta;

        static Duvida AcharDuvida(string id) => _duvidas?.Find(x => x.Id == id);

        static void PedirDuvidas()
        {
            if (_pedindoDuvidas || (_duvidas != null && Time.unscaledTime - _duvidasEm < 600f)) return;
            _duvidasEm = Time.unscaledTime;
#if PROCURAR_DE_MENTIRA
            _duvidas = DuvidasDeMentira();
            _codigoDasDuvidas = 200;
            _versaoDasDuvidas++;
#else
            _pedindoDuvidas = SalaApi.LerRota("duvidas", _duvidas == null ? null : _etagDasDuvidas, l =>
            {
                _pedindoDuvidas = false;
                _codigoDasDuvidas = l.Codigo;
                if (l.Corpo != null) { using (l.Corpo) _duvidas = LerDuvidas(l.Corpo.RootElement); _etagDasDuvidas = l.Etag; }
                _versaoDasDuvidas++;
            });
            if (!_pedindoDuvidas) { _codigoDasDuvidas = 0; _versaoDasDuvidas++; }
#endif
        }

        static List<Duvida> LerDuvidas(JsonElement r)
        {
            var lista = new List<Duvida>();
            if (!r.TryGetProperty("grupos", out var gs) || gs.ValueKind != JsonValueKind.Array) return lista;
            foreach (var g in gs.EnumerateArray())
            {
                if (g.ValueKind != JsonValueKind.Object) continue;
                var grupo = Texto(g, "nome", 40);
                if (!g.TryGetProperty("perguntas", out var qs) || qs.ValueKind != JsonValueKind.Array) continue;
                foreach (var q in qs.EnumerateArray())
                {
                    if (lista.Count >= 16 || q.ValueKind != JsonValueKind.Object) break;
                    var d = new Duvida { Id = Texto(q, "id", 60), Pergunta = Texto(q, "pergunta", 120), Grupo = grupo };
                    if (q.TryGetProperty("resposta", out var rs) && rs.ValueKind == JsonValueKind.Array)
                        foreach (var f in rs.EnumerateArray())
                            if (d.Resposta.Count < 6 && f.ValueKind == JsonValueKind.String) d.Resposta.Add(TextoPuro.De(f.GetString(), 240));
                    if (q.TryGetProperty("links", out var ls) && ls.ValueKind == JsonValueKind.Array)
                        foreach (var l in ls.EnumerateArray())
                        {
                            if (d.Links.Count >= 3 || l.ValueKind != JsonValueKind.Object) break;
                            var end = Texto(l, "endereco", 60);
                            if (EnderecoDoSite.IsMatch(end)) d.Links.Add(new KeyValuePair<string, string>(Texto(l, "texto", 30), end));
                        }
                    if (d.Id.Length > 0) lista.Add(d);
                }
            }
            return lista;
        }

        void DesenharDuvidas(Transform raiz)
        {
            var p = _pecasDaJanela;
            UsarCaixas(false, false, false);
            if (!SalaApi.TemChave) { Mensagem(raiz, _moldeDoTexto, p, SemChave()); return; }
            var lista = _duvidas;
            if (lista == null || lista.Count == 0)
            {
                Mensagem(raiz, _moldeDoTexto, p, _pedindoDuvidas || _codigoDasDuvidas < 0 ? "Carregando as dúvidas…" : lista != null ? "Sem dúvidas por enquanto." : SalaApi.Aviso(_codigoDasDuvidas));
                return;
            }
            if (AcharDuvida(_duvidaAberta) == null) _duvidaAberta = lista[0].Id;

            // Esquerda: as perguntas por bloco.
            Painel(raiz, p, new Vector3(-2.1f, 0.03f, -1f), new Vector2(4.2f, 3.85f));
            float y = 1.78f;
            string grupo = null;
            foreach (var d in lista)
            {
                if (y < -1.8f) break;
                if (d.Grupo != grupo)
                {
                    grupo = d.Grupo;
                    Texto(raiz, _moldeDoTexto, p, new Vector3(-2.1f, y, -2f), grupo.ToUpperInvariant(), 1.15f, Ouro, TextAlignmentOptions.Left, new Vector2(3.9f, 0.22f), true);
                    y -= 0.27f;
                }
                bool aberta = d.Id == _duvidaAberta;
                if (aberta) Caixa(raiz, p, new Vector3(-2.1f, y, -1.2f), new Vector2(4.05f, 0.27f), new Color(0.36f, 0.86f, 0.94f, 0.18f));
                Texto(raiz, _moldeDoTexto, p, new Vector3(-2.05f, y, -2f), d.Pergunta, 1.15f, aberta ? Ciano : Color.white, TextAlignmentOptions.Left, new Vector2(3.85f, 0.25f), aberta);
                string id = d.Id;
                Toque(raiz, p, new Vector3(-2.1f, y, 0f), new Vector2(4.05f, 0.27f), () => { _duvidaAberta = id; Redesenhar(); });
                y -= 0.29f;
            }

            // Direita: a resposta.
            var q = AcharDuvida(_duvidaAberta);
            Painel(raiz, p, new Vector3(2.2f, 0.03f, -1f), new Vector2(4.0f, 3.85f));
            Paragrafo(raiz, p, new Vector3(2.2f, 1.62f, -2f), q.Pergunta, 1.6f, Color.white, TextAlignmentOptions.TopLeft, new Vector2(3.7f, 0.5f), true);
            float yr = 1.25f;
            foreach (var frase in q.Resposta)
            {
                if (yr < -0.9f) break;
                float h = 0.1f + Math.Max(1, (int)Math.Ceiling(frase.Length / 40f)) * 0.23f;
                Paragrafo(raiz, p, new Vector3(2.2f, yr - h / 2f + 0.12f, -2f), "· " + frase, 1.35f, new Color(0.85f, 0.87f, 0.9f), TextAlignmentOptions.TopLeft, new Vector2(3.7f, h));
                yr -= h + 0.02f;
            }
            float yl = -1.05f;
            foreach (var l in q.Links)
            {
                if (yl < -1.35f) break;
                string end = l.Value;
                bool suporte = end.StartsWith("/suporte", StringComparison.Ordinal);
                BotaoNaJanela(raiz, p, suporte ? "Abrir o Suporte" : "Abrir no site: " + l.Key, new Vector3(2.2f, yl, -2f), new Vector2(3.4f, 0.3f), CartaoForte, Ciano,
                    suporte ? (Action)(() => { TrocarAba(AbaSuporte); AbrirNovo(); }) : () => AbrirNoSite(end), 1.15f);
                yl -= 0.34f;
            }
            BotaoNaJanela(raiz, p, "Não achou? Falar com a equipe", new Vector3(2.2f, -1.66f, -2f), new Vector2(3.4f, 0.34f), Verde, LetraEscura, () => { TrocarAba(AbaSuporte); AbrirNovo(); }, 1.25f);
        }

#if PROCURAR_DE_MENTIRA
        static List<Duvida> DuvidasDeMentira()
        {
            var l = new List<Duvida>();
            void Uma(string id, string grupo, string pergunta, string[] resposta, params (string, string)[] links)
            {
                var d = new Duvida { Id = id, Grupo = grupo, Pergunta = pergunta };
                d.Resposta.AddRange(resposta);
                foreach (var (t, e) in links) d.Links.Add(new KeyValuePair<string, string>(t, e));
                l.Add(d);
            }
            Uma("conta-nao-identificada", "Entrar e conta", "Apareceu “não conseguiu identificar sua conta”. E agora?", new[] { "Saia do modo online, espere 1 minuto e entre de novo.", "Confira se você está conectado na sua conta do Among Us. Conta convidada não entra.", "Continua? Fale com a equipe pelo Suporte." });
            Uma("como-entrar", "Entrar e conta", "Como eu entro no servidor?", new[] { "Ponha o CriCri BR no seu jogo pela página Jogar (Android, iPhone ou PC).", "No jogo: Jogar → Região → CriCri BR, ao criar ou procurar sala.", "Nenhuma sala na lista? Crie a sua ou veja as abertas no site, em Salas." }, ("Jogar", "/jogar"), ("Salas", "/salas"));
            Uma("apagar-dados", "Entrar e conta", "Como apago os meus dados?", new[] { "Em Minha conta, no site, toque em Apagar meus dados.", "O pedido vai para o Suporte e a equipe confirma." }, ("Suporte", "/suporte"));
            Uma("xp", "No jogo", "Como ganho XP e subo de nível?", new[] { "Cada partida que conta dá XP: vitória vale mais.", "Sala com código raro dá bônus de XP." });
            Uma("codigo-raro", "No jogo", "O que é código raro?", new[] { "Algumas salas nascem com um código especial, como CRICRI ou CRIMIM.", "Quanto mais raro, mais pontos no ranking dos raros." }, ("Salas", "/salas"));
            Uma("ranking", "Ranking e criadores", "Como entro no ranking?", new[] { "Jogue partidas que contam com a conta ligada.", "O nome no ranking liga e desliga em Minha conta." }, ("Ranking", "/ranking"));
            Uma("ser-cc", "Ranking e criadores", "Como viro criador de conteúdo [CC]?", new[] { "Pelo menos 5 mil inscritos no YouTube ou 5 mil seguidores no TikTok, com vídeos de Among Us.", "Peça em Criador oficial, no site, com o código de prova na descrição do canal." }, ("Criador oficial", "/criador"));
            return l;
        }
#endif

        // ================= a caixa de escrever =================

        sealed class Caixinha { public GameObject Raiz; public TextBoxTMP Caixa; public GameObject Dica; }
        Caixinha _caixaAssunto, _caixaMensagem, _caixaResposta;
        bool _semCaixas;

        // Mostra só as caixas da vista de agora. Só mexe na que muda: esconder a caixa com o teclado aberto fecharia o teclado do celular.
        void UsarCaixas(bool assunto, bool mensagem, bool resposta)
        {
            if (assunto && _caixaAssunto == null) _caixaAssunto = NovaCaixa("CaixaDoTitulo", new Vector3(0.45f, 0.6f, 0f), new Vector2(7.3f, 0.42f), 80, "Ex.: A sala fecha quando eu entro", false);
            if (mensagem && _caixaMensagem == null) _caixaMensagem = NovaCaixa("CaixaDaMensagem", new Vector3(0.45f, -0.15f, 0f), new Vector2(7.3f, 0.95f), MaxMensagemNoJogo, "Conte o que aconteceu: quando, em qual sala, o que apareceu na tela…", true);
            if (resposta && _caixaResposta == null) _caixaResposta = NovaCaixa("CaixaDaResposta", new Vector3(-0.85f, -1.38f, 0f), new Vector2(6.5f, 0.46f), MaxMensagemNoJogo, "Escreva a sua resposta…", true);
            Mostrar(_caixaAssunto, assunto);
            Mostrar(_caixaMensagem, mensagem);
            Mostrar(_caixaResposta, resposta);
            OlharDicas();
        }

        // A dica cinza só aparece com a caixa vazia e sem foco (olhado 5 vezes por segundo, no Passo).
        void OlharDicas()
        {
            foreach (var c in new[] { _caixaAssunto, _caixaMensagem, _caixaResposta })
            {
                if (c == null || c.Raiz == null || c.Dica == null || !c.Raiz.activeSelf) continue;
                bool ver = string.IsNullOrEmpty(c.Caixa.text) && !c.Caixa.hasFocus;
                if (c.Dica.activeSelf != ver) c.Dica.SetActive(ver);
            }
        }

        static void Mostrar(Caixinha c, bool ver)
        {
            if (c == null || c.Raiz == null) return;
            if (c.Raiz.activeSelf == ver) return;
            if (!ver && c.Caixa != null && c.Caixa.hasFocus) { try { c.Caixa.LoseFocus(); } catch { } }
            c.Raiz.SetActive(ver);
        }

        Caixinha NovaCaixa(string nome, Vector3 pos, Vector2 tam, int limite, string dica, bool linhas)
        {
            try
            {
                var ui = FriendsListUI.Instance;
                if ((object)ui == null || ui == null || ui.AddFriendArea == null || _janela == null) { _semCaixas = true; return null; }
                var raiz = new GameObject("CriCriBr_" + nome);
                raiz.layer = _janela.layer;
                raiz.transform.SetParent(_janela.transform, false);
                raiz.transform.localPosition = new Vector3(pos.x, pos.y, -3f);
                var pecas = new List<GameObject>();
                // a moldura: o fundo escuro, a borda e o toque que dá o foco
                Caixa(raiz.transform, pecas, new Vector3(0f, 0f, 0.2f), tam + new Vector2(0.05f, 0.05f), new Color(0.36f, 0.86f, 0.94f, 0.35f));
                Caixa(raiz.transform, pecas, new Vector3(0f, 0f, 0.1f), tam, Escuro);

                var original = ui.AddFriendArea;
                bool estava = original.gameObject.activeSelf;
                var go = Instantiate(original.gameObject, raiz.transform);
                go.name = "Caixa";
                foreach (var t in go.GetComponentsInChildren<TextTranslatorTMP>(true)) DestroyImmediate(t);
                Vector3 a = original.transform.lossyScale, b = raiz.transform.lossyScale;
                go.transform.localScale = new Vector3(a.x / b.x, a.y / b.y, 1f);
                go.transform.localPosition = new Vector3(0f, 0f, -0.2f);
                var cx = go.GetComponent<TextBoxTMP>();
                if (cx == null) { Destroy(raiz); _semCaixas = true; return null; }
                // só o texto e o cursor da cópia aparecem: o desenho da caixa de amigos sai, e os botões dela também
                foreach (var sr in go.GetComponentsInChildren<SpriteRenderer>(true)) sr.enabled = false;
                foreach (var pb in go.GetComponentsInChildren<PassiveButton>(true)) if (pb.gameObject != go) pb.gameObject.SetActive(false); else pb.enabled = false;
                var area = go.GetComponent<RectTransform>();
                if (area != null) { area.pivot = new Vector2(0.5f, 0.5f); area.sizeDelta = new Vector2(tam.x / go.transform.localScale.x, tam.y / go.transform.localScale.y); }

                var centro = raiz.transform.TransformPoint(Vector3.zero);
                var cantoEsq = raiz.transform.TransformPoint(new Vector3(-tam.x / 2f + 0.12f, linhas ? tam.y / 2f - 0.06f : 0f, 0f));
                var mundo = raiz.transform.TransformVector(new Vector3(tam.x - 0.24f, tam.y - 0.1f, 0f));
                foreach (var t in new[] { cx.outputText, cx.placeholderText })
                {
                    if (t == null) continue;
                    var ls = t.transform.lossyScale;
                    t.rectTransform.pivot = linhas ? new Vector2(0f, 1f) : new Vector2(0f, 0.5f);
                    t.rectTransform.sizeDelta = new Vector2(Mathf.Abs(mundo.x / ls.x), Mathf.Abs(mundo.y / ls.y));
                    t.transform.position = new Vector3(cantoEsq.x, cantoEsq.y, centro.z - 0.05f);
                    t.alignment = linhas ? TextAlignmentOptions.TopLeft : TextAlignmentOptions.Left;
                    t.enableWordWrapping = linhas;
                    t.enableAutoSizing = false;
                    t.fontSize = 1.45f * raiz.transform.lossyScale.y / ls.y;
                    t.color = t == cx.placeholderText ? (Color)new Color32(136, 147, 160, 255) : Color.white;
                    var m = t.fontMaterial;
                    if (m.HasProperty("_StencilComp")) m.SetFloat("_StencilComp", 8f);
                    if (m.HasProperty("_Stencil")) m.SetFloat("_Stencil", 0f);
                }
                if (cx.placeholderText != null) cx.placeholderText.text = dica;
                cx.OnEnter = new UnityEngine.UI.Button.ButtonClickedEvent();
                cx.OnChange = new UnityEngine.UI.Button.ButtonClickedEvent();
                cx.OnFocusLost = new UnityEngine.UI.Button.ButtonClickedEvent();
                cx.characterLimit = limite;
                cx.AllowSymbols = true;
                cx.allowAllCharacters = true;
                cx.AllowEmail = true;
                cx.AllowPaste = true;
                cx.ClearOnFocus = false;
                cx.ForceUppercase = false;
                go.SetActive(true);
                cx.SetText("", "");

                // o toque da moldura dá o foco (a cópia do botão da janela, que funciona com certeza)
                var toque = Toque(raiz.transform, pecas, Vector3.zero, tam, () => { try { cx.GiveFocus(); } catch { } });
                var col = toque != null ? toque.GetComponent<BoxCollider2D>() : null;
                if (col != null)
                {
                    var lista = new Il2CppInterop.Runtime.InteropTypes.Arrays.Il2CppReferenceArray<Collider2D>(1);
                    lista[0] = col;
                    cx.colliders = lista;
                }
                original.gameObject.SetActive(estava);
                var dicaTexto = _moldeDoTexto != null
                    ? Texto(raiz.transform, _moldeDoTexto, pecas, new Vector3(0f, linhas ? tam.y / 2f - 0.18f : 0f, -0.3f), dica, 1.35f, new Color32(136, 147, 160, 255), TextAlignmentOptions.Left, new Vector2(tam.x - 0.24f, 0.26f), false)
                    : null;
                raiz.SetActive(false);
                return new Caixinha { Raiz = raiz, Caixa = cx, Dica = dicaTexto != null ? dicaTexto.gameObject : null };
            }
            catch (Exception e)
            {
                Log.LogWarning("[conta] caixa de escrever: " + e.GetType().Name + ": " + e.Message);
                _semCaixas = true;
                return null;
            }
        }
    }
}
