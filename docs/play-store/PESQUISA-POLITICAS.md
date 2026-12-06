# Pesquisa: políticas da Google Play e da Innersloth para o CriCri Mods

Lida em 06/12/2026, só em páginas públicas oficiais (nenhum login, nada enviado). Paráfrase; quando a página não tem data, está dito.
Feita para a Operação CRICRI BR 2.0, frente 8 (Play Store). Análise da arquitetura: `ANALISE-ARQUITETURA.md`.

## O que bate de frente com o app de hoje (APK do site 0.3.7)

| # | O quê | Regra | Onde fica |
|---|---|---|---|
| 1 | Baixa `libunity.so` e bibliotecas da Unity (GitHub da AOU, unity.bepinex.dev, espelho no site) | Device and Network Abuse: app da Play não baixa código executável (dex, JAR, .so) de fora da Play | Stable: desligado (ALLOW_RUNTIME_DOWNLOADS=false fixo) |
| 2 | Autoatualização por APK + `REQUEST_INSTALL_PACKAGES` | Device and Network Abuse (só a Play atualiza) + política da permissão (só apps cuja função principal é instalar pacotes) | Stable: permissão removida no manifesto do sabor; campo do catálogo vazio |
| 3 | Baixa DLLs de mods de um catálogo; baixa o interop pronto | Zona cinzenta com risco alto: CoreCLR é VM, mas dá acesso nativo direto (P/Invoke); a exceção da política cita acesso INDIRETO (ex.: JavaScript em webview) | Stable: MODS_URL vazio (nada do site); mods só os embutidos |
| 4 | "Among Us" no nome/ícone | Propriedade intelectual / Impersonation; a Innersloth não dá licença para mods | Título "CriCri Mods", ícone com arte dele, aviso de não afiliação |

## Google Play

1. **Device and Network Abuse** — https://support.google.com/googleplay/android-developer/answer/9888379 (sem data). O app não pode
   baixar código executável de fora da Play: *"may not download executable code (such as dex, JAR, .so files)"*. Exceção: código em
   VM/interpretador com acesso INDIRETO às APIs do Android. Proíbe interferir/acessar outros apps sem autorização (exemplos: burlar o
   sandbox, trapaça que afeta o jogo de outros). App só se atualiza pelo mecanismo da Play.
   - Carregar o APK do jogo no próprio processo: a política não trata disso de forma direta. O argumento de "autorização" é a seção 9
     dos Termos da Innersloth (versão modificada permitida seguindo a Mod Policy). Como o Google interpreta: NÃO confirmado.
2. **REQUEST_INSTALL_PACKAGES** — https://support.google.com/googleplay/android-developer/answer/12085295 (vigente desde 11/07/2022)
   e https://support.google.com/googleplay/android-developer/answer/16558241. Só quando instalar pacotes a pedido do usuário é a função
   principal (navegador, anexos, gerenciador de arquivos, MDM, backup/migração), com formulário. Não serve para autoatualização.
3. **MANAGE_EXTERNAL_STORAGE / QUERY_ALL_PACKAGES** — answer/10467955 e answer/10158779. Não usamos nenhuma das duas. `<queries>` só
   com o pacote do jogo está alinhado (consulta finita e direcionada). O FusionCore original varre apps IL2CPP instalados: o nosso
   fork não faz isso (TARGET_PACKAGE fixo).
4. **Tipos de foreground service** — https://support.google.com/googleplay/android-developer/answer/13392821 e
   https://developer.android.com/develop/background-work/services/fgs/service-types. Target 34+: declaração no Play Console (App
   content) por tipo: descrição, impacto se adiado, **link de vídeo** do usuário acionando a função, caso de uso.
   - `specialUse` (janelinha da fila, `BolhaDaFila`): fallback para casos limitados; o texto de `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` é
     revisado. Risco real de recusa.
   - `mediaProjection` (exportar replay, `ExportarVideoService`): vídeo do usuário iniciando a captura; `createScreenCaptureIntent()` e
     consentimento antes de iniciar o serviço.
5. **SYSTEM_ALERT_WINDOW** — sem formulário na Play (answer/16558241 só pede levar o usuário às Configurações). Android 15 + target 35:
   a permissão só libera iniciar FGS em segundo plano se já houver overlay VISÍVEL
   (https://developer.android.com/about/versions/15/behavior-changes-15).
6. **RECORD_AUDIO / BOOT_COMPLETED** — sem regra específica; valem: pedir só no uso, aviso claro antes de coleta inesperada
   (https://support.google.com/googleplay/android-developer/answer/10144311). AudioPlaybackCapture exige RECORD_AUDIO + consentimento
   do MediaProjection (https://developer.android.com/media/platform/av-capture). Target 35+: não iniciar FGS mediaProjection/
   microphone/dataSync/... a partir do BOOT_COMPLETED (o aviso de live usa alarme + pedido curto, sem FGS). Áudio processado só no
   aparelho não é "coleta" no Data Safety.
7. **Propriedade intelectual / Impersonation / metadados** — answer/9888072, answer/9888374, answer/9898842. Não sugerir afiliação;
   logo/nome de marca de terceiros só com permissão; arte de jogo em material de marketing aparece como exemplo de violação; título até
   30 caracteres. Uma reclamação da Innersloth derruba o app.
8. **Famílias / público / classificação** — answer/9893335, answer/9867159, answer/9898843. Com crianças no público valem as regras de
   Famílias (SDKs de anúncio autocertificados, sem AD_ID etc.). O jogo roda no nosso processo com os SDKs de anúncio dele: não dá para
   garantir Famílias → público **13+** e listagem sem apelo infantil. IARC obrigatório (sem classificação o app sai).
9. **Data Safety** — https://support.google.com/googleplay/android-developer/answer/10787469 (obrigatório desde 20/07/2022). Coleta de
   SDKs/bibliotecas de terceiros entra no formulário do app. O caso "launcher roda o código de outro app" não é tratado: o prudente é
   declarar também o que o jogo coleta (a ficha do Among Us na Play declara: histórico de compras, IDs do aparelho, e-mail opcional,
   IDs de usuário, falhas, interações/conteúdo do usuário; criptografia em trânsito).
10. **Target API** — https://developer.android.com/google/play/requirements/target-sdk. Desde 31/08/2026, apps novos e atualizações:
    target 36. O app está em 36: OK.
11. **Páginas de 16 KB** — https://developer.android.com/guide/practices/page-sizes. Target 35+ precisa funcionar com páginas de 16 KB;
    a página diz que a partir de 01/02/2027 atualizações sem suporte serão bloqueadas. Conferido aqui: `ferramentas/alinhamento-16kb.js`.
12. **Tamanho** — https://support.google.com/googleplay/android-developer/answer/9859372. Módulo base até 500 MB comprimido; asset pack
    1,5 GB; aviso (não bloqueia) acima de 200 MB em dados móveis.
13. **Conta pessoal** — answer/14151465 e answer/10788890. Conta pessoal criada depois de 13/11/2023: **12 testadores inscritos sem
    interrupção por 14 dias** em teste fechado antes de pedir produção (questionário em 3 partes). Nome legal, endereço, e-mail e
    telefone verificados. Taxa **US$ 25**.
14. **Play App Signing** — https://developer.android.com/studio/publish/app-signing e answer/9842756. Obrigatória (apps desde 08/2021);
    o Google guarda a chave de assinatura do app e você assina o envio com a **chave de upload** (trocável). Dá para usar a MESMA chave
    do site: no 1º lançamento, "Change app signing key" → "Export and upload" (ferramenta PEPK). Depois de enviada, não se baixa de
    volta. **A validade da chave precisa terminar depois de 22/10/2033.**
    - Verificação de desenvolvedor (https://developer.android.com/developer-verification): no Brasil desde 30/09/2026, para instalações
      de "lojas participantes" em aparelhos certificados; sideload ainda não cobrado (global em 2027); ADB isento. Criar o app na Play
      registra o pacote; quem já usava o nome fora da Play pode usá-lo lá. Um pacote pode ter várias chaves registradas.
15. **Mesmo pacote no site e na Play** — o Android só aceita atualização com o mesmo certificado; com certificado diferente, desinstalar
    e perder os dados. Se a Play usar a mesma chave do site, em tese a instalação por cima funciona nos dois sentidos (NÃO confirmado em
    fonte oficial se a Play oferece atualização a quem instalou pelo site). Android 14+: `setRequestUpdateOwnership` pode exigir ação do
    usuário quando outro instalador atualiza. Play Integrity: instalado fora da Play = `UNLICENSED`.
16. **Faixas de teste** — answer/9845334 e answer/9844679. Interno até 100 testadores; fechado por listas de e-mail ou Google Groups;
    aberto; internal app sharing (link 60 dias, **reassina com outra chave**: não instala por cima do APK do site).

## Innersloth

17. **Mod Policy** — https://innersloth.com/modpolicy.php → /among-us-mod-policy/ (última modificação 30/07/2026); Fan Creation Policy
    https://www.innersloth.com/fan-creation-policy/ (sem data); Termos https://www.innersloth.com/terms-of-use-for-the-games/ (desde
    26/05/2021).
    - Todo mod: **carimbo de mod** na tela a partida inteira (`ModManager.Instance.ShowModStamp()`); **aviso de não afiliação** na página
      do mod; registrar o mod na criação do lobby se mudar o jogo nos servidores oficiais.
    - Texto do aviso: copiar o da Mod Policy, item 2 de "What must be in the mod?" (não afiliado ao Among Us nem à Innersloth LLC, não
      endossado nem patrocinado, partes do material são propriedade da Innersloth LLC, © Innersloth LLC).
    - Proibido: dizer/sugerir que é oficial; distribuir mod que não é seu; distribuir o jogo base; **anúncios/monetização dentro do
      jogo**; hacks; clones/ports; mod sem aviso e carimbo; malware. Permitido: grátis com doação; venda a preço modesto.
    - A Innersloth **não aceita pedidos de licença** para ports/mods e pode restringir o uso a qualquer momento.
    - Termos, seção 9: quem tem acesso legítimo ao jogo pode criar uma versão modificada seguindo a Mod Policy.

## Referências técnicas (o que eles fazem NÃO garante a nossa aprovação)

18. **Starlight** (`dev.allofus.starlight`) — https://play.google.com/store/apps/details?id=dev.allofus.starlight,
    https://allofus.dev/starlight/, https://allofus.dev/privacy-policy/ (desde 18/09/2026). Visto em 06/12/2026: "Starlight: Among Us
    Mods", Ferramentas, classificação Livre, **contém anúncios**, 100 mil+ downloads; descrição fala de "repositório online curado"
    (mods baixados do servidor deles, segundo a política de privacidade); traz o aviso de não afiliação. Data Safety deles não declara o
    que o jogo coleta. Não achado: se baixam a libunity ou a embutem. Guia de libunity própria compilada no Unity Editor:
    https://allofus.dev/guides/custom-libunity/.
19. **FusionCore** — https://github.com/All-Of-Us-Mods/FusionCore (GPL-3.0, último push 17/10/2026). README: detecta a Unity e **baixa a
    libunity sem stripping**; procura jogos IL2CPP instalados; nenhuma menção à Play. **FusionCore.UnityDependencies**: fork do
    MelonLoader.UnityDependencies, **sem licença declarada**; o README herdado diz que as bibliotecas seguem os Termos da Unity → não
    redistribuir dentro do AAB sem checar a licença.

## A libunity do stable: licença, o que os outros fazem, caminhos (06/12/2026, ~06:30)

Leitura minha dos textos oficiais, **não é parecer jurídico**. A decisão é dele.

**1. Licença da Unity (o que diz o texto).** Unity Editor Software Terms, "Last updated: November 16, 2026"
(https://unity.com/legal/editor-terms-of-service/software):
- §2.2 Unity Runtime: pode distribuir o Runtime *"as an integrated part of your Projects, solely as embedded or incorporated into your
  Projects, and solely to third parties to whom you license or sell your Projects"*. "Unity Runtime" = *"the runtime portion of the Unity
  Software intended for distribution"*.
- §2 (abertura): as licenças 2.1/2.2 são *"primarily for creators creating first-party content"*; prestador de serviço, plataforma etc.
  *"may need a separate grant of rights from Unity"*.
- "Platform" inclui *"a runtime context … (i.e. a Project running inside another process / application / service …)"*, e distribuir
  "User Modifications" que habilitem uma plataforma não suportada exige *"a separate grant of rights from Unity"*.
- O que isso quer dizer para nós: uma `libunity.so` tirada de um projeto vazio compilado pelo CriCri (o caminho do guia
  https://allofus.dev/guides/custom-libunity/, que gera um APK no Unity Editor e extrai a `lib/arm64-v8a/libunity.so`) **não estaria
  embutida num Project dele**: ela serviria para rodar o Among Us, que é o Project da Innersloth, dentro de outro app. O texto não cobre
  esse uso; o caminho limpo é **autorização escrita da Unity** (ou da Innersloth, dona do projeto). Embutir sem isso = risco de
  violação de licença, e a Play pede direitos sobre tudo que vai no AAB (política de PI). O repositório FusionCore.UnityDependencies
  continua sem licença declarada (item 19).

**2. O que o Starlight faz hoje (visto em 06/12/2026).** Na Play como `dev.allofus.starlight`, "Atualizado em 5 de dez. de 2026"
(https://play.google.com/store/apps/details?id=dev.allofus.starlight). A página deles (https://allofus.dev/starlight/) oferece a Play
*e* um APK direto ("Prefer sideloading? Use the APK. Prefer auto-updates? Use Google Play") e fala em instalar/atualizar mods "em
poucos toques" (ou seja: mods baixados). **Não achei fonte pública** dizendo se a versão da Play baixa ou embute a libunity, nem se já
funciona com o Among Us 2026.12.x. A documentação do Nebula (mesmo grupo, https://mintlify.wiki/Nebula-Modmakers/Nebula-Launcher/dev/fusioncore)
descreve o FusionCore "baixando uma cópia da libunity ou voltando para a original do jogo" e diz suportar só a 2026.6.5. Estar na Play
**não prova** que está dentro da política (a revisão pode pegar depois); não copiar sem fonte. Para saber, o caminho honesto é
perguntar à All Of Us (já está na lista dele, item 10), não descompilar o app deles.

**3. Caminhos legítimos (sem contornar a revisão).**
| # | Caminho | Resolve a política da Play? | Resolve a licença? | Custo |
|---|---|---|---|---|
| a | BepInEx/FusionCore funcionar com a **libunity do próprio jogo** (a que vem no Among Us instalado) — é o que falhou no 2026.12.1 | sim (nada baixado, nada embutido) | sim (o app não distribui Unity) | técnico: achar o que quebrou e corrigir no FusionCore; acompanhar o upstream da All Of Us |
| b | Embutir uma libunity com **autorização escrita** da Unity (ou da Innersloth) | sim (vai revisada no AAB) | sim, com o papel | pedir e esperar; o app já sabe usar (`PecasDaUnityEmbutidas`) |
| c | Play Feature Delivery (módulo dinâmico com a .so) | sim (código vindo da Play é permitido) | **não** — continua sendo redistribuir a Unity | igual ao (b) sem papel |
| d | Stable na Play só com o que roda sem libunity especial; mods completos só no Beta do site | sim | sim | o stable fica quase sem mods até o (a) ou (b) |
| e | Baixar a libunity em tempo de execução, como o APK do site faz | **não** (Device and Network Abuse) | não | — fora de questão no stable |

Recomendação: tentar **(a)** primeiro (é o único que não depende de terceiros e não tem risco de licença) e, em paralelo, **(b)**:
perguntar à All Of Us como o Starlight resolve e, se for embutir, pedir a autorização por escrito. Enquanto isso, (d): o stable pode ir
para o teste fechado, e a ficha diz a verdade sobre o que funciona.

**Resultado do (a), 06/12:** viável. O bloqueio era só `UnityLogListening` (o ouvido de log da Unity); desligado, a libunity do próprio
jogo 12.1 sobe o BepInEx e 4 de 5 mods carregam no emulador. Ver `CAMINHO-A-LIBUNITY-DO-JOGO.md`.
