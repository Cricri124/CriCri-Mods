using System;
using System.Collections.Generic;
using System.Net;
using System.Net.Http;
using System.Text.Json;
using System.Threading.Tasks;
using TMPro;
using UnityEngine;

namespace CriCriMods.Servidor
{
    // (13/11/2026, o CriCri: "o salas abertas do site no PROCURAR do jogo, com o mesmo sistema de recomendar as salas") Na região
    // CRICRI BR, a lista do PROCURAR ganha o que o site mostra:
    //  - a ORDEM já vem do servidor (a mesma do site: ultra raro/limitado, fixada, com criador de conteúdo, raro, o resto);
    //  - a ficha da sala troca as duas etiquetas do jogo: no lugar da velocidade, a vermelha "2 Criadores de Conteúdo"
    //    (ou a azul "FIXADA"); no lugar das funções, o código raro no estilo do site, "CRIMIM · 0,01%" (dourado no raro, roxo no
    //    ultra raro, laranja no limitado);
    //  - a ficha ganha moldura na cor dela, e quanto mais raro mais efeito: o limitado pulsa, o ultra raro pulsa e tem um brilho
    //    passando;
    //  - o MAIS... mostra embaixo das definições do jogo as do CRICRI BR (os mods da sala, quantos criadores, o código).
    // Os dados vêm de GET /api/mod/salas (com a chave, como as outras rotas), de 10 em 10 s e só com a tela PROCURAR aberta. Sem a
    // chave, sem resposta ou em outra região, a tela fica exatamente como o jogo a monta (só a ordem do servidor continua).
    // Regra do Android (ver Plugin.cs): nada de gancho do Harmony em método do jogo; este componente olha a tela 5 vezes por segundo
    // e só mexe numa ficha quando a sala dela muda. Tudo o que vem do servidor passa pelo TextoPuro antes de virar texto.
    internal sealed class ProcurarCricriBr : MonoBehaviour
    {
        public ProcurarCricriBr(IntPtr ptr) : base(ptr) { }

        static BepInEx.Logging.ManualLogSource Log => Plugin.Registro;

        // ---------------- os dados de cada sala ----------------

        sealed class Sala
        {
            public int Faixa = 4, Criadores, Xp = 1;
            public bool Fixada;
            public string Nivel, Codigo, Chance;                       // o destaque: "ultra" | "limitado" | "raro", "CRIMIM", "0,01%"
            public readonly List<KeyValuePair<string, bool>> Mods = new List<KeyValuePair<string, bool>>();
        }

        static Dictionary<int, Sala> _salas = new Dictionary<int, Sala>();
        static int _versao;                                          // muda quando chega uma lista nova
        static string _etag;
        static bool _pedindo;
        static float _proxima;
        static float _intervalo = 10f;
        static bool _avisouErro;

        // ---------------- as cores (as do site, site.css) ----------------

        static readonly Color Vermelho = Cor(0xD9, 0x24, 0x29);       // --marca: criador de conteúdo
        static readonly Color Ouro = Cor(0xF5, 0xC5, 0x18);           // --ouro: raro
        static readonly Color SobreOuro = Cor(0x1A, 0x14, 0x00);      // --sobre-medalha
        static readonly Color Roxo = Cor(0x7C, 0x3A, 0xED);           // --ultra (tema escuro): ultra raro
        static readonly Color Laranja = Cor(0xF9, 0x73, 0x16);        // limitado (o site não tem: laranja de "edição limitada")
        static readonly Color SobreLaranja = Cor(0x1A, 0x0A, 0x00);
        static readonly Color AzulFundo = Cor(0x12, 0x21, 0x3A);      // --info-fundo (escuro): fixada
        static readonly Color AzulTexto = Cor(0x6C, 0xB0, 0xFF);      // --info (escuro)

        static Color Cor(int r, int g, int b) => new Color(r / 255f, g / 255f, b / 255f, 1f);

        // ---------------- a ficha de cada sala na tela ----------------

        sealed class Ficha
        {
            public int Id = int.MinValue, Versao = -1;
            public bool Mexida;
            public SpriteRenderer Fundo1, Fundo2;
            public Sprite Sprite1, Sprite2;
            public Color CorFundo1, CorFundo2, CorTexto1, CorTexto2;
            public bool Auto1, Auto2;
            public float Tam1, Tam2;
            public string Escrito1, Escrito2;
            public GameObject Moldura, Brilho, Faixa;
            public int Efeito;                                       // 0 nada, 1 pulsa, 2 pulsa e brilho passando
            public Color CorDoEfeito;
        }

        static readonly Dictionary<IntPtr, Ficha> _fichas = new Dictionary<IntPtr, Ficha>();
        float _olhar;

        void Update()
        {
            try { Passo(); }
            catch (Exception e)
            {
                if (_avisouErro) return;
                _avisouErro = true;
                Log.LogWarning("[procurar] " + e.GetType().Name + ": " + e.Message);
            }
        }

        void Passo()
        {
            if (!DestroyableSingleton<FindAGameManager>.InstanceExists)
            {
                if (_fichas.Count > 0) { _fichas.Clear(); _mais = null; }
                return;
            }

            var tela = DestroyableSingleton<FindAGameManager>.Instance;
            bool aqui = NaRegiao();
            if (aqui && !_pedindo && Time.unscaledTime >= _proxima) Pedir(tela);
            if (Time.unscaledTime >= _olhar)
            {
                _olhar = Time.unscaledTime + 0.2f;
                Decorar(tela, aqui);
                OlharMais(tela, aqui);
            }

            Animar();
        }

        static bool NaRegiao()
        {
            if (!DestroyableSingleton<ServerManager>.InstanceExists) return false;
            var r = DestroyableSingleton<ServerManager>.Instance.CurrentRegion;
            return r != null && r.Name == Regiao.Nome;
        }

        // ---------------- pedir ao servidor ----------------

        void Pedir(FindAGameManager tela)
        {
            _proxima = Time.unscaledTime + _intervalo;
#if PROCURAR_DE_MENTIRA
            Mentira(tela);
            if (_salas.Count == 0) _proxima = Time.unscaledTime + 1f;
#else
            var cliente = SalaApi.ClienteSeTiver();
            if (cliente == null || SalaApi.Esperando) return;
#pragma warning disable CS0162   // no celular PausaDaRecusa é a constante "false"
            if (SalaApi.PausaDaRecusa) return;
#pragma warning restore CS0162
            _pedindo = true;
            string usada = SalaApi.ChaveDeAgora, etag = _etag;
            Task.Run(async () =>
            {
                int codigo = 0;
                string novaEtag = null;
                Dictionary<int, Sala> novas = null;
                int proxima = 0;
                try
                {
                    using var pedido = new HttpRequestMessage(HttpMethod.Get, SalaApi.Site + "/api/mod/salas");
                    if (!string.IsNullOrEmpty(etag)) pedido.Headers.TryAddWithoutValidation("If-None-Match", etag);
                    using var r = await cliente.SendAsync(pedido).ConfigureAwait(false);
                    codigo = (int)r.StatusCode;
                    novaEtag = r.Headers.ETag?.ToString();
                    SalaApi.EsperarSePedir(r);
                    if (r.StatusCode == HttpStatusCode.OK)
                    {
                        using var doc = JsonDocument.Parse(await r.Content.ReadAsStringAsync().ConfigureAwait(false));
                        novas = Ler(doc.RootElement, out proxima);
                    }
                }
                catch { codigo = 0; }

                SalaApi.Respostas.Enqueue(() =>
                {
                    _pedindo = false;
                    SalaApi.Recusada(codigo, usada);
                    if (novas != null)
                    {
                        _salas = novas;
                        _etag = novaEtag;
                        _versao++;
                        if (proxima >= 5 && proxima <= 120) _intervalo = proxima;
                    }
                    else if (codigo != 304 && codigo != 200 && _salas.Count > 0)
                    {
                        // Sem resposta boa (sem conexão, chave recusada): a tela volta a ser a do jogo, sem etiqueta velha.
                        _salas = new Dictionary<int, Sala>();
                        _etag = null;
                        _versao++;
                    }
                });
            });
#endif
        }

        // A resposta, lida fora da linha do jogo. Campo estranho ou faltando = a sala fica sem enfeite (nunca uma tela quebrada).
        static Dictionary<int, Sala> Ler(JsonElement raiz, out int proxima)
        {
            proxima = raiz.TryGetProperty("proximaEmSeg", out var p) && p.ValueKind == JsonValueKind.Number && p.TryGetInt32(out var pi) ? pi : 0;
            var r = new Dictionary<int, Sala>();
            if (!raiz.TryGetProperty("salas", out var lista) || lista.ValueKind != JsonValueKind.Array) return r;
            foreach (var s in lista.EnumerateArray())
            {
                if (r.Count >= 300) break;
                if (s.ValueKind != JsonValueKind.Object || !s.TryGetProperty("id", out var idj) || !idj.TryGetInt32(out var id)) continue;
                var sala = new Sala
                {
                    Faixa = Inteiro(s, "faixa", 4),
                    Criadores = Math.Max(0, Math.Min(99, Inteiro(s, "criadores", 0))),
                    Fixada = s.TryGetProperty("fixada", out var fx) && fx.ValueKind == JsonValueKind.True,
                };
                if (s.TryGetProperty("destaque", out var d) && d.ValueKind == JsonValueKind.Object)
                {
                    var nivel = Texto(d, "nivel", 10);
                    sala.Nivel = nivel is "ultra" or "limitado" or "raro" ? nivel : null;
                    sala.Codigo = Texto(d, "codigo", 6).ToUpperInvariant();
                    sala.Chance = Texto(d, "texto", 12);
                    sala.Xp = Math.Max(1, Math.Min(100, Inteiro(d, "xp", 1)));
                    if (sala.Codigo.Length == 0) sala.Nivel = null;
                }

                if (s.TryGetProperty("mods", out var mods) && mods.ValueKind == JsonValueKind.Array)
                    foreach (var m in mods.EnumerateArray())
                    {
                        if (sala.Mods.Count >= 4 || m.ValueKind != JsonValueKind.Object) break;
                        var nome = Texto(m, "nome", 24);
                        if (nome.Length > 0) sala.Mods.Add(new KeyValuePair<string, bool>(nome, m.TryGetProperty("ligado", out var l) && l.ValueKind == JsonValueKind.True));
                    }

                r[id] = sala;
            }

            return r;
        }

        static int Inteiro(JsonElement o, string nome, int padrao) =>
            o.TryGetProperty(nome, out var v) && v.ValueKind == JsonValueKind.Number && v.TryGetInt32(out var i) ? i : padrao;

        static string Texto(JsonElement o, string nome, int max) =>
            o.TryGetProperty(nome, out var v) && v.ValueKind == JsonValueKind.String ? TextoPuro.De(v.GetString(), max) : "";

#if PROCURAR_DE_MENTIRA
        // Só no build de teste: salas de mentira em cima da lista de verdade, para ver as etiquetas antes de o servidor ter a rota.
        static void Mentira(FindAGameManager tela)
        {
            var novas = new Dictionary<int, Sala>();
            int n = 0;
            foreach (var c in tela.gameContainers)
            {
                if (c == null || !c.gameObject.activeInHierarchy) continue;
                var s = new Sala();
                switch (n++)
                {
                    case 0: s.Faixa = 0; s.Criadores = 2; s.Nivel = "ultra"; s.Codigo = "CRIMIM"; s.Chance = "0,01%"; s.Xp = 10; break;
                    case 1: s.Faixa = 0; s.Nivel = "limitado"; s.Codigo = "NATALE"; s.Chance = "3%"; break;
                    case 2: s.Faixa = 2; s.Criadores = 1; s.Nivel = "raro"; s.Codigo = "CRICRI"; s.Chance = "1%"; break;
                    case 3: s.Faixa = 1; s.Fixada = true; break;
                    default: break;
                }

                s.Mods.Add(new KeyValuePair<string, bool>("Chat dos impostores", n % 2 == 1));
                novas[c.gameListing.GameId] = s;
            }

            _salas = novas;
            _versao++;
        }
#endif

        // ---------------- a ficha da sala ----------------

        static void Decorar(FindAGameManager tela, bool aqui)
        {
            var lista = tela.gameContainers;
            if (lista == null) return;
            foreach (var c in lista)
            {
                if (c == null) continue;
                if (!_fichas.TryGetValue(c.Pointer, out var f))
                {
                    f = Guardar(c);
                    if (f == null) continue;
                    _fichas[c.Pointer] = f;
                }

                if (!c.gameObject.activeInHierarchy) continue;
                int id = c.gameListing.GameId;
                Sala s = aqui && _salas.TryGetValue(id, out var x) ? x : null;

                // O jogo reescreve as etiquetas quando a ficha recebe outra sala; aí o que escrevemos sumiu e precisa voltar.
                bool apagada = f.Mexida && (c.tag1.text != f.Escrito1 || c.tag2.text != f.Escrito2);
                if (f.Id == id && f.Versao == _versao && !apagada) continue;
                if (f.Mexida && !apagada) Desfazer(c, f, reescrever: true);
                else if (f.Mexida) Desfazer(c, f, reescrever: false);
                f.Id = id;
                f.Versao = _versao;
                if (s != null) Aplicar(c, f, s);
            }
        }

        static Ficha Guardar(GameContainer c)
        {
            if (c.tag1 == null || c.tag2 == null) return null;
            var f = new Ficha
            {
                Fundo1 = c.tag1.transform.parent != null ? c.tag1.transform.parent.GetComponent<SpriteRenderer>() : null,
                Fundo2 = c.tag2.transform.parent != null ? c.tag2.transform.parent.GetComponent<SpriteRenderer>() : null,
                CorTexto1 = c.tag1.color, CorTexto2 = c.tag2.color,
                Auto1 = c.tag1.enableAutoSizing, Auto2 = c.tag2.enableAutoSizing,
                Tam1 = c.tag1.fontSize, Tam2 = c.tag2.fontSize,
            };
            if (f.Fundo1 != null) { f.Sprite1 = f.Fundo1.sprite; f.CorFundo1 = f.Fundo1.color; }
            if (f.Fundo2 != null) { f.Sprite2 = f.Fundo2.sprite; f.CorFundo2 = f.Fundo2.color; }
            return f;
        }

        // Volta a ficha ao que o jogo montou. reescrever: as etiquetas ainda têm o nosso texto, o jogo escreve as dele de novo.
        static void Desfazer(GameContainer c, Ficha f, bool reescrever)
        {
            if (f.Fundo1 != null) { f.Fundo1.sprite = f.Sprite1; f.Fundo1.color = f.CorFundo1; }
            if (f.Fundo2 != null) { f.Fundo2.sprite = f.Sprite2; f.Fundo2.color = f.CorFundo2; }
            c.tag1.color = f.CorTexto1; c.tag2.color = f.CorTexto2;
            c.tag1.enableAutoSizing = f.Auto1; c.tag2.enableAutoSizing = f.Auto2;
            c.tag1.fontSize = f.Tam1; c.tag2.fontSize = f.Tam2;
            if (f.Moldura != null) Destroy(f.Moldura);
            if (f.Brilho != null) Destroy(f.Brilho);
            if (f.Faixa != null) Destroy(f.Faixa);
            f.Moldura = f.Brilho = f.Faixa = null;
            f.Efeito = 0;
            f.Mexida = false;
            if (reescrever) c.SetupGameInfo();
        }

        static void Aplicar(GameContainer c, Ficha f, Sala s)
        {
            bool mexeu = false;
            if (s.Criadores > 0)
            {
                Etiqueta(c.tag1, f.Fundo1, s.Criadores == 1 ? "1 Criador de Conteúdo" : s.Criadores + " Criadores de Conteúdo", Vermelho, Color.white, f.Tam1);
                mexeu = true;
            }
            else if (s.Fixada)
            {
                Etiqueta(c.tag1, f.Fundo1, "FIXADA", AzulFundo, AzulTexto, f.Tam1);
                mexeu = true;
            }

            if (s.Nivel != null)
            {
                Etiqueta(c.tag2, f.Fundo2, s.Codigo + " · " + s.Chance, CorDoNivel(s.Nivel), LetraDoNivel(s.Nivel), f.Tam2);
                mexeu = true;
            }

            // A moldura na cor da faixa; o efeito cresce com a raridade.
            Color? moldura = s.Nivel == "ultra" ? Roxo : s.Nivel == "limitado" ? Laranja : s.Fixada ? AzulTexto : s.Criadores > 0 ? Vermelho : s.Nivel == "raro" ? Ouro : (Color?)null;
            if (moldura != null)
            {
                var borda = c.transform.Find("Container/BorderBackground");
                if (borda != null)
                {
                    var bsr = borda.GetComponent<SpriteRenderer>();
                    Vector2 tam = bsr != null && bsr.drawMode != SpriteDrawMode.Simple ? bsr.size : new Vector2(9.6f, 0.7f);
                    f.Moldura = Pedaco("CriCriBrMoldura", borda.parent, new Vector3(borda.localPosition.x, borda.localPosition.y, borda.localPosition.z - 0.05f),
                        Moldura(), tam + new Vector2(0.09f, 0.09f), moldura.Value);
                    f.Efeito = s.Nivel == "ultra" ? 2 : s.Nivel == "limitado" ? 1 : 0;
                    f.CorDoEfeito = moldura.Value;
                    if (f.Efeito > 0)
                        f.Brilho = Pedaco("CriCriBrBrilho", borda.parent, new Vector3(borda.localPosition.x, borda.localPosition.y, borda.localPosition.z + 0.05f),
                            Brilho(), tam + new Vector2(0.5f, 0.42f), new Color(moldura.Value.r, moldura.Value.g, moldura.Value.b, 0.5f));
                    if (f.Efeito > 1)
                    {
                        f.Faixa = Pedaco("CriCriBrFaixa", borda.parent, new Vector3(0f, borda.localPosition.y, 0.15f), Faixa(), new Vector2(0.9f, tam.y), new Color(1f, 1f, 1f, 0.35f), fatiado: false);
                        var fsr = f.Faixa.GetComponent<SpriteRenderer>();
                        fsr.maskInteraction = SpriteMaskInteraction.VisibleInsideMask;
                    }

                    mexeu = true;
                }
            }

            f.Mexida = mexeu;
            f.Escrito1 = c.tag1.text;
            f.Escrito2 = c.tag2.text;
        }

        static void Etiqueta(TextMeshPro t, SpriteRenderer fundo, string texto, Color corFundo, Color corTexto, float tamanho)
        {
            t.text = texto;
            t.color = corTexto;
            t.enableAutoSizing = true;
            t.fontSizeMax = tamanho;
            t.fontSizeMin = tamanho * 0.55f;
            if (fundo != null)
            {
                fundo.sprite = Pilula();
                fundo.color = corFundo;
            }
        }

        static GameObject Pedaco(string nome, Transform pai, Vector3 pos, Sprite sprite, Vector2 tam, Color cor, bool fatiado = true)
        {
            var go = new GameObject(nome);
            go.layer = pai.gameObject.layer;
            go.transform.SetParent(pai, false);
            go.transform.localPosition = pos;
            var sr = go.AddComponent<SpriteRenderer>();
            sr.sprite = sprite;
            sr.color = cor;
            if (fatiado) { sr.drawMode = SpriteDrawMode.Sliced; sr.size = tam; }
            else go.transform.localScale = new Vector3(tam.x / (sprite.rect.width / 100f), tam.y / (sprite.rect.height / 100f), 1f);
            return go;
        }

        // O pulso do limitado e do ultra raro, e o brilho que passa no ultra raro.
        static void Animar()
        {
            float t = Time.unscaledTime;
            foreach (var f in _fichas.Values)
            {
                if (f.Efeito == 0) continue;
                if (f.Brilho != null)
                {
                    var sr = f.Brilho.GetComponent<SpriteRenderer>();
                    float a = (f.Efeito > 1 ? 0.45f : 0.3f) + (f.Efeito > 1 ? 0.35f : 0.25f) * Mathf.Sin(t * (f.Efeito > 1 ? 4.2f : 2.6f));
                    sr.color = new Color(f.CorDoEfeito.r, f.CorDoEfeito.g, f.CorDoEfeito.b, Mathf.Clamp01(a));
                }

                if (f.Faixa != null)
                {
                    float ciclo = (t % 2.6f) / 2.6f;
                    var p = f.Faixa.transform.localPosition;
                    f.Faixa.transform.localPosition = new Vector3(Mathf.Lerp(-5.2f, 5.2f, ciclo), p.y, p.z);
                }
            }
        }

        // ---------------- o MAIS... ----------------

        sealed class Mais
        {
            public int Id = int.MinValue, Versao = -1;
            public readonly List<GameObject> Pecas = new List<GameObject>();
            public Transform Entrar;
            public Vector3 EntrarAntes;
        }

        static Mais _mais;

        static void OlharMais(FindAGameManager tela, bool aqui)
        {
            var popup = tela.findGameMoreInfoPopUp;
            if (popup == null) return;
            bool aberto = popup.gameObject.activeInHierarchy;
            int id = aberto ? popup.gameListing.GameId : int.MinValue;
            Sala s = aberto && aqui && _salas.TryGetValue(id, out var x) ? x : null;
            if (_mais != null && _mais.Id == id && _mais.Versao == _versao && (s == null) == (_mais.Pecas.Count == 0)) return;
            LimparMais();
            _mais = new Mais { Id = id, Versao = _versao };
            if (s != null) MontarMais(tela, popup, s);
        }

        static void LimparMais()
        {
            if (_mais == null) return;
            foreach (var p in _mais.Pecas) if (p != null) Destroy(p);
            _mais.Pecas.Clear();
            if (_mais.Entrar != null) _mais.Entrar.localPosition = _mais.EntrarAntes;
            _mais = null;
        }

        // Embaixo das definições do jogo, numa faixa só (a janela não cresce):
        //  - o título "CRICRI BR" (cópia do "Definições do jogo") com, ao lado, as MESMAS etiquetas da ficha da sala: o código raro e
        //    os criadores de conteúdo (ou a FIXADA);
        //  - uma linha da grade do jogo com os mods da sala (o chat dos impostores) e, no ultra raro, o bônus de XP.
        // O botão de entrar desce um pouco, sem passar da borda.
        static void MontarMais(FindAGameManager tela, FindGameMoreInfoPopup popup, Sala s)
        {
            var raiz = popup.transform;
            var titulo = raiz.Find("TitleSettings");
            var molde = raiz.Find("ClassicFilters/FiltersRoles");
            var grade = raiz.Find("ClassicFilters");
            if (titulo == null || molde == null || grade == null) return;

            var etiquetas = new List<(string Texto, Color Fundo, Color Letra)>();
            if (s.Nivel != null) etiquetas.Add((s.Codigo + " · " + s.Chance, CorDoNivel(s.Nivel), LetraDoNivel(s.Nivel)));
            if (s.Criadores > 0) etiquetas.Add((s.Criadores == 1 ? "1 Criador de Conteúdo" : s.Criadores + " Criadores de Conteúdo", Vermelho, Color.white));
            if (s.Fixada && etiquetas.Count < 2) etiquetas.Add(("FIXADA", AzulFundo, AzulTexto));

            var itens = new List<KeyValuePair<string, string>>();
            foreach (var m in s.Mods) itens.Add(new KeyValuePair<string, string>(m.Key, m.Value ? "Sim" : "Não"));
            if (s.Nivel == "ultra" && s.Xp > 1) itens.Add(new KeyValuePair<string, string>("Bônus de XP", s.Xp + "×"));
            if (itens.Count > 2) itens.RemoveRange(2, itens.Count - 2);
            if (etiquetas.Count == 0 && itens.Count == 0) return;

            var mais = _mais;
            const float yTitulo = -0.8f, yLinha = -1.1f;
            var t = Instantiate(titulo.gameObject, raiz);
            t.name = "CriCriBrTitulo";
            t.transform.localPosition = new Vector3(titulo.localPosition.x, yTitulo, titulo.localPosition.z);
            Traduzivel(t);
            var tt = t.GetComponentInChildren<TextMeshPro>();
            if (tt != null) tt.text = "CRICRI BR";
            mais.Pecas.Add(t);

            // As etiquetas: cópia da etiqueta da ficha (mesma fonte e tamanho), com o nosso fundo.
            Transform moldeDaEtiqueta = null;
            foreach (var c in tela.gameContainers)
                if (c != null && c.tag2 != null && c.tag2.transform.parent != null) { moldeDaEtiqueta = c.tag2.transform.parent; break; }
            if (moldeDaEtiqueta != null)
                for (int i = 0; i < etiquetas.Count; i++)
                {
                    var e = Instantiate(moldeDaEtiqueta.gameObject, raiz);
                    e.name = "CriCriBrEtiqueta" + i;
                    e.transform.localPosition = new Vector3(0.95f + i * 1.65f, yTitulo, titulo.localPosition.z);
                    var tm = e.GetComponentInChildren<TextMeshPro>();
                    if (tm != null) Etiqueta(tm, e.GetComponent<SpriteRenderer>(), etiquetas[i].Texto, etiquetas[i].Fundo, etiquetas[i].Letra, tm.fontSize);
                    mais.Pecas.Add(e);
                }

            float xEsq = grade.localPosition.x - 2.7f, xDir = grade.localPosition.x - 0.4f;
            for (int i = 0; i < itens.Count; i++)
            {
                var item = Instantiate(molde.gameObject, raiz);
                item.name = "CriCriBrItem" + i;
                item.transform.localPosition = new Vector3(i == 0 ? xEsq : xDir, yLinha, grade.localPosition.z + molde.localPosition.z);
                Traduzivel(item);
                var nome = item.transform.Find("Text")?.GetComponent<TextMeshPro>();
                var valor = item.transform.Find("Text2")?.GetComponent<TextMeshPro>();
                if (nome != null) { nome.text = itens[i].Key; nome.enableAutoSizing = true; nome.fontSizeMax = nome.fontSize; nome.fontSizeMin = nome.fontSize * 0.6f; }
                if (valor != null) valor.text = itens[i].Value;
                mais.Pecas.Add(item);
            }

            var entrar = raiz.Find("Join Game");
            if (entrar != null)
            {
                mais.Entrar = entrar;
                mais.EntrarAntes = entrar.localPosition;
                entrar.localPosition = new Vector3(entrar.localPosition.x, Mathf.Min(entrar.localPosition.y, -1.6f), entrar.localPosition.z);
            }
        }

        static Color CorDoNivel(string nivel) => nivel == "ultra" ? Roxo : nivel == "limitado" ? Laranja : Ouro;

        static Color LetraDoNivel(string nivel) => nivel == "ultra" ? Color.white : nivel == "limitado" ? SobreLaranja : SobreOuro;

        // A cópia de um texto do jogo traz o tradutor dele, que trocaria o nosso texto pelo original ao mudar de idioma.
        static void Traduzivel(GameObject go)
        {
            foreach (var tr in go.GetComponentsInChildren<TextTranslatorTMP>(true)) Destroy(tr);
        }

        // ---------------- os desenhos (feitos uma vez) ----------------

        static Sprite _pilula, _moldura, _brilho, _faixa;

        // Retângulo de cantos redondos, branco (a cor vem do SpriteRenderer), fatiado para esticar sem deformar os cantos.
        internal static Sprite Pilula() => _pilula != null ? _pilula : _pilula = Arredondado(48, 18, 0, 20);

        // Só a borda (miolo vazio), para a moldura da ficha.
        static Sprite Moldura() => _moldura != null ? _moldura : _moldura = Arredondado(48, 16, 5, 18);

        static Sprite Arredondado(int n, float raio, float espessura, int corte)
        {
            var tx = new Texture2D(n, n, TextureFormat.RGBA32, false) { hideFlags = HideFlags.HideAndDontSave, wrapMode = TextureWrapMode.Clamp };
            var px = new Color32[n * n];
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++)
                {
                    float d = DistanciaAoRetangulo(x + 0.5f, y + 0.5f, n, raio);   // <0 dentro
                    float fora = Mathf.Clamp01(0.5f - d);
                    float dentro = espessura <= 0 ? 1f : Mathf.Clamp01(d + espessura + 0.5f);
                    byte a = (byte)(255f * fora * dentro);
                    px[y * n + x] = new Color32(255, 255, 255, a);
                }

            tx.SetPixels32(px);
            tx.Apply(false, true);
            var sp = Sprite.Create(tx, new Rect(0, 0, n, n), new Vector2(0.5f, 0.5f), 100f, 0, SpriteMeshType.FullRect, new Vector4(corte, corte, corte, corte));
            sp.hideFlags = HideFlags.HideAndDontSave;
            return sp;
        }

        static float DistanciaAoRetangulo(float x, float y, int n, float raio)
        {
            float cx = Mathf.Abs(x - n / 2f) - (n / 2f - raio);
            float cy = Mathf.Abs(y - n / 2f) - (n / 2f - raio);
            float fora = new Vector2(Mathf.Max(cx, 0f), Mathf.Max(cy, 0f)).magnitude;
            return fora + Mathf.Min(Mathf.Max(cx, cy), 0f) - raio;
        }

        // O brilho em volta da ficha: transparente no meio e na ponta, forte perto da borda.
        static Sprite Brilho()
        {
            if (_brilho != null) return _brilho;
            const int n = 64;
            var tx = new Texture2D(n, n, TextureFormat.RGBA32, false) { hideFlags = HideFlags.HideAndDontSave, wrapMode = TextureWrapMode.Clamp };
            var px = new Color32[n * n];
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++)
                {
                    float d = DistanciaAoRetangulo(x + 0.5f, y + 0.5f, n, 24f);
                    float a = d > 0 ? 0f : Mathf.Clamp01(1f + d / 22f) * Mathf.Clamp01(-d / 3f);
                    px[y * n + x] = new Color32(255, 255, 255, (byte)(255f * a * a));
                }

            tx.SetPixels32(px);
            tx.Apply(false, true);
            _brilho = Sprite.Create(tx, new Rect(0, 0, n, n), new Vector2(0.5f, 0.5f), 100f, 0, SpriteMeshType.FullRect, new Vector4(28, 28, 28, 28));
            _brilho.hideFlags = HideFlags.HideAndDontSave;
            return _brilho;
        }

        // A faixa de luz que atravessa a ficha do ultra raro: branca no meio, some nas laterais.
        static Sprite Faixa()
        {
            if (_faixa != null) return _faixa;
            const int w = 32, h = 8;
            var tx = new Texture2D(w, h, TextureFormat.RGBA32, false) { hideFlags = HideFlags.HideAndDontSave, wrapMode = TextureWrapMode.Clamp };
            var px = new Color32[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                {
                    float u = Mathf.Abs((x + 0.5f) / w - 0.5f) * 2f;
                    px[y * w + x] = new Color32(255, 255, 255, (byte)(255f * Mathf.Clamp01(1f - u) * Mathf.Clamp01(1f - u)));
                }

            tx.SetPixels32(px);
            tx.Apply(false, true);
            _faixa = Sprite.Create(tx, new Rect(0, 0, w, h), new Vector2(0.5f, 0.5f), 100f);
            _faixa.hideFlags = HideFlags.HideAndDontSave;
            return _faixa;
        }
    }
}
