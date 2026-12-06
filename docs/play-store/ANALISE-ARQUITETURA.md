# Análise: o que no CriCri Mods (0.3.7 + link da fila) é incompatível com a Google Play

06/12/2026, frente 8 da Operação 2.0. Lido no código do ramo `feat/link-da-fila` (0cb164a). Regras com fonte: `PESQUISA-POLITICAS.md`.
Legenda: 🔴 incompatível · 🟠 risco / precisa de declaração · 🟢 ok.

## Como o app funciona (resumo técnico)

1. `SelectorActivity` (tela inicial) → JOGAR → `BootstrapActivity`.
2. O Bootstrap abre o APK do Among Us instalado (`com.innersloth.spacemafia`, só ele: `TARGET_PACKAGE` fixo e `<queries>` com um pacote),
   copia os dados Unity do jogo para a pasta do app, descompacta o .NET (CoreCLR) e o BepInEx que vêm DENTRO do APK
   (`assets/dotnet-arm64.zip`, `assets/BepInEx-arm64.zip`, `jniLibs`), instala os mods embutidos (`assets/mods/*.dll` com sha256 no
   `mods.json`) e sobe o jogo no próprio processo (`StubActivity`, ganchos em `hooks/`).
3. Peças baixadas em tempo de execução (só se `ALLOW_RUNTIME_DOWNLOADS`): `LibUnityDownloader` (libunity.so desestripada, GitHub da All Of
   Us, sha256 fixo), `UnityBaseLibraries` (DLLs da Unity, unity.bepinex.dev / espelho no site), `InteropPronto` (interop pronto do site).
4. Do site (`MODS_URL`): `ModsRemotos` (catálogo assinado ECDSA P-256 + DLLs com sha256, anti-rollback) e `AtualizacaoDoApp` (APK novo do
   app pelo campo `app` do catálogo, com `REQUEST_INSTALL_PACKAGES`).

## Ponto a ponto

| # | Peça | Estado | Por quê | O que fizemos no canal STABLE |
|---|---|---|---|---|
| 1 | `LibUnityDownloader` (.so baixada) | 🔴 | .so de fora da Play = código executável baixado | `ALLOW_RUNTIME_DOWNLOADS=false` fixo no sabor (nenhuma propriedade liga) |
| 2 | `UnityBaseLibraries` (DLLs .NET da Unity baixadas) | 🔴 | código executável (.NET) baixado; licença da Unity | idem 1 |
| 3 | `InteropPronto` (interop .NET baixado) | 🔴 | código executável baixado; é derivado do código do jogo (PI da Innersloth) | idem 1 (já exigia ALLOW_RUNTIME_DOWNLOADS e MODS_URL) |
| 4 | `ModsRemotos` (DLLs de mods do site) | 🔴/🟠 | CoreCLR dá acesso nativo direto; a exceção de VM fala de acesso INDIRETO. Não dá para defender | `MODS_URL=""` → catálogo desligado; mods só os embutidos no AAB. O catálogo/DLLs que um APK antigo (mesmo pacote) deixou na pasta são ignorados (`atual()`/`baixado()` → null) |
| 5 | `AtualizacaoDoApp` + `REQUEST_INSTALL_PACKAGES` | 🔴 | autoatualização fora da Play; permissão restrita | permissão removida (`src/stable/AndroidManifest.xml`, `tools:node="remove"`); campo do catálogo vazio |
| 6 | Rodar o jogo de outro app no próprio processo | 🟠 | "interferir/acessar outro app sem autorização". Autorização = Termos da Innersloth §9 + Mod Policy; não confirmado como o Google lê | nada escondido: descrição e revisão dizem exatamente isso; jogo só da Play; selo MOD |
| 7 | `BolhaDaFila`: `SYSTEM_ALERT_WINDOW` + FGS `specialUse` | 🟠 | specialUse é revisado e pode ser recusado; precisa de vídeo | mantido; declaração + vídeo são DELE (`PERMISSOES.md`); plano B documentado |
| 8 | `ExportarVideoService`: FGS `mediaProjection` + `RECORD_AUDIO` | 🟠 | declaração + vídeo; consentimento antes | mantido; o fluxo já pede o consentimento do MediaProjection no toque de EXPORTAR |
| 9 | `AvisoDeLive`: `RECEIVE_BOOT_COMPLETED` + alarme | 🟢 | não inicia FGS no boot; só um pedido HTTPS curto | — |
| 10 | Pacotes visíveis | 🟢 | `<queries>` só do jogo + Custom Tabs + navegador; sem QUERY_ALL_PACKAGES | — |
| 11 | Armazenamento | 🟢 | sem MANAGE_EXTERNAL_STORAGE; pasta do próprio app; vídeo exportado via MediaStore | — |
| 12 | Target/API | 🟢 | targetSdk 36 (exigido desde 31/08/2026) | — |
| 13 | 16 KB | 🟢 | todas as .so alinhadas (`ferramentas/alinhamento-16kb.js`, conferido no AAB) | — |
| 14 | SDKs de anúncio/análise do JOGO rodando no nosso processo | 🟠 | Data Safety conta código de terceiros; Famílias impossível | público 13+; Data Safety declara o que o jogo coleta (`DATA-SAFETY.md`) |
| 15 | Login Google do jogo dentro do launcher (`Conta`, `ContaActivity`) | 🟠 | é o login oficial (páginas do Google/Innersloth), mas a revisão pode estranhar | explicar na revisão; o app nunca vê senha |
| 16 | Marca "Among Us" | 🟠 | PI | título "CriCri Mods"; ícone com a arte DELE; aviso de não afiliação no app e na ficha |
| 17 | Licença GPL-3.0 (fork do FusionCore) | 🟢 | Play aceita GPL; precisa do código da versão exata | `SOURCE_URL` no build final (já existe) |
| 18 | Mod "Among Arms" e outros que mudam a partida | 🟠 | Device and Network Abuse cita "trapaça que afeta outros"; Innersloth proíbe hacks | só nos servidores do CriCri e com todos com o mod (regra do servidor); NÃO dizer "sem vantagem" |

## O bloqueio técnico de verdade (precisa dele)

> **Atualização 06/12 ~07:45:** o bloqueio era só o ouvido de log da Unity (`UnityLogListening`). Com ele desligado, o stable abre o
> BepInEx com a libunity do PRÓPRIO jogo 12.1: provado no emulador, 4 de 5 mods carregam. Falta consertar Otimização e Replay.
> Detalhes, custo e próximo passo em `CAMINHO-A-LIBUNITY-DO-JOGO.md`. O texto abaixo fica como histórico.

**Desde o Among Us 2026.12.1 (05/12), a libunity do próprio jogo não liga o BepInEx** (`BootstrapActivity`: falta a chamada que o
BepInEx pede ao começar). Sem a libunity desestripada, **nenhum mod carrega**. No STABLE ela não pode ser baixada. Saídas legítimas:

1. **Embutir no AAB uma libunity que ele tenha direito de distribuir** — a All Of Us ensina a compilar uma libunity própria no Unity
   Editor (https://allofus.dev/guides/custom-libunity/): é o runtime da Unity de um projeto DELE (Unity 2022.3.62f3, a mesma do jogo).
   A licença de runtime da Unity cobre distribuir o runtime de um projeto próprio; confirmar nos termos da Unity antes. NÃO usar o
   arquivo do repositório FusionCore.UnityDependencies (sem licença declarada). A cada versão da Unity no jogo: nova versão na Play.
2. **Pedir licença/explicação à All Of Us** de como o Starlight (que está na Play) resolve isso (pergunta já prevista em
   `cricriqol\docs\CRICRI-LAUNCHER-MENSAGEM-AOU.md`).
**Já pronto no código para a saída 1 (sem o arquivo):** `tools/PecasDaUnityEmbutidas` + 2 ganchos no `BootstrapActivity`. Se o
build do stable trouxer `assets/pecas-da-unity/<versão Unity>/<abi>/libunity.so` (+ `libunity.sym.so`) e
`assets/pecas-da-unity/<X.Y.Z>/base-libraries.zip`, o app copia de DENTRO dele para os mesmos lugares do download e o BepInEx liga
sem baixar nada. Sem os arquivos, comportamento idêntico ao de hoje. Testado em unidade (`PecasDaUnityEmbutidasTest`); NÃO provado em
aparelho (falta o arquivo licenciado). Conferir no logcat do 1º teste que nenhuma conexão a unity.bepinex.dev/GitHub acontece.

3. Enquanto isso, o STABLE mostra a falha honesta que já existe (`FALHA_SEM_PECA`: "este build não tem a peça…") e o Beta do site
   continua funcionando.

O mesmo vale para as **bibliotecas base da Unity** (DLLs) e o **interop**: no STABLE o BepInEx gera o interop no aparelho (como fazia
antes do `InteropPronto`; mais lento e pesado na 1ª vez: medido 3 GB no Moto g24 em 13/11). Embutir o interop NÃO é saída: é derivado
do código do jogo (PI da Innersloth).

## Alternativas legítimas para "mod novo sem esperar a loja"

- **Canal Beta (APK do site, pacote separado)** com o catálogo assinado: quem quer rapidez instala o Beta. Nada disso entra na Play.
- **Play Asset Delivery / módulos de recurso**: mods como pacote da PRÓPRIA Play (vêm pela loja, revisados). Ainda exige subir versão
  pela Play Console, mas sem reinstalar o app inteiro. Não implementado (os mods somam ~3 MB; não compensa hoje).
- **Teste interno/fechado da Play** para versões rápidas a um grupo (revisão mais curta).
- **Dados, não código**: o que for só configuração (mapas da Oficina, textos, listas, presets) pode vir do servidor como DADO (JSON/
  imagens) e ser interpretado por um mod embutido — permitido, desde que o mod não vire um interpretador de código arbitrário.
