# Permissões do CriCri Mods (canal Stable, Google Play) — RASCUNHO

06/12/2026. Lista tirada do manifesto final do AAB (`aapt2`/`bundletool`, ver `PLAY-STORE.md` → Evidências), não da memória.

| Permissão | Para quê, em palavras simples | Quando é pedida | Declaração na Play |
|---|---|---|---|
| `INTERNET` | jogar online; conta/fila/aviso do CRICRI BR | instalação (normal) | — |
| `ACCESS_NETWORK_STATE` | o jogo saber se tem rede | instalação (normal) | — |
| `CHANGE_WIFI_MULTICAST_STATE` | achar salas na rede local (LAN) do Among Us | instalação (normal) | — |
| `WAKE_LOCK` | o jogo manter a tela acesa na partida | instalação (normal) | — |
| `VIBRATE` | vibrar quando chega a vez na fila da live | instalação (normal) | — |
| `POST_NOTIFICATIONS` | "O CriCri está ao vivo!" e o aviso da gravação do vídeo | em tempo de uso (Android 13+), pela tela inicial | — |
| `RECEIVE_BOOT_COMPLETED` | o aviso de live volta a ser agendado depois de reiniciar o celular | instalação (normal) | — (não inicia serviço em primeiro plano no boot) |
| `SYSTEM_ALERT_WINDOW` | a janelinha da fila da live por cima de outros apps | a pessoa liga nas Configurações do Android, ao entrar na fila | sem formulário; a Play pede levar à tela de Configurações (já é assim) |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | manter a janelinha da fila viva enquanto a pessoa está na fila (`BolhaDaFila`) | só ao entrar na fila | **Sim**: Play Console → Conteúdo do app → Serviços em primeiro plano → "Uso especial", com descrição e **vídeo** |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | gravar o replay em vídeo (EXPORTAR do CriCri Replay) | só ao tocar em EXPORTAR, com a janela de consentimento do Android | **Sim**: tipo "Projeção de mídia", com **vídeo** mostrando o toque em EXPORTAR e o consentimento |
| `RECORD_AUDIO` | exigida pelo Android para gravar o SOM DO JOGO no vídeo (AudioPlaybackCapture do próprio app). O microfone nunca é aberto | junto com o consentimento do EXPORTAR | não; Data Safety: áudio fica no aparelho (não é "coletado") |

**Saiu no Stable:** `REQUEST_INSTALL_PACKAGES` (autoatualização é proibida na Play; só no Beta do site).
**Nunca teve:** armazenamento total, contatos, SMS, câmera, localização, `QUERY_ALL_PACKAGES`, `MANAGE_EXTERNAL_STORAGE`, `AD_ID` do app.

## Textos prontos para a declaração de serviços em primeiro plano (Play Console)

**Uso especial (`specialUse`, janelinha da fila):**
> Durante a live do criador, o jogador entra numa fila para jogar com ele. Enquanto espera, uma pequena janela mostra a posição na fila
> por cima de outros apps (o jogador costuma assistir à live em outro app) e, quando chega a vez, avisa e abre o jogo. O serviço só
> existe enquanto o jogador está na fila e termina quando ele sai ou é chamado. Se o sistema adiar ou parar o serviço, o jogador perde a
> vez sem perceber.

Vídeo (ELE grava, ~30 s): abrir o app → Entrar na fila → permitir "sobrepor a outros apps" → a janelinha aparece com a posição → sair da
fila e a janelinha some.

**Projeção de mídia (`mediaProjection`, exportar replay):**
> No CriCri Replay, o jogador toca em EXPORTAR para salvar a partida assistida como vídeo MP4 na galeria. O app pede a permissão de
> captura de tela do Android, grava só enquanto o replay toca e termina sozinho no fim. Se o sistema parar o serviço, o vídeo fica
> incompleto.

Vídeo (ELE grava): Replays → abrir uma partida → EXPORTAR → janela "Iniciar gravação?" do Android → Começar → vídeo salvo na galeria.

## Plano B se a Play recusar o `specialUse`

Trocar a janelinha por uma **notificação contínua** com a posição na fila (sem `SYSTEM_ALERT_WINDOW` e sem serviço `specialUse`; a
posição atualiza pela notificação). Exige mexer em `tools/BolhaDaFila.java` (sessão das telas). Não feito agora: só vale se a revisão
recusar.
