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
