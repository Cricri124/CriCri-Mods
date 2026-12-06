# Caminho (a): o stable com a libunity do PRÓPRIO jogo (06/12/2026)

Pergunta da coordenadora: por que a libunity do Among Us 2026.12.1 não sobe o BepInEx, onde o FusionCore falha, e se dá para o
stable (sem baixar nada, sem embutir peça da Unity) voltar a abrir os mods. Resposta curta: **é viável e já está provado no
emulador**; o que resta é ajustar dois mods (Otimização e Replay) e conferir os outros a cada versão nova do jogo.

## 1. O que mudou no 2026.12.1 e onde falha

- A Unity tira da libunity as funções nativas (ICalls) que o código do jogo não usa ("engine stripping"). A libunity do 12.1
  tem 2.468 ICalls (lista tirada do `libunity.so` arm64 do jogo, 19.068.744 bytes). Entre as que saíram:
  `UnityEngine.Application::SetLogCallbackDefined` e `UnityEngine.Time::set_timeScale`.
- O BepInEx do FusionCore (`BepInEx.Unity.IL2CPP.dll`, IL lido com a ferramenta `ildump`): em `IL2CPPChainloader.OnInvokeMethod`,
  quando `[Logging] UnityLogListening = true` (o padrão), ele cria `IL2CPPUnityLogSource`, cujo construtor resolve justamente
  `Application::SetLogCallbackDefined`. Essa chamada está no MESMO `try` que `PreloadInteropAssemblies()` e `Execute()`; quando ela
  falha, nenhum plugin carrega. É exatamente o log do celular dele de 05/12:
  `Unable to execute IL2CPP chainloader` / `ICall with signature UnityEngine.Application::SetLogCallbackDefined was not resolved`.
- Ou seja: o bloqueio do BepInEx é **só o ouvido de log da Unity**. Desligá-lo (`UnityLogListening = false`) tira o bloqueio; o que
  se perde são as linhas que a própria Unity escreve no log do BepInEx.

## 2. O que foi feito no app (stable)

`BootstrapActivity`: no build sem downloads (`ALLOW_RUNTIME_DOWNLOADS = false`), quando a libunity do jogo não tem a ICall, o app
não para mais com "falta a peça"; escreve `UnityLogListening = false` no `BepInEx.cfg` e segue com a libunity do jogo. Com a ICall
presente (jogo futuro) volta a `true`. O sabor do site continua igual (baixa a libunity completa).

## 3. Prova no emulador (sem conta, sem celular)

AVD `CriCriPlayStore35` (Android 15 x86_64, que roda arm64 por tradução `libndk_translation`), Among Us **2026.12.1** instalado
do APK que já estava no PC (base + arm64, de 05/12), APK `fusionApp-stable-debug` deste ramo. Log filtrado em
`evidencias/libunity-do-jogo-12.1-emulador.log`.

- `The game's own libunity lacks ...SetLogCallbackDefined: BepInEx starts with UnityLogListening = false`
- Cpp2IL 1 min 22 s + interop ~1 min (mesmo sob tradução); `Chainloader startup complete`.
- Carregaram: **Login (Conta) 0.2.1, Servidor CRICRI BR 0.4.9, Among Arms, Replay 1.8.2** (ganchos do gravador todos "ok").
- Falhou: **Otimização 0.6.2** — `TypeLoadException: UnityEngine.ThreadPriority` no construtor estático (o tipo saiu do jogo).
- Erro em uso: **Replay** — `MissingMethodException: Time.set_timeScale` em `PulsoReplay.OnApplicationPause`.
- O jogo roda os quadros do menu (o Replay espalha a carga em 9 quadros do menu), mas a captura de tela do emulador sai preta:
  não há foto do menu. Não provado: partida, Freeplay, celular de verdade.

## 4. O que cada mod usa e o jogo 12.1 não tem

Ferramenta `refs` (scratchpad): 1.074 referências a `UnityEngine.*` nos 5 mods; 39 membros não existem no interop "cru" do 12.1
(lista em `evidencias/apis-dos-mods-ausentes-no-12.1.txt`), mais tipos como `ThreadPriority` (enums não entram nessa conta).

| Mod | O que falta | Efeito | Conserto |
|---|---|---|---|
| Otimização | `ThreadPriority`, `QualitySettings.*` (vSync, AA, anisotrópico, mipmap, asyncUpload…), `GarbageCollector`, `Application.backgroundLoadingPriority`, `RenderTexture.format/IsCreated`, `SystemInfo.graphicsDeviceName/systemMemorySize`, `Resolution.refreshRateRatio`, `Graphics.Blit` | **não carrega** | tirar esses usos do caminho do `Load`/`.cctor` e pular a opção quando a API não existe (só `QualitySettings.set_vSyncCount` e `get_activeColorSpace` estão no 12.1) |
| Replay | `Time.set_timeScale`, `AudioListener.volume`, `Input.inputString/backButtonLeavesApp`, `SortingLayer.layers/id`, `LayerMask.LayerToName`, `Physics2D.OverlapPointAll`, `ScreenCapture.CaptureScreenshotIntoRenderTexture`, `Graphics.Blit`, `SystemInfo.graphicsUVStartsAtTop`, `QualitySettings.vSyncCount` (get) | carrega; essas partes dão erro quando usadas | velocidade/pausa por relógio próprio em vez de `timeScale`; o resto, pular no celular |
| Among Arms | `AudioSettings.dspTime`, `Bounds.ClosestPoint`, `Physics2D.CircleCastNonAlloc`, `Renderer.sortingLayerName`, `Graphics.Blit` | carrega; essas partes dão erro | trocar por contas próprias / `CircleCastAll` (está no 12.1) / `Time` |
| Servidor | `Bounds.Intersects`, `ColorUtility.TryParseHtmlString` | carrega; selo dos amigos e cartão da fila dão erro | duas funções próprias (conta simples / ler `#RRGGBB`) |
| Conta | nada | ok | — |

## 5. Veredito

- **Viável: sim.** Sem baixar código, sem embutir nada da Unity, sem licença nova: o stable usa a libunity que o próprio jogo
  instalado já traz, como o app fazia antes do 12.1.
- **Custo:** app — feito (2 trechos no `BootstrapActivity`). Mods — Otimização ~½ dia, Replay ~1 dia (o `timeScale` é o único que
  mexe em função visível), Arms e Servidor ~½ dia juntos; mais 1 dia de teste num celular de verdade. **~3 dias de trabalho, R$ 0.**
- **Risco que fica:** cada atualização do jogo pode tirar outras ICalls. Remédio: compilar os mods do stable contra o interop "cru"
  da versão nova (erro de compilação = API que sumiu) e rodar a ferramenta `refs` antes de cada publicação.
- **Próximo passo:** (1) consertar Otimização e Replay (os donos desses mods/ramos); (2) gerar o interop cru do jogo atual no PC e
  pôr a checagem `refs` no fluxo de publicar mods; (3) provar no celular de teste quando a coordenadora liberar o turno.

## 6. Resultado: os 5 mods no stable (06/12 ~10:10)

Cada dona consertou o seu mod no próprio ramo (APIs ausentes isoladas em métodos `Compat.*Cru` com NoInlining). Eu conferi cada
DLL pela ferramenta `refs` + IL: as APIs ausentes do 12.1 só são citadas dentro desses métodos.

| Mod | Versão | Commit (ramo) | sha256 do DLL |
|---|---|---|---|
| Otimização | 1.0.0 | 9b0378c (feat/otimizacao-1.0) | 7129380e…a7eb |
| Replay | 1.9.0 | 78e393a (feat/replay-mods-gravados: 205fd0f + sinal cricri.replay.tocando em todos os builds) | af8985c1…ba98 |
| Servidor | 0.5.1 (build PÚBLICO, AMIGOS_PUBLICO) | 7fb3ebf (feat/verificar-no-jogo-sobre-ui; antes e9d202c/c26f28f1) | a516a7ff…4653 |
| Among Arms | 0.3.2 | c8e17c4 (feat/among-arms, cricriqol; v7.3: aba só no CRICRI BR + nenhum braço com o Replay tocando) | 9efee021…bf44 |
| Login | 0.2.1 | (sem mudança) | 8e922e77…2718 |

Prova conjunta no emulador (APK stable deste ramo, jogo 2026.12.1): `Installed` com as versões novas; `Loading` dos 5 sem
`Error loading`; `Chainloader startup complete`; nenhum erro/falha fatal dos mods; o sha256 de cada DLL **no aparelho** é igual
ao da tabela (`evidencias/cinco-mods-sha-no-aparelho.txt`, log em `evidencias/cinco-mods-stable-12.1-emulador.log`).
As linhas `[compat] ... essa parte fica desligada` são a Otimização desligando, de propósito, o que o jogo não tem.

Testes de unidade: stable 224 / 0 falhas (47 pulados de propósito), site 224 / 0 falhas. Dois testes fixavam o Replay 1.8.2 e a
versão conferida 2026.11.3: atualizados para 1.9.0 / 2026.12.1 (e o catálogo simulado do site passou a 1.9.1).

AAB de TESTE (chave de teste, NÃO enviar): `build/play/CriCri-Mods-0.4.0-stable-TESTE-sem-codigo.aab`, sha256
0ad2a1935f2fc9c6b48078f9f83864253d7d659d96ed8ccbeb9fa2260e401e76, jar verified, 16 KB ok, os 5 DLLs da tabela dentro.

Não provado: partida, abrir um replay, Freeplay, sala do CRICRI BR — o jogo fica nas telas da 1ª abertura (termos/idade do
Among Us = decisão dele). Fica para o celular de teste quando ele destravar.

## 7. Celular real (06/12, 15:21) e o conserto da região

- O Stable rodou no celular dele (Xiaomi 2409BRN2CL), instalado como o app de TESTE (br.com.cricribr.mods.teste, por cima, chave debug).
  Os 5 mods carregaram com a libunity do próprio jogo (`UnityLogListening = false`), 0 erros e o sha de cada DLL no aparelho igual ao entregue.
- Ele achou um defeito: numa sala oficial (Ásia) apareceu o botão SENTAR do Servidor 0.5.1. A parte da fila (FilaDaLiveNoJogo.*) só
  checava "estou num lobby" e não a região. Regra dele: fora do CRICRI BR fica só o que é local (Otimização, Replay); o que põe botão
  na sala ou mexe na partida só liga no CRICRI BR.
- Conserto no Servidor: 7fb3ebf (SalaDeFora() no começo do Passo/LateUpdate da fila). O DLL público a516a7ff substitui o c26f28f1
  e o refeito do commit dá o mesmo sha; refs no 12.1: só o Blit protegido. O AAB 0ad2a193 tem o defeito e não deve ser usado.
- A expulsão numa sala da América do Norte foi "Kicked" do anfitrião 1,3 s depois de entrar; nenhum dos 5 DLLs manda pacote do jogo.
- Arms v7.2 (6a94366, DLL 831e35ba, 0.3.1): a aba BRAÇOS do inventário não é montada em sala online fora do CRICRI BR
  (braços, botões e rede já ficavam desligados). refs no 12.1: as mesmas 4 de antes, dentro do Compat.
- Prova no emulador (stable com Servidor a516a7ff + Arms 831e35ba): os 5 carregam, Chainloader startup complete, nenhum erro dos mods,
  sha de cada DLL no aparelho = o entregue (evidencias/regiao-v3-*). Testes: stable 224/0, site 224/0.
- Não provado no emulador: sala oficial (o jogo não sai da 1ª tela lá). Fica para o celular dele.
- v4 (Arms v7.3 c8e17c4 / 9efee021 0.3.2 + Replay 78e393a / af8985c1): o Arms tira os braços enquanto o Replay publica
  cricri.replay.tocando, e só o 78e393a publica isso no build do celular. refs no 12.1: Arms as mesmas 4, Replay os mesmos 14,
  todas no Compat. Testes: stable 224/0, site 224/0.
