using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text.Json;
using System.Text.RegularExpressions;
using AmongUs.Data;
using TMPro;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace CriCriMods.Servidor
{
    // (13/11/2026, o CriCri: "uma funcionalidade em minha conta no jogo também: conta, Estatísticas (repagine todo o estatísticas do jogo
    // deixando melhor) e lá aparece o conta cricri br no lugar daquele antes"; fase 2 do "site todo dentro do jogo") No menu principal:
    //  - A MINHA CONTA ganha o botão CONTA CRICRI BR (embaixo dos três do jogo; no PC ele substitui o CONTA BR solto do menu). Ele abre
    //    a janela da conta: nick, selo, nível e XP do CRICRI BR, posições nos rankings, códigos raros e se a conta está ligada; no PC,
    //    "Chave da conta" abre a tela de colar a chave (PcConta.cs);
    //  - a janela de ESTATÍSTICAS do jogo vira cartões: a aba Jogo com os números grandes em cima (partidas, vitórias, taxa, abates) e
    //    três colunas (tripulante, impostor, outros); a aba Funções em duas colunas; e uma aba nova CRICRI BR com os números do servidor.
    // Os números do jogo vêm do próprio jogo (DataManager.Player.Stats); os do CRICRI BR de GET /api/mod/conta, com a chave, só quando a
    // aba ou a janela abre (e no máximo de 30 em 30 s). Regra do Android (ver Plugin.cs): nada de Harmony; este componente olha o menu 5
    // vezes por segundo e monta as peças copiando as do próprio jogo. Tudo o que vem do servidor passa pelo TextoPuro.
    internal sealed partial class ContaCricriBr : MonoBehaviour
    {
        public ContaCricriBr(IntPtr ptr) : base(ptr) { }

        static BepInEx.Logging.ManualLogSource Log => Plugin.Registro;

        const string Rotulo = "CONTA CRICRI BR";
        static readonly Color Cartao = new Color(0.13f, 0.14f, 0.17f, 1f);
        static readonly Color CartaoForte = new Color(0.17f, 0.18f, 0.22f, 1f);
        static readonly Color Cinza = new Color(0.68f, 0.71f, 0.76f, 1f);
        static readonly Color Ciano = new Color(0.36f, 0.86f, 0.94f, 1f);
        static readonly Color Vermelho = new Color(0.85f, 0.14f, 0.16f, 1f);
        static readonly Color Ouro = new Color(0.96f, 0.77f, 0.09f, 1f);
        static readonly Color Verde = new Color(0.30f, 0.82f, 0.45f, 1f);
        static readonly Color Prata = new Color(0.68f, 0.71f, 0.76f, 1f);

        MainMenuManager _menu;
        float _prox;
        bool _avisou;
        GameObject _botao;
        GameObject _janela;
        readonly List<GameObject> _pecasDaJanela = new List<GameObject>();
        StatsPopup _stats;
        bool _statsMontado, _statsAberto, _abrirNaAbaCricri;
        readonly List<GameObject> _subAbas = new List<GameObject>();
        static string _abaDoRanking = "sempre";
        string _rankingDesenhado;
        int _aba;                                    // 0 jogo, 1 funções, 2 CRICRI BR
        int _abaDesenhada = -1;
        string _textoDesenhado;
        int _versaoDesenhada = -1;
        readonly List<GameObject> _pecasDasEstatisticas = new List<GameObject>();
        static TMP_FontAsset _fonte;

        void Update()
        {
            try { Passo(); }
            catch (Exception e)
            {
                if (_avisou) return;
                _avisou = true;
                Log.LogWarning("[conta] " + e.GetType().Name + ": " + e.Message);
            }
        }

        void Passo()
        {
            if (SceneManager.GetActiveScene().name != "MainMenu")
            {
                _menu = null; _botao = null; _janela = null; _stats = null; _statsMontado = false; _subAbas.Clear();
                _pecasDaJanela.Clear(); _pecasDasEstatisticas.Clear();
                _abasDaJanela.Clear(); _moldeDoBotao = null; _moldeDoTexto = null; _semCaixas = false;
                _caixaAssunto = null; _caixaMensagem = null; _caixaResposta = null;
                _bolinha = null; _numeroDaBolinha = null; _bolinhaDesenhada = -1;
                return;
            }

            if (Time.unscaledTime < _prox) return;
            _prox = Time.unscaledTime + 0.2f;
            if (_menu == null) _menu = FindObjectOfType<MainMenuManager>();
            if (_menu == null) return;

            if (_botao == null) CriarBotao();
            // (13/11, fase 4) os avisos de 90 em 90 s no menu, para a bolinha do botão
            if (SalaApi.TemChave) PedirAvisos(false);
            AtualizarBolinha();
            OlharEstatisticas();
            if (_janela != null && _janela.activeSelf)
            {
                if (_desenhadaEm != VersaoDaTela) DesenharJanela();
                OlharDicas();
            }
        }

        // ---------------- os dados do CRICRI BR ----------------

        sealed class Dados
        {
            public string Nick = "", Codigo = "", Selo, Canal = "", Tag = "", Taxa = "", Chance = "", FaltaSempre = "", Ultimo = "";
            public int Nivel = 1, Xp, XpDoNivel, XpDoProximo;
            public bool TemNumeros, NomeNoRanking;
            public int Partidas, Vitorias, Abates, Tarefas, Mortes, Expulsoes, PartidasImp, VitoriasImp;
            public int? Sempre, Semana, PosicaoRaros;
            public int PontosRaros, VezesRaros;
            public readonly List<KeyValuePair<string, int>> Raros = new List<KeyValuePair<string, int>>();
            public readonly List<string> Sorteio = new List<string>();
        }

        static Dados _dados;
        static int _versaoDosDados;
        static int _ultimoCodigo = -1;                  // -1 nunca pediu; 0 sem conexão; 200/304; 401…
        static string _etag;
        static bool _pedindo;
        static float _pedidoEm = -999f;

        static void Pedir(bool forcar)
        {
            if (_pedindo || (!forcar && Time.unscaledTime - _pedidoEm < 30f)) return;
            _pedidoEm = Time.unscaledTime;
#if PROCURAR_DE_MENTIRA
            _dados = Mentira();
            _ultimoCodigo = 200;
            _versaoDosDados++;
#else
            _pedindo = SalaApi.LerRota("conta", _dados == null ? null : _etag, l =>
            {
                _pedindo = false;
                _ultimoCodigo = l.Codigo;
                if (l.Corpo != null)
                {
                    using (l.Corpo) _dados = Ler(l.Corpo.RootElement);
                    _etag = l.Etag;
                }
                else if (l.Codigo != 304) _dados = null;
                _versaoDosDados++;
            });
            if (!_pedindo) { _ultimoCodigo = 0; _versaoDosDados++; }
#endif
        }

        static Dados Ler(JsonElement r)
        {
            var d = new Dados
            {
                Nick = Texto(r, "nick", 24), Codigo = Texto(r, "codigoDeAmigo", 30), Canal = Texto(r, "canal", 40), Tag = Texto(r, "tag", 16),
                Nivel = Math.Max(1, Inteiro(r, "nivel") ?? 1), Xp = Inteiro(r, "xp") ?? 0, XpDoNivel = Inteiro(r, "xpDoNivel") ?? 0, XpDoProximo = Inteiro(r, "xpDoProximo") ?? 0,
                NomeNoRanking = r.TryGetProperty("nomeNoRanking", out var nr) && nr.ValueKind == JsonValueKind.True,
            };
            var selo = Texto(r, "selo", 12);
            d.Selo = selo is "ouro" or "verificado" ? selo : null;
            if (r.TryGetProperty("numeros", out var n) && n.ValueKind == JsonValueKind.Object)
            {
                d.TemNumeros = true;
                d.Partidas = Inteiro(n, "partidas") ?? 0; d.Vitorias = Inteiro(n, "vitorias") ?? 0; d.Abates = Inteiro(n, "abates") ?? 0;
                d.Tarefas = Inteiro(n, "tarefas") ?? 0; d.Mortes = Inteiro(n, "mortes") ?? 0; d.Expulsoes = Inteiro(n, "expulsoes") ?? 0;
                d.PartidasImp = Inteiro(n, "partidasDeImpostor") ?? 0; d.VitoriasImp = Inteiro(n, "vitoriasDeImpostor") ?? 0;
                d.Taxa = Texto(n, "taxa", 10);
            }

            if (r.TryGetProperty("ranking", out var k) && k.ValueKind == JsonValueKind.Object)
            {
                d.Sempre = Inteiro(k, "deSempre"); d.Semana = Inteiro(k, "daSemana"); d.FaltaSempre = Texto(k, "faltaDeSempre", 60);
            }

            if (r.TryGetProperty("raros", out var rr) && rr.ValueKind == JsonValueKind.Object)
            {
                d.PontosRaros = Inteiro(rr, "pontos") ?? 0; d.VezesRaros = Inteiro(rr, "vezes") ?? 0; d.PosicaoRaros = Inteiro(rr, "posicao");
                d.Ultimo = Texto(rr, "ultimo", 6);
                if (rr.TryGetProperty("codigos", out var cs) && cs.ValueKind == JsonValueKind.Array)
                    foreach (var c in cs.EnumerateArray())
                    {
                        if (d.Raros.Count >= 8 || c.ValueKind != JsonValueKind.Object) break;
                        var cod = Texto(c, "codigo", 6).ToUpperInvariant();
                        if (cod.Length > 0) d.Raros.Add(new KeyValuePair<string, int>(cod, Math.Max(1, Inteiro(c, "vezes") ?? 1)));
                    }
            }

            if (r.TryGetProperty("sorteio", out var s) && s.ValueKind == JsonValueKind.Object)
            {
                d.Chance = Texto(s, "chance", 10);
                if (s.TryGetProperty("codigos", out var cs) && cs.ValueKind == JsonValueKind.Array)
                    foreach (var c in cs.EnumerateArray())
                        if (d.Sorteio.Count < 5 && c.ValueKind == JsonValueKind.String) d.Sorteio.Add(TextoPuro.De(c.GetString(), 6).ToUpperInvariant());
            }

            return d;
        }

        static int? Inteiro(JsonElement o, string nome) =>
            o.TryGetProperty(nome, out var v) && v.ValueKind == JsonValueKind.Number && v.TryGetInt32(out var i) ? i : (int?)null;

        static string Texto(JsonElement o, string nome, int max) =>
            o.TryGetProperty(nome, out var v) && v.ValueKind == JsonValueKind.String ? TextoPuro.De(v.GetString(), max) : "";

#if PROCURAR_DE_MENTIRA
        static Dados Mentira()
        {
            var d = new Dados
            {
                Nick = "CriCri", Codigo = "cricri#4821", Selo = "ouro", Canal = "CriCri", Tag = "TOP 3", Nivel = 23, Xp = 19840, XpDoNivel = 19360, XpDoProximo = 21160,
                TemNumeros = true, Partidas = 412, Vitorias = 231, Taxa = "56,1%", Abates = 388, Tarefas = 2140, Mortes = 120, Expulsoes = 64, PartidasImp = 98, VitoriasImp = 61,
                Sempre = 3, Semana = 12, PosicaoRaros = 5, PontosRaros = 10400, VezesRaros = 3, Chance = "1%", Ultimo = "CRIMIM", NomeNoRanking = true,
            };
            d.Raros.Add(new KeyValuePair<string, int>("CRICRI", 2));
            d.Raros.Add(new KeyValuePair<string, int>("CRIMIM", 1));
            d.Sorteio.Add("CRICRI"); d.Sorteio.Add("CARMIM");
            return d;
        }
#endif

        // ---------------- o botão CONTA CRICRI BR em A MINHA CONTA ----------------

        void CriarBotao()
        {
            var grupo = _menu.accountButtons;
            var molde = _menu.accountStatsButton;
            if (grupo == null || molde == null) return;
            var existente = molde.transform.parent.Find("CriCriBr_ContaCricriBr");
            if (existente != null) { _botao = existente.gameObject; return; }

            // embaixo do último botão do jogo que aparece (o "Resgatar recompensa" some em algumas lojas)
            float yMaisBaixo = molde.transform.localPosition.y, passo = 0.69f;
            var conta = grupo.transform.Find("Account_CTA");
            if (conta != null) passo = Mathf.Max(0.5f, conta.localPosition.y - molde.transform.localPosition.y);
            var codigo = grupo.transform.Find("Code_CTA_Parent/Code_CTA");
            if (codigo != null && codigo.gameObject.activeSelf) yMaisBaixo = Mathf.Min(yMaisBaixo, codigo.parent.localPosition.y + codigo.localPosition.y);

            var b = Instantiate(molde.gameObject, molde.transform.parent);
            b.name = "CriCriBr_ContaCricriBr";
            b.transform.localPosition = new Vector3(molde.transform.localPosition.x, yMaisBaixo - passo, molde.transform.localPosition.z);
            foreach (var tr in b.GetComponentsInChildren<TextTranslatorTMP>(true)) Destroy(tr);
            foreach (var t in b.GetComponentsInChildren<TextMeshPro>(true)) { t.text = Rotulo; t.fontSize = 4.7f; }
            var pb = b.GetComponent<PassiveButton>();
            if (pb != null)
            {
                pb.OnClick = new UnityEngine.UI.Button.ButtonClickedEvent();
                pb.OnClick.AddListener((Action)AbrirJanela);
            }

            _botao = b;
        }

        // ---------------- a janela da conta ----------------

        void AbrirJanela()
        {
            try
            {
                if (_janela == null && !MontarJanela()) { Log.LogWarning("[conta] sem a janela de estatísticas do jogo pra copiar"); return; }
                _janela.SetActive(true);
                Pedir(false);
                PedirAvisos(false);
                if (NovosAvisos > 0) _abaDaJanela = AbaAvisos;
                if (_abaDaJanela == AbaSuporte) PedirSuporte(false);
                DesenharJanela();
            }
            catch (Exception e) { Log.LogWarning("[conta] janela: " + e.GetType().Name + ": " + e.Message); }
        }

        bool MontarJanela()
        {
            var original = _menu.transform.Find("StatsPopup");
            if (original == null) return false;
            bool estava = original.gameObject.activeSelf;
            original.gameObject.SetActive(false);
            var copia = Instantiate(original.gameObject, original.parent);
            original.gameObject.SetActive(estava);
            copia.name = "CriCriBr_JanelaDaConta";
            DestroyImmediate(copia.GetComponent<StatsPopup>());
            foreach (var tr in copia.GetComponentsInChildren<TextTranslatorTMP>(true)) Destroy(tr);
            Alargar(copia.transform);

            var titulo = copia.transform.Find("Title_TMP")?.GetComponent<TextMeshPro>();
            if (titulo != null) titulo.text = "Conta CRICRI BR";
            _moldeDoTexto = titulo;
            var corpo = copia.transform.Find("StatsText_TMP");
            if (corpo != null) corpo.gameObject.SetActive(false);

            var fechar = copia.transform.Find("CloseButton")?.GetComponent<PassiveButton>();
            if (fechar != null)
            {
                fechar.OnClick = new UnityEngine.UI.Button.ButtonClickedEvent();
                fechar.OnClick.AddListener((Action)FecharJanela);
            }

            // (13/11, fase 4) Embaixo, as quatro abas (Conta, Avisos, Suporte, Dúvidas) no lugar dos dois botões; "Estatísticas" e, no PC,
            // "Chave da conta" foram para dentro da aba Conta.
            _janela = copia;
            MontarAbasDaJanela(copia.transform);
            return true;
        }

        static void Botao(Transform b, string texto, Action acao, float x)
        {
            if (b == null) return;
            b.localScale = new Vector3(1.25f, 1.15f, 1f);
            b.localPosition = new Vector3(x, -2.12f, b.localPosition.z);
            var t = b.GetComponentInChildren<TextMeshPro>();
            if (t != null) t.text = texto;
            var pb = b.GetComponent<PassiveButton>();
            if (pb == null) return;
            pb.OnClick = new UnityEngine.UI.Button.ButtonClickedEvent();
            pb.OnClick.AddListener(acao);
        }

        // A janela do jogo tem 4,5 de largura: a nossa ocupa quase a tela toda, com o X no canto.
        static void Alargar(Transform popup)
        {
            var fundo = popup.Find("Background");
            if (fundo != null)
            {
                var sr = fundo.GetComponent<SpriteRenderer>();
                if (sr != null && sr.drawMode != SpriteDrawMode.Simple) sr.size = new Vector2(8.8f, 5.4f);
                var col = fundo.GetComponent<BoxCollider2D>();
                if (col != null) col.size = new Vector2(8.8f, 5.4f);
            }

            var x = popup.Find("CloseButton");
            if (x != null) x.localPosition = new Vector3(-4.05f, 2.38f, x.localPosition.z);
        }

        void DesenharJanela()
        {
            _desenhadaEm = VersaoDaTela;
            Limpar(_pecasDaJanela);
            var raiz = _janela.transform;
            var molde = _moldeDoTexto;
            if (molde == null) return;
            PintarAbas();
            if (_abaDaJanela == AbaAvisos) { DesenharAvisos(raiz); return; }
            if (_abaDaJanela == AbaSuporte) { DesenharSuporte(raiz); return; }
            if (_abaDaJanela == AbaDuvidas) { DesenharDuvidas(raiz); return; }
            UsarCaixas(false, false, false);
            var d = _dados;

            if (!SalaApi.TemChave)
            {
                Mensagem(raiz, molde, _pecasDaJanela, SemChave());
#if CRICRI_PC
                BotaoNaJanela(raiz, _pecasDaJanela, "Chave da conta", new Vector3(0f, -1.0f, -2f), new Vector2(2.2f, 0.42f), Verde, LetraEscura, () => { FecharJanela(); PcTelaConta.Instancia?.AbrirDeFora(); }, 1.5f);
#endif
                return;
            }

            if (d == null)
            {
                Mensagem(raiz, molde, _pecasDaJanela, _ultimoCodigo < 0 || _pedindo ? "Carregando a sua conta…" : SalaApi.Aviso(_ultimoCodigo));
                return;
            }

            // Esquerda: quem é a pessoa.
            Texto(raiz, molde, _pecasDaJanela, new Vector3(-2.15f, 1.72f, -2f), d.Nick, 4.2f, Color.white, TextAlignmentOptions.Center, new Vector2(4f, 0.6f), true);
            float xSelo = -2.15f;
            var chips = new List<(string, Color, Color)>();
            if (d.Selo == "ouro") chips.Add(("◆ VERIFICADO OURO", Ouro, new Color(0.1f, 0.08f, 0f)));
            else if (d.Selo == "verificado") chips.Add(("● VERIFICADO", Prata, new Color(0.08f, 0.09f, 0.1f)));
            if (d.Tag.Length > 0) chips.Add((d.Tag, Vermelho, Color.white));
            float largura = 1.7f, inicio = xSelo - (chips.Count - 1) * (largura + 0.1f) / 2f;
            for (int i = 0; i < chips.Count; i++)
                Etiqueta(raiz, molde, _pecasDaJanela, new Vector3(inicio + i * (largura + 0.1f), 1.22f, -1.5f), new Vector2(largura, 0.3f), chips[i].Item1, chips[i].Item2, chips[i].Item3);
            if (d.Canal.Length > 0) Texto(raiz, molde, _pecasDaJanela, new Vector3(xSelo, 0.88f, -2f), "Criador de conteúdo: " + d.Canal, 1.5f, Cinza, TextAlignmentOptions.Center, new Vector2(4f, 0.3f), false);
            if (d.Codigo.Length > 0) Texto(raiz, molde, _pecasDaJanela, new Vector3(xSelo, 0.58f, -2f), "Código de amigo: " + d.Codigo, 1.5f, Cinza, TextAlignmentOptions.Center, new Vector2(4f, 0.3f), false);
            BarraDeNivel(raiz, molde, _pecasDaJanela, new Vector3(xSelo, 0.1f, -1.5f), 3.6f, d.Nivel, d.Xp, d.XpDoNivel, d.XpDoProximo);

            Cartaozinho(raiz, molde, _pecasDaJanela, new Vector3(-3.05f, -0.75f, -1.5f), new Vector2(1.7f, 0.85f), Posicao(d.Sempre), "Ranking de sempre", Ouro);
            Cartaozinho(raiz, molde, _pecasDaJanela, new Vector3(-1.25f, -0.75f, -1.5f), new Vector2(1.7f, 0.85f), Posicao(d.Semana), "Ranking da semana", Ciano);
            if (!d.NomeNoRanking) Texto(raiz, molde, _pecasDaJanela, new Vector3(xSelo, -1.38f, -2f), "Seu nome está fora do ranking (muda no site, em Minha conta).", 1.25f, Cinza, TextAlignmentOptions.Center, new Vector2(4.2f, 0.3f), false);
            else if (d.Sempre == null && d.FaltaSempre.Length > 0) Texto(raiz, molde, _pecasDaJanela, new Vector3(xSelo, -1.38f, -2f), "Para entrar no ranking: " + d.FaltaSempre + ".", 1.25f, Cinza, TextAlignmentOptions.Center, new Vector2(4.2f, 0.3f), false);

            // Direita: os códigos raros.
            Painel(raiz, _pecasDaJanela, new Vector3(2.15f, 0.25f, -1f), new Vector2(4.1f, 3.4f));
            Texto(raiz, molde, _pecasDaJanela, new Vector3(2.15f, 1.7f, -2f), "Códigos raros", 2.4f, Ouro, TextAlignmentOptions.Center, new Vector2(3.8f, 0.4f), true);
            if (d.Raros.Count > 0)
            {
                for (int i = 0; i < d.Raros.Count; i++)
                {
                    var c = d.Raros[i];
                    Etiqueta(raiz, molde, _pecasDaJanela, new Vector3(1.15f + (i % 2) * 2.0f, 1.2f - (i / 2) * 0.42f, -1.5f), new Vector2(1.85f, 0.32f),
                        c.Key + (c.Value > 1 ? " ×" + c.Value : ""), c.Key == "CRIMIM" ? new Color(0.49f, 0.23f, 0.93f) : Ouro, c.Key == "CRIMIM" ? Color.white : new Color(0.1f, 0.08f, 0f));
                }

                float yPontos = 1.2f - ((d.Raros.Count + 1) / 2) * 0.42f - 0.1f;
                Texto(raiz, molde, _pecasDaJanela, new Vector3(2.15f, yPontos, -2f), Mil(d.PontosRaros) + " pontos de raridade" + (d.PosicaoRaros is int pr ? " · " + pr + "º no ranking" : ""), 1.6f, Color.white, TextAlignmentOptions.Center, new Vector2(3.9f, 0.3f), true);
                if (d.Ultimo.Length > 0) Texto(raiz, molde, _pecasDaJanela, new Vector3(2.15f, yPontos - 0.32f, -2f), "Último: " + d.Ultimo, 1.4f, Cinza, TextAlignmentOptions.Center, new Vector2(3.9f, 0.3f), false);
            }
            else Texto(raiz, molde, _pecasDaJanela, new Vector3(2.15f, 0.9f, -2f), "Nenhum ainda. Crie salas no CRICRI BR: o código raro sai no sorteio.", 1.5f, Cinza, TextAlignmentOptions.Center, new Vector2(3.7f, 0.8f), false);
            if (d.Sorteio.Count > 0)
                Texto(raiz, molde, _pecasDaJanela, new Vector3(2.15f, -1.05f, -2f), d.Chance + " das salas nasce com " + Lista(d.Sorteio) + ".", 1.3f, Cinza, TextAlignmentOptions.Center, new Vector2(3.9f, 0.5f), false);

            // Os atalhos da aba Conta: as Estatísticas do jogo (já na aba CRICRI BR) e, no PC, a chave.
#if CRICRI_PC
            BotaoNaJanela(raiz, _pecasDaJanela, "Estatísticas", new Vector3(-1.1f, -1.76f, -2f), new Vector2(2f, 0.34f), CartaoForte, Color.white, AbrirEstatisticas, 1.4f);
            BotaoNaJanela(raiz, _pecasDaJanela, "Chave da conta", new Vector3(1.1f, -1.76f, -2f), new Vector2(2f, 0.34f), CartaoForte, Color.white, () => { FecharJanela(); PcTelaConta.Instancia?.AbrirDeFora(); }, 1.4f);
#else
            BotaoNaJanela(raiz, _pecasDaJanela, "Estatísticas", new Vector3(0f, -1.76f, -2f), new Vector2(2.2f, 0.34f), CartaoForte, Color.white, AbrirEstatisticas, 1.4f);
#endif
        }

        void AbrirEstatisticas()
        {
            FecharJanela();
            _abrirNaAbaCricri = true;
            _menu.accountStatsButton.OnClick.Invoke();
        }

        static string SemChave() =>
#if CRICRI_PC
            "Sem a chave da conta neste PC. Gere a chave em cricribr.com.br (Minha conta) e toque em \"Chave da conta\".";
#else
            "Esta conta ainda não está ligada ao CRICRI BR. Entre numa sala do CRICRI BR e aceite ligar a conta.";
#endif

        // ---------------- as Estatísticas do jogo, repaginadas ----------------

        void OlharEstatisticas()
        {
            if (_stats == null)
            {
                var t = _menu.transform.Find("StatsPopup");
                if (t == null) return;
                _stats = t.GetComponent<StatsPopup>();
                if (_stats == null) return;
            }

            if (!_stats.gameObject.activeInHierarchy) { _abaDesenhada = -1; _statsAberto = false; return; }
            if (!_statsAberto)
            {
                // abriu agora: pela janela da conta, já na aba CRICRI BR; pelo menu do jogo, na aba Jogo (como o jogo abre)
                _statsAberto = true;
                _aba = _abrirNaAbaCricri ? 2 : 0;
                _abrirNaAbaCricri = false;
            }

            if (!_statsMontado) MontarEstatisticas();
            if (_aba == 2 && _abaDesenhada != 2) Pedir(false);
            string texto = _stats.StatsText != null ? _stats.StatsText.text : "";
            if (_aba == _abaDesenhada && texto == _textoDesenhado && (_aba != 2 || _versaoDesenhada == _versaoDosDados)
                && (_aba != 3 || _rankingDesenhado == _abaDoRanking + _versaoDoRanking)) return;
            DesenharEstatisticas(texto);
        }

        void MontarEstatisticas()
        {
            _statsMontado = true;
            var raiz = _stats.transform;
            Alargar(raiz);
            var jogo = raiz.Find("GameStatsButton");
            var funcoes = raiz.Find("RoleStatsButton");
            if (jogo == null || funcoes == null) return;
            jogo.localPosition = new Vector3(-2.4f, -2.15f, jogo.localPosition.z);
            funcoes.localPosition = new Vector3(-0.8f, -2.15f, funcoes.localPosition.z);
            jogo.GetComponent<PassiveButton>()?.OnClick.AddListener((Action)(() => _aba = 0));
            funcoes.GetComponent<PassiveButton>()?.OnClick.AddListener((Action)(() => _aba = 1));
            var nosso = Instantiate(funcoes.gameObject, raiz);
            nosso.name = "CriCriBr_AbaCricriBr";
            nosso.transform.localPosition = new Vector3(0.8f, -2.15f, funcoes.localPosition.z);
            foreach (var tr in nosso.GetComponentsInChildren<TextTranslatorTMP>(true)) Destroy(tr);
            var t = nosso.GetComponentInChildren<TextMeshPro>();
            if (t != null) t.text = "CRICRI BR";
            var pb = nosso.GetComponent<PassiveButton>();
            if (pb != null)
            {
                pb.OnClick = new UnityEngine.UI.Button.ButtonClickedEvent();
                pb.OnClick.AddListener((Action)(() => { _aba = 2; Pedir(true); }));
            }

            var ranking = Instantiate(funcoes.gameObject, raiz);
            ranking.name = "CriCriBr_AbaRanking";
            ranking.transform.localPosition = new Vector3(2.4f, -2.15f, funcoes.localPosition.z);
            foreach (var tr in ranking.GetComponentsInChildren<TextTranslatorTMP>(true)) Destroy(tr);
            var tr2 = ranking.GetComponentInChildren<TextMeshPro>();
            if (tr2 != null) tr2.text = "Ranking";
            var pr = ranking.GetComponent<PassiveButton>();
            if (pr != null)
            {
                pr.OnClick = new UnityEngine.UI.Button.ButtonClickedEvent();
                pr.OnClick.AddListener((Action)(() => { _aba = 3; PedirRanking(_abaDoRanking, true); }));
            }

            // As três abas do ranking (cópias menores do botão de aba), em cima, só na aba Ranking.
            string[] ids = { "sempre", "semana", "raros" };
            string[] nomes = { "De sempre", "Da semana", "Códigos raros" };
            for (int i = 0; i < 3; i++)
            {
                var b = Instantiate(funcoes.gameObject, raiz);
                b.name = "CriCriBr_Ranking_" + ids[i];
                b.transform.localPosition = new Vector3(-1.6f + i * 1.6f, 1.98f, funcoes.localPosition.z);
                b.transform.localScale = new Vector3(1.05f, 0.85f, 1f);
                foreach (var tr in b.GetComponentsInChildren<TextTranslatorTMP>(true)) Destroy(tr);
                var tt = b.GetComponentInChildren<TextMeshPro>();
                if (tt != null) tt.text = nomes[i];
                var id = ids[i];
                var pbr = b.GetComponent<PassiveButton>();
                if (pbr != null)
                {
                    pbr.OnClick = new UnityEngine.UI.Button.ButtonClickedEvent();
                    pbr.OnClick.AddListener((Action)(() => { _abaDoRanking = id; PedirRanking(id, false); }));
                }

                b.SetActive(false);
                _subAbas.Add(b);
            }
        }

        void DesenharEstatisticas(string texto)
        {
            _abaDesenhada = _aba;
            _textoDesenhado = texto;
            _versaoDesenhada = _versaoDosDados;
            _rankingDesenhado = _abaDoRanking + _versaoDoRanking;
            Limpar(_pecasDasEstatisticas);
            var raiz = _stats.transform;
            var molde = raiz.Find("Title_TMP")?.GetComponent<TextMeshPro>();
            if (molde == null || _stats.StatsText == null) return;
            _stats.StatsText.gameObject.SetActive(false);
            var p = _pecasDasEstatisticas;
            foreach (var b in _subAbas) if (b != null) b.SetActive(_aba == 3);
            if (_aba == 0) AbaJogo(raiz, molde, p);
            else if (_aba == 1) AbaFuncoes(raiz, molde, p, texto);
            else if (_aba == 2) AbaCricriBr(raiz, molde, p);
            else AbaRanking(raiz, molde, p);
        }

        static uint E(StatID s)
        {
            try { return DataManager.Player.Stats.GetStat(s); } catch { return 0; }
        }

        static void AbaJogo(Transform raiz, TextMeshPro molde, List<GameObject> p)
        {
            var st = DataManager.Player.Stats;
            Texto(raiz, molde, p, new Vector3(0f, 2.0f, -2f), "Nível " + (st.Level + 1) + " · " + st.Xp + " / " + st.XpForNextLevel + " XP", 1.4f, Cinza, TextAlignmentOptions.Center, new Vector2(5f, 0.3f), false);
            uint vitImp = E(StatID.GameResult_ImpostorsByVote_Wins) + E(StatID.GameResult_ImpostorsByKill_Wins) + E(StatID.GameResult_ImpostorsBySabotage_Wins);
            uint vitTrip = E(StatID.GameResult_CrewmatesByVote_Wins) + E(StatID.GameResult_CrewmatesByTask_Wins);
            uint vitEsc = E(StatID.GameResult_HideAndSeek_CrewmatesByTimer_Wins) + E(StatID.GameResult_HideAndSeek_ImpostorsByKills_Wins);
            uint vitorias = vitImp + vitTrip + vitEsc;
            uint terminadas = E(StatID.GamesFinished);
            string taxa = terminadas == 0 ? "—" : (100.0 * vitorias / terminadas).ToString("0.#", CultureInfo.GetCultureInfo("pt-BR")) + "%";

            Grandes(raiz, molde, p, 1.42f,
                (Mil(E(StatID.GamesStarted)), "Partidas", Color.white),
                (Mil(vitorias), "Vitórias", Verde),
                (taxa, "Taxa de vitória", Ouro),
                (Mil(E(StatID.ImpostorKills)), "Abates", Vermelho));

            Coluna(raiz, molde, p, -2.85f, "Tripulante", Ciano, new[]
            {
                ("Partidas", Mil(E(StatID.GamesAsCrewmate))),
                ("Vitórias por voto", Mil(E(StatID.GameResult_CrewmatesByVote_Wins))),
                ("Vitórias por tarefas", Mil(E(StatID.GameResult_CrewmatesByTask_Wins))),
                ("Tarefas feitas", Mil(E(StatID.TasksCompleted))),
                ("Todas as tarefas", Mil(E(StatID.AllTasksCompleted))),
                ("Sabotagens consertadas", Mil(E(StatID.SabotagesFixed))),
                ("Corpos reportados", Mil(E(StatID.BodiesReported))),
                ("Reuniões chamadas", Mil(E(StatID.EmergenciesCalled))),
            });
            Coluna(raiz, molde, p, 0f, "Impostor", Vermelho, new[]
            {
                ("Partidas", Mil(E(StatID.GamesAsImpostor))),
                ("Vitórias", Mil(vitImp)),
                ("Por voto", Mil(E(StatID.GameResult_ImpostorsByVote_Wins))),
                ("Por abates", Mil(E(StatID.GameResult_ImpostorsByKill_Wins))),
                ("Por sabotagem", Mil(E(StatID.GameResult_ImpostorsBySabotage_Wins))),
                ("Abates", Mil(E(StatID.ImpostorKills))),
            });
            Coluna(raiz, molde, p, 2.85f, "Outros", Cinza, new[]
            {
                ("Partidas até o fim", Mil(terminadas)),
                ("Vezes morto", Mil(E(StatID.TimesMurdered))),
                ("Vezes expulso", Mil(E(StatID.TimesEjected))),
                ("Série de tripulante", Mil(E(StatID.CrewmateStreak))),
                ("Esconde: sobreviveu", Mil(E(StatID.HideAndSeek_GamesCrewmateSurvived))),
                ("Esconde: abates", Mil(E(StatID.HideAndSeek_ImpostorKills))),
                ("Esconde: vitórias", Mil(vitEsc)),
                ("Carinhos no pet", Mil(E(StatID.TimesPettedPet))),
            });
        }

        // A aba Funções lê o que o próprio jogo escreveu (todas as funções, inclusive as que vierem em atualizações) e põe em duas colunas.
        static readonly Regex Par = new Regex("<align=left>(.*?)<line-height=0>\\s*<align=right>(.*?)<line-height=1em>", RegexOptions.Singleline);
        static readonly Regex Etiquetas = new Regex("<[^>]*>");
        static readonly Regex FuncaoGanha = new Regex("^A Função (.+) ganha$");

        static void AbaFuncoes(Transform raiz, TextMeshPro molde, List<GameObject> p, string texto)
        {
            var vitorias = new List<(string, string)>();
            var outras = new List<(string, string)>();
            foreach (Match m in Par.Matches(texto))
            {
                var nome = Etiquetas.Replace(m.Groups[1].Value, "").Trim().TrimEnd(':').Trim();
                var valor = Valor(Etiquetas.Replace(m.Groups[2].Value, "").Trim());
                var f = FuncaoGanha.Match(nome);
                if (f.Success) vitorias.Add((f.Groups[1].Value, valor));
                else outras.Add((nome, valor));
            }

            if (vitorias.Count + outras.Count == 0)
            {
                Mensagem(raiz, molde, p, "Sem números de funções ainda.");
                return;
            }

            Coluna(raiz, molde, p, -2.15f, "Vitórias com cada função", Verde, vitorias.ToArray(), 4.1f, 14, 1.95f);
            Coluna(raiz, molde, p, 2.15f, "O que você fez com elas", Ciano, outras.ToArray(), 4.1f, 14, 1.95f);
        }

        static string Valor(string v)
        {
            if (double.TryParse(v.Replace(".", "").Replace(",", "."), NumberStyles.Float, CultureInfo.InvariantCulture, out var n) && n > 1e6) return "—";
            return v;
        }

        void AbaCricriBr(Transform raiz, TextMeshPro molde, List<GameObject> p)
        {
            if (!SalaApi.TemChave) { Mensagem(raiz, molde, p, SemChave()); return; }
            var d = _dados;
            if (d == null) { Mensagem(raiz, molde, p, _ultimoCodigo < 0 || _pedindo ? "Carregando seus números do CRICRI BR…" : SalaApi.Aviso(_ultimoCodigo)); return; }

            Texto(raiz, molde, p, new Vector3(-2.2f, 2.0f, -2f), d.Nick, 2.4f, Color.white, TextAlignmentOptions.Center, new Vector2(3.6f, 0.4f), true);
            BarraDeNivel(raiz, molde, p, new Vector3(1.8f, 2.0f, -1.5f), 3.6f, d.Nivel, d.Xp, d.XpDoNivel, d.XpDoProximo);
            if (!d.TemNumeros) { Mensagem(raiz, molde, p, "Jogue uma partida no CRICRI BR com a conta ligada: os números aparecem aqui."); return; }

            Grandes(raiz, molde, p, 1.22f,
                (Mil(d.Partidas), "Partidas", Color.white),
                (Mil(d.Vitorias), "Vitórias · " + d.Taxa, Verde),
                (Mil(d.Abates), "Abates", Vermelho),
                (Mil(d.Tarefas), "Tarefas", Ciano));
            Grandes(raiz, molde, p, 0.22f,
                (Posicao(d.Sempre), "Ranking de sempre", Ouro),
                (Posicao(d.Semana), "Ranking da semana", Ciano),
                (Mil(d.PontosRaros), "Pontos de raridade", Ouro),
                (Mil(d.VitoriasImp) + "/" + Mil(d.PartidasImp), "Vitórias de impostor", Vermelho));

            Texto(raiz, molde, p, new Vector3(-3.2f, -0.62f, -2f), "Códigos raros:", 1.5f, Cinza, TextAlignmentOptions.Left, new Vector2(1.6f, 0.3f), false);
            if (d.Raros.Count == 0) Texto(raiz, molde, p, new Vector3(-0.85f, -0.62f, -2f), "nenhum ainda: crie salas no CRICRI BR", 1.5f, Cinza, TextAlignmentOptions.Left, new Vector2(3.6f, 0.3f), false);
            for (int i = 0; i < d.Raros.Count && i < 4; i++)
            {
                var c = d.Raros[i];
                Etiqueta(raiz, molde, p, new Vector3(-1.85f + i * 1.75f, -0.62f, -1.5f), new Vector2(1.6f, 0.3f), c.Key + (c.Value > 1 ? " ×" + c.Value : ""),
                    c.Key == "CRIMIM" ? new Color(0.49f, 0.23f, 0.93f) : Ouro, c.Key == "CRIMIM" ? Color.white : new Color(0.1f, 0.08f, 0f));
            }

            Texto(raiz, molde, p, new Vector3(0f, -1.12f, -2f), "Mortes " + Mil(d.Mortes) + " · Expulsões " + Mil(d.Expulsoes) + (d.Tag.Length > 0 ? " · " + d.Tag : ""), 1.4f, Cinza, TextAlignmentOptions.Center, new Vector2(7.6f, 0.3f), false);
            Texto(raiz, molde, p, new Vector3(0f, -1.6f, -2f), "Números das partidas no CRICRI BR com a conta ligada · mais em cricribr.com.br", 1.2f, Cinza, TextAlignmentOptions.Center, new Vector2(7.6f, 0.3f), false);
        }

        // ---------------- o ranking (fase 3) ----------------

        sealed class Linha
        {
            public int Pos, Nivel;
            public string Nome = "", Valor = "", Extra = "", Tag = "";
            public bool Criador, Voce;
        }

        sealed class Ranking
        {
            public readonly List<Linha> Itens = new List<Linha>();
            public Linha Voce;
            public string Etag;
            public float Em;
        }

        static readonly Dictionary<string, Ranking> _rankings = new Dictionary<string, Ranking>();
        static readonly Dictionary<string, int> _codigoDoRanking = new Dictionary<string, int>();
        static int _versaoDoRanking;
        static bool _pedindoRanking;

        static void PedirRanking(string aba, bool forcar)
        {
            _versaoDoRanking++;
            if (_pedindoRanking) return;
            if (!forcar && _rankings.TryGetValue(aba, out var r0) && Time.unscaledTime - r0.Em < 60f) return;
#if PROCURAR_DE_MENTIRA
            var falso = new Ranking { Em = Time.unscaledTime };
            string[] nomes = { "Lucas", "Bia", "CriCri", "Pedro", "Malu", "Davi", "Iza", "Theo", "Lara", "Gabi", "Enzo", "Clara", "Rafa", "Nina", "Leo", "Duda", "Caio", "Mel", "Joao", "Lis" };
            for (int i = 0; i < 20; i++)
                falso.Itens.Add(new Linha { Pos = i + 1, Nome = nomes[i], Nivel = 40 - i, Valor = (aba == "raros" ? 10400 - i * 300 : 5200 - i * 180).ToString("#,0", CultureInfo.GetCultureInfo("pt-BR")) + " pts",
                    Extra = aba == "raros" ? "CRICRI · 2 códigos" : (300 - i * 7) + " partidas · " + (61 - i) + "%", Criador = i == 1 || i == 2, Tag = i < 3 ? "TOP " + (i + 1) : "", Voce = i == 2 });
            falso.Voce = falso.Itens[2];
            _rankings[aba] = falso;
            _codigoDoRanking[aba] = 200;
            _versaoDoRanking++;
#else
            _rankings.TryGetValue(aba, out var antes);
            _pedindoRanking = SalaApi.LerRota("ranking/" + aba, antes?.Etag, l =>
            {
                _pedindoRanking = false;
                _codigoDoRanking[aba] = l.Codigo;
                if (l.Corpo != null) { using (l.Corpo) _rankings[aba] = LerRanking(l.Corpo.RootElement, l.Etag); }
                else if (l.Codigo == 304 && antes != null) antes.Em = Time.unscaledTime;
                else if (l.Codigo != 304) _rankings.Remove(aba);
                _versaoDoRanking++;
            });
            if (!_pedindoRanking) _codigoDoRanking[aba] = 0;
#endif
        }

        static Ranking LerRanking(JsonElement r, string etag)
        {
            var k = new Ranking { Etag = etag, Em = Time.unscaledTime };
            if (r.TryGetProperty("itens", out var itens) && itens.ValueKind == JsonValueKind.Array)
                foreach (var i in itens.EnumerateArray())
                {
                    if (k.Itens.Count >= 20) break;
                    if (i.ValueKind == JsonValueKind.Object) k.Itens.Add(LerLinha(i));
                }
            if (r.TryGetProperty("voce", out var v) && v.ValueKind == JsonValueKind.Object) k.Voce = LerLinha(v);
            return k;
        }

        static Linha LerLinha(JsonElement i) => new Linha
        {
            Pos = Math.Max(1, Inteiro(i, "pos") ?? 1), Nivel = Inteiro(i, "nivel") ?? 0,
            Nome = Texto(i, "nome", 20), Valor = Texto(i, "valor", 20), Extra = Texto(i, "extra", 40), Tag = Texto(i, "tag", 12),
            Criador = i.TryGetProperty("criador", out var c) && c.ValueKind == JsonValueKind.True,
            Voce = i.TryGetProperty("voce", out var v) && v.ValueKind == JsonValueKind.True,
        };

        void AbaRanking(Transform raiz, TextMeshPro molde, List<GameObject> p)
        {
            foreach (var b in _subAbas)
            {
                if (b == null) continue;
                var t = b.GetComponentInChildren<TextMeshPro>();
                if (t != null) t.color = b.name.EndsWith(_abaDoRanking, StringComparison.Ordinal) ? Ouro : Color.white;
            }

            if (!SalaApi.TemChave) { Mensagem(raiz, molde, p, SemChave()); return; }
            if (!_rankings.TryGetValue(_abaDoRanking, out var r))
            {
                bool pediu = _codigoDoRanking.TryGetValue(_abaDoRanking, out var cod);
                Mensagem(raiz, molde, p, _pedindoRanking || !pediu ? "Carregando o ranking…" : SalaApi.Aviso(cod));
                return;
            }

            if (r.Itens.Count == 0) { Mensagem(raiz, molde, p, "Ninguém no ranking ainda."); return; }
            for (int i = 0; i < r.Itens.Count; i++)
            {
                float x = i < 10 ? -2.15f : 2.15f, y = 1.48f - (i % 10) * 0.29f;
                LinhaDoRanking(raiz, molde, p, new Vector3(x, y, -1.2f), r.Itens[i]);
            }

            if (r.Voce != null && r.Voce.Pos > r.Itens.Count)
                LinhaDoRanking(raiz, molde, p, new Vector3(0f, -1.62f, -1.2f), r.Voce, 8.2f);
            else if (r.Voce == null)
                Texto(raiz, molde, p, new Vector3(0f, -1.62f, -2f), _abaDoRanking == "raros" ? "Você ainda não está no ranking dos raros: crie salas no CRICRI BR." : "Você não está neste ranking (nome desligado no site ou sem partidas que contam).", 1.3f, Cinza, TextAlignmentOptions.Center, new Vector2(7.6f, 0.3f), false);
        }

        static void LinhaDoRanking(Transform raiz, TextMeshPro molde, List<GameObject> p, Vector3 pos, Linha l, float largura = 4.1f)
        {
            Caixa(raiz, p, pos, new Vector2(largura, 0.26f), l.Voce ? new Color(0.30f, 0.82f, 0.45f, 0.22f) : (l.Pos % 2 == 0 ? Cartao : CartaoForte));
            float esq = pos.x - largura / 2f;
            Color corPos = l.Pos == 1 ? Ouro : l.Pos == 2 ? Prata : l.Pos == 3 ? new Color(0.80f, 0.50f, 0.25f) : Cinza;
            float dir = pos.x + largura / 2f;
            Texto(raiz, molde, p, new Vector3(esq + 0.28f, pos.y, -2f), l.Pos + "º", 1.5f, corPos, TextAlignmentOptions.Center, new Vector2(0.45f, 0.25f), true);
            Texto(raiz, molde, p, new Vector3(esq + 0.55f + 0.78f, pos.y, -2f), l.Nome + (l.Criador ? " [CC]" : "") + (l.Tag.Length > 0 ? " · " + l.Tag : ""), 1.35f, l.Criador ? new Color(1f, 0.45f, 0.45f) : Color.white, TextAlignmentOptions.Left, new Vector2(1.55f, 0.25f), true);
            Texto(raiz, molde, p, new Vector3(dir - 1.02f - 0.57f, pos.y, -2f), l.Extra, 1.0f, Cinza, TextAlignmentOptions.Right, new Vector2(1.14f, 0.25f), false);
            Texto(raiz, molde, p, new Vector3(dir - 0.1f - 0.43f, pos.y, -2f), l.Valor.Replace(" pts", " pts"), 1.35f, Verde, TextAlignmentOptions.Right, new Vector2(0.86f, 0.25f), true);
        }

        // ---------------- as peças ----------------

        static void Grandes(Transform raiz, TextMeshPro molde, List<GameObject> p, float y, params (string Valor, string Nome, Color Cor)[] itens)
        {
            const float largura = 1.95f, vao = 0.1f;
            float inicio = -(itens.Length - 1) * (largura + vao) / 2f;
            for (int i = 0; i < itens.Length; i++)
                Cartaozinho(raiz, molde, p, new Vector3(inicio + i * (largura + vao), y, -1.5f), new Vector2(largura, 0.82f), itens[i].Valor, itens[i].Nome, itens[i].Cor);
        }

        static void Cartaozinho(Transform raiz, TextMeshPro molde, List<GameObject> p, Vector3 pos, Vector2 tam, string valor, string nome, Color cor)
        {
            Caixa(raiz, p, pos, tam, CartaoForte);
            Caixa(raiz, p, new Vector3(pos.x, pos.y + tam.y / 2f - 0.035f, pos.z - 0.05f), new Vector2(tam.x - 0.2f, 0.05f), cor);
            Texto(raiz, molde, p, new Vector3(pos.x, pos.y + 0.08f, -2f), valor, 3.4f, cor, TextAlignmentOptions.Center, new Vector2(tam.x - 0.1f, 0.42f), true);
            Texto(raiz, molde, p, new Vector3(pos.x, pos.y - 0.25f, -2f), nome, 1.25f, Cinza, TextAlignmentOptions.Center, new Vector2(tam.x - 0.1f, 0.24f), false);
        }

        static void Coluna(Transform raiz, TextMeshPro molde, List<GameObject> p, float x, string titulo, Color cor, (string, string)[] linhas, float largura = 2.7f, int max = 9, float topo = 0.85f)
        {
            const float altura = 0.235f;
            int n = Math.Min(linhas.Length, max);
            float alturaDoPainel = 0.42f + n * altura + 0.12f;
            Painel(raiz, p, new Vector3(x, topo - alturaDoPainel / 2f + 0.21f, -1f), new Vector2(largura, alturaDoPainel));
            Texto(raiz, molde, p, new Vector3(x, topo, -2f), titulo, 1.7f, cor, TextAlignmentOptions.Center, new Vector2(largura - 0.2f, 0.3f), true);
            for (int i = 0; i < n; i++)
            {
                float y = topo - 0.36f - i * altura;
                if (i % 2 == 0) Caixa(raiz, p, new Vector3(x, y, -1.2f), new Vector2(largura - 0.16f, altura - 0.02f), new Color(1f, 1f, 1f, 0.04f));
                Texto(raiz, molde, p, new Vector3(x - 0.04f, y, -2f), linhas[i].Item1, 1.3f, Cinza, TextAlignmentOptions.Left, new Vector2(largura - 0.3f, altura), false);
                Texto(raiz, molde, p, new Vector3(x + 0.04f, y, -2f), linhas[i].Item2, 1.4f, Color.white, TextAlignmentOptions.Right, new Vector2(largura - 0.3f, altura), true);
            }
        }

        static void BarraDeNivel(Transform raiz, TextMeshPro molde, List<GameObject> p, Vector3 pos, float largura, int nivel, int xp, int doNivel, int doProximo)
        {
            float parte = doProximo > doNivel ? Mathf.Clamp01((xp - doNivel) / (float)(doProximo - doNivel)) : 0f;
            Texto(raiz, molde, p, new Vector3(pos.x, pos.y + 0.2f, -2f), "Nível " + nivel + " · " + Mil(xp) + " XP", 1.6f, Color.white, TextAlignmentOptions.Center, new Vector2(largura, 0.3f), true);
            Caixa(raiz, p, new Vector3(pos.x, pos.y - 0.08f, pos.z), new Vector2(largura, 0.14f), new Color(1f, 1f, 1f, 0.12f));
            if (parte > 0.01f)
                Caixa(raiz, p, new Vector3(pos.x - largura / 2f + largura * parte / 2f, pos.y - 0.08f, pos.z - 0.05f), new Vector2(Mathf.Max(0.14f, largura * parte), 0.14f), Verde);
        }

        static void Painel(Transform raiz, List<GameObject> p, Vector3 pos, Vector2 tam) => Caixa(raiz, p, pos, tam, Cartao);

        static void Etiqueta(Transform raiz, TextMeshPro molde, List<GameObject> p, Vector3 pos, Vector2 tam, string texto, Color fundo, Color letra)
        {
            Caixa(raiz, p, pos, tam, fundo);
            Texto(raiz, molde, p, new Vector3(pos.x, pos.y, -2f), texto, 1.4f, letra, TextAlignmentOptions.Center, new Vector2(tam.x - 0.1f, tam.y), true);
        }

        static void Mensagem(Transform raiz, TextMeshPro molde, List<GameObject> p, string texto) =>
            Texto(raiz, molde, p, new Vector3(0f, 0.2f, -2f), texto, 1.9f, Cinza, TextAlignmentOptions.Center, new Vector2(6.5f, 1.4f), false);

        static void Caixa(Transform raiz, List<GameObject> p, Vector3 pos, Vector2 tam, Color cor)
        {
            var go = new GameObject("CriCriBr_Caixa");
            go.layer = raiz.gameObject.layer;
            go.transform.SetParent(raiz, false);
            go.transform.localPosition = pos;
            var sr = go.AddComponent<SpriteRenderer>();
            sr.sprite = ProcurarCricriBr.Pilula();
            sr.drawMode = SpriteDrawMode.Sliced;
            sr.size = tam;
            sr.color = cor;
            p.Add(go);
        }

        static TextMeshPro Texto(Transform raiz, TextMeshPro molde, List<GameObject> p, Vector3 pos, string texto, float tam, Color cor, TextAlignmentOptions alin, Vector2 caixa, bool forte)
        {
            var go = Instantiate(molde.gameObject, raiz);
            go.name = "CriCriBr_Texto";
            foreach (var tr in go.GetComponentsInChildren<TextTranslatorTMP>(true)) Destroy(tr);
            go.transform.localPosition = pos;
            go.transform.localScale = Vector3.one;
            var t = go.GetComponent<TextMeshPro>();
            var fonte = Fonte(molde);
            if (fonte != null && t.font != fonte) { t.font = fonte; t.fontSharedMaterial = fonte.material; }
            t.text = texto;
            t.fontSize = tam;
            t.enableAutoSizing = true;
            t.fontSizeMax = tam;
            t.fontSizeMin = tam * 0.5f;
            t.color = cor;
            t.alignment = alin;
            t.fontStyle = forte ? FontStyles.Bold : FontStyles.Normal;
            t.enableWordWrapping = caixa.y > 0.45f;
            t.rectTransform.sizeDelta = caixa;
            p.Add(go);
            return t;
        }

        // A fonte do resto do menu (Barlow, a mesma da lista de salas e da barra de cima) em vez da LiberationSans da janela velha.
        static TMP_FontAsset Fonte(TextMeshPro molde)
        {
            if (_fonte != null) return _fonte;
            foreach (var t in FindObjectsOfType<TextMeshPro>())
                if (t != null && t.font != null && t.font.name.StartsWith("Barlow-SemiBold", StringComparison.Ordinal)) { _fonte = t.font; break; }
            if (_fonte == null)
                foreach (var t in FindObjectsOfType<TextMeshPro>())
                    if (t != null && t.font != null && t.font.name.StartsWith("Barlow", StringComparison.Ordinal)) { _fonte = t.font; break; }
            return _fonte != null ? _fonte : molde.font;
        }

        static void Limpar(List<GameObject> p)
        {
            foreach (var go in p) if (go != null) Destroy(go);
            p.Clear();
        }

        static string Mil(long n) => n.ToString("#,0", CultureInfo.GetCultureInfo("pt-BR"));

        static string Posicao(int? p) => p is int n ? n + "º" : "—";

        static string Lista(List<string> itens) => itens.Count <= 1 ? string.Concat(itens) : string.Join(", ", itens.GetRange(0, itens.Count - 1)) + " ou " + itens[itens.Count - 1];
    }
}
