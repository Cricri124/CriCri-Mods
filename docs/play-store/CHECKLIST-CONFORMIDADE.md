# Checklist de conformidade — CriCri Mods na Google Play

06/12/2026. `[x]` feito e conferido · `[~]` feito, falta conferir em aparelho/Console · `[ ]` falta · **(DELE)** só ele pode fazer.
Fontes de cada regra: `PESQUISA-POLITICAS.md`.

## Código e build (canal Stable)

- [x] Nenhum download de código executável: `ALLOW_RUNTIME_DOWNLOADS=false` fixo no sabor stable; `MODS_URL=""`; `InteropPronto` e
      `UnityBaseLibraries` dependem dos dois → desligados. Evidência: `BuildConfig` do stableRelease (PLAY-STORE.md → Evidências).
- [x] Catálogo e DLLs baixados por um APK antigo do site (quem migra no mesmo pacote) não são lidos no stable (`atual()`/`baixado()`
      → null; `CanalDoAppNaLojaTest`). No emulador, o logcat do stable não mostra nenhuma consulta ao site.
- [x] Sem autoatualização: `REQUEST_INSTALL_PACKAGES` removida do manifesto do stable; `CAMPO_APP_NO_CATALOGO=""` (conferido no
      manifesto do AAB e por `dumpsys package` no emulador).
- [x] Sem `QUERY_ALL_PACKAGES` e sem `MANAGE_EXTERNAL_STORAGE`; `<queries>` só do jogo.
- [x] targetSdk 36 (exigência desde 31/08/2026).
- [x] Bibliotecas nativas alinhadas em 16 KB (`ferramentas/alinhamento-16kb.js` no AAB).
- [x] AAB do stable montado e assinado (com a chave de TESTE).
- [x] Aviso claro de dados (prominent disclosure) antes de qualquer uso: boas-vindas, passo 3 "Seus dados", com a política inteira.
- [x] Aviso de não afiliação da Innersloth dentro do app (boas-vindas) e na ficha.
- [x] Selo MOD durante a partida (já exigido pela Mod Policy; está nos mods do CriCri desde 08/11 — conferir em cada mod novo).
- [x] ~~Libunity que ele possa distribuir, embutida no stable~~ — resolvido pelo caminho (a) (CAMINHO-A-LIBUNITY-DO-JOGO.md, 947dd36 /
      9bb3162): os mods rodam com a libunity do PRÓPRIO jogo 12.1, com as APIs que faltam isoladas em cada mod. Provado no emulador e
      no celular dele. Nada de libunity no APK. (Fica de fora o que depende dessas APIs: a Primeira Pessoa 3D, por ora.)
- [x] Interop do 1º JOGAR (07/12, 6f84de5): o interop do Among Us 2026.12.1 (7794) vai DENTRO do APK (src/interopEmbutido, 10,3 MB);
      emulador de 2,5 GB: pico 790 MB e mods em ~45 s, contra 2,2 GB e 6–9,5 min gerando no aparelho. Se o jogo atualizar antes do
      app, o BepInEx gera e o app reabre o jogo sozinho (volta a ~800 MB). Falta: trocar o pacote a cada versão nova do jogo.
- [ ] `SOURCE_URL` preenchido no build final (GPL: código da versão exata). O `gerar-apk-final.ps1` recusa sem ele; o script do AAB também.
- [x] Mods embutidos sem carregar código em tempo de execução (07/12, os 5 DLLs de `assets/mods`: Arms c3c28bcb, Conta 8e922e77,
      Otimização 7129380e, Replay 5ebde169, Servidor a516a7ff): nenhum usa Assembly.LoadFrom/LoadFile/Load, AssemblyLoadContext,
      Reflection.Emit, DefineDynamicAssembly ou compilação. Conferir de novo a cada mod novo; a Oficina, quando entrar, só com
      "roteiros" como DADO interpretado de forma limitada, não código.
- [x] Sem anúncio nem monetização vinda dos mods (07/12: nenhum dos 5 DLLs cita AdMob, Unity Ads, AdRequest, RewardedAd ou ShowAd;
      caixas e moeda do CRICRI BR só jogando, sem dinheiro, troca ou venda — decisão dele de 06/12).

## Play Console (DELE)

- [ ] Conta pessoal (US$ 25), identidade, e-mail e telefone verificados.
- [ ] E-mail público do desenvolvedor na ficha (Console → Detalhes do app): **cricricontato@gmail.com** (decisão dele, 06/12). O mesmo
      e-mail está no contato da política, para quem não joga no CRICRI BR (cricribr.com.br/suporte pede login).
- [ ] Assinatura: opção A decidida (06/12) — passo a passo do PEPK e da chave de upload em CANAIS-E-MIGRACAO.md.
- [ ] App criado com o pacote `br.com.cricribr.mods`; escolha da chave (CANAIS-E-MIGRACAO.md: opção A = chave do site por PEPK).
- [ ] Chave de UPLOAD dele (nova, guardada em 2 lugares).
- [ ] Política de privacidade num endereço público (POLITICA-DE-PRIVACIDADE.md) — o texto do app já é o mesmo.
- [ ] Data Safety (DATA-SAFETY.md), incluindo o que o jogo coleta.
- [ ] Público-alvo 13+ (não marcar menores de 13); ficha sem apelo infantil.
- [ ] Classificação IARC (responder pelo que aparece: o Among Us).
- [ ] Declaração de serviços em primeiro plano: `specialUse` (fila) e `mediaProjection` (exportar), com os **2 vídeos** (PERMISSOES.md).
- [ ] Acesso ao app: "funciona sem login" (conta convidada do jogo).
- [ ] Anúncios: "Não".
- [ ] Ficha: título, descrições, ícone 512, banner 1024x500, ≥ 2 capturas de celular (MATERIAIS.md).
- [ ] Teste fechado: ≥ 12 testadores por 14 dias seguidos (TESTE-FECHADO.md), depois "Aplicar para produção".

## Site e servidor (DELE, com o "pode")

- [ ] `/.well-known/assetlinks.json`: manter o certificado DF:22… (opção A) e acrescentar `br.com.cricribr.mods.beta`.
- [ ] Página de política de privacidade publicada.
- [ ] Última versão do pacote antigo no site com o aviso "agora na Play" (CANAIS-E-MIGRACAO.md, migração passo 1).
- [ ] Verificação de desenvolvedor do Android (developer.android.com/developer-verification): vale no Brasil desde 30/09/2026 em
      aparelhos certificados (Android 8+) e se expande para todos os apps em 2027. Conta da Play já cobre a identidade dele ("for most
      Play developers, no new action is required"); o pacote criado na Play é registrado sozinho. Os que saem SÓ pelo site têm que ser
      registrados à mão no Play Console: nome do pacote + SHA-256 do certificado + prova de posse (um APK assinado com a chave dele,
      com o trecho que o Console dá em assets/). Pacotes:
      - `br.com.cricribr.mods` (site 0.3.x e Play): com a opção A, a mesma chave DF:22… — fica registrado ao criar o app na Play.
      - `br.com.cricribr.mods.beta` (só site): registrar à mão, com a chave que assinar o Beta (a do site, se for a mesma).
      - `br.com.cricribr.mods.teste` (só o celular dele, chave debug): fica de fora; é instalado por adb.
      - Os apps da equipe (`br.com.cricribr.admin*`): saem pelo teste interno da Play (sessão do admin).

## Innersloth / terceiros

- [x] Nome do app sem "Among Us"; ícone e banner só com a arte DELE.
- [ ] Resposta da All Of Us sobre licenças (`libmain`, Il2CppInteropFusion) e sobre como o Starlight trata a libunity na Play
      (`cricriqol\docs\CRICRI-LAUNCHER-MENSAGEM-AOU.md`) **(DELE manda)**.
- [ ] Licença da Unity para redistribuir a libunity própria (se for a saída escolhida).
