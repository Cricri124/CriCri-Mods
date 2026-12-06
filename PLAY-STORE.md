# CriCri Mods na Google Play — estado da preparação

Ramo `feat/play-store` (worktree `C:\Users\chris\CriCri-Mods-playstore`), feito em 06/12/2026 na Operação CRICRI BR 2.0 (frente 8),
a partir de `feat/link-da-fila` 0cb164a. **Nada foi publicado, enviado à Play nem empurrado (push).**

Decisão dele (06/12): *"Por mim é play store, mesmo demorando pra instalar, daria pra fazer um apk de beta pra atualizar mods mais rápido"*.

## Onde está cada coisa

| Assunto | Arquivo |
|---|---|
| Pesquisa das políticas, com fontes | `docs/play-store/PESQUISA-POLITICAS.md` |
| O que no app é incompatível e as saídas legítimas | `docs/play-store/ANALISE-ARQUITETURA.md` |
| Canais Stable/Beta/Dev, versão, mesmo pacote x separado, migração, assinatura | `docs/play-store/CANAIS-E-MIGRACAO.md` |
| Permissões + textos das declarações de serviço em primeiro plano | `docs/play-store/PERMISSOES.md` |
| Política de privacidade (rascunho; o mesmo texto está no app) | `docs/play-store/POLITICA-DE-PRIVACIDADE.md` |
| Respostas do Data Safety | `docs/play-store/DATA-SAFETY.md` |
| Ficha da loja (títulos, descrição, IARC, respostas da revisão) | `docs/play-store/FICHA-DA-LOJA.md` |
| Materiais (ícone 512, banner, capturas) | `docs/play-store/MATERIAIS.md`, `docs/play-store/loja/` |
| Checklist de conformidade | `docs/play-store/CHECKLIST-CONFORMIDADE.md` |
| Teste fechado (12 testadores × 14 dias) | `docs/play-store/TESTE-FECHADO.md` |
| Distribuição do Beta pelo site | `docs/play-store/DISTRIBUICAO-BETA.md` |

## O que mudou no código

- `fusionApp/build.gradle.kts`: dimensão `canal` com os sabores **stable** (`br.com.cricribr.mods`, Play, nada baixado), **beta**
  (`.beta`, site, catálogo) e **dev** (`.teste`, o app de teste); `versionCode` calculado do `versionName` (0.4.0 → 40000); assinatura por
  `-PcricriAssinatura=<.properties>`; `BuildConfig.CANAL` e `CAMPO_APP_NO_CATALOGO`.
- Sabor **site** (06/12, depois do merge do canal BETA do link `04aa41e`): o APK do site de hoje, sem mudança; os scripts de build do
  site apontam para ele. `src/stable|beta/res/values/canal.xml`: o stable fica no Estável sem trocar, o `.beta` sempre no catálogo beta.
- `src/stable/AndroidManifest.xml`: tira `REQUEST_INSTALL_PACKAGES`.
- `src/beta`, `src/dev`: nome do app, ícone com etiqueta BETA/TESTE (`ferramentas/gerar-icones-canal.ps1`, só a arte dele + texto) e
  os textos das boas-vindas que mudam por canal.
- `BoasVindasActivity` + `activity_boas_vindas.xml` + `strings_boas_vindas.xml`: boas-vindas da 1ª abertura em 3 passos (o que é, como
  funciona, **Seus dados** = aviso claro exigido pela Play), política de privacidade inteira dentro do app, aviso de não afiliação.
  Gancho de 1 linha em `SelectorActivity.onCreate`.
- Abertura (splash): Android 7–11 ganha a arte no meio da tela (`drawable/abertura.xml`, tema `Theme.CriCriMods.Abertura`); 12+ já
  usava a SplashScreen do sistema.
- `ModsRemotos.CAMPO_APP`: cada canal lê o seu campo do catálogo (`app` antigo, `app_beta`, `app_teste`; o stable nenhum). No stable,
  `atual()`/`baixado()` devolvem null: o catálogo e os DLLs que um APK antigo do site (mesmo pacote) deixou na pasta não são usados.
- `PecasDaUnityEmbutidas` + 2 trechos guardados no `BootstrapActivity`: se o AAB trouxer `assets/pecas-da-unity/…` (libunity e
  bibliotecas base), o stable usa essas em vez de baixar. **Hoje não traz** (licença em aberto, item 1 abaixo).
- Testes: `CanalDoAppNaLojaTest` (o que cada canal pode), `BoasVindasTelaTest`, `PecasDaUnityEmbutidasTest`; os testes de
  atualização e do catálogo do site pulam no stable (`Assume`), porque lá essas funções não existem.
- `ferramentas/apk-do-catalogo.js` + `publicar-mods.js`: `--apk-campo app_beta|app_teste` (com testes).
- `ferramentas/alinhamento-16kb.js`: confere o alinhamento de 16 KB das .so (pasta, APK ou AAB).
- `gerar-aab-stable.sh`: monta, assina e confere o AAB do stable.

## Como compilar

```bash
# os sabores (debug): site = APK do site de hoje (0.3.x); stable = Play; beta = .beta; dev = .teste
bash ./gradlew :fusionApp:assembleSiteDebug :fusionApp:assembleStableDebug :fusionApp:assembleBetaDebug :fusionApp:assembleDevDebug
# AAB do stable com a chave de TESTE (só prova que monta; NÃO enviar)
bash gerar-aab-stable.sh C:/Users/chris/CriCri-PlayStore-teste/assinatura-TESTE.properties 0.4.0
# testes
bash ./gradlew :fusionApp:testStableDebugUnitTest :fusionApp:testBetaDebugUnitTest
node --test ferramentas/apk-do-catalogo.test.js
```

## O que é DELE fazer

1. Decidir a libunity do stable (bloqueio técnico: sem ela nenhum mod carrega no Among Us 2026.12.1) — ver ANALISE-ARQUITETURA.md.
2. Escolher mesmo pacote + chave do site (opção A, recomendada) ou chave do Google (B) — CANAIS-E-MIGRACAO.md.
3. Conta do Play Console pessoal (US$ 25), identidade, e-mail/telefone verificados.
4. Chave de upload dele; enviar a chave do site por PEPK (se A).
5. Publicar a política de privacidade num endereço público; aprovar os textos.
6. Gravar os 2 vídeos das declarações de serviço em primeiro plano.
7. Aprovar ícone 512 e banner (ou mandar arte nova).
8. Recrutar 20 testadores (≥ 12 por 14 dias seguidos) e montar o Grupo do Google.
9. Registrar o pacote `.beta` na verificação de desenvolvedor; atualizar o assetlinks.json do site (com o "pode").
10. Mandar a mensagem à All Of Us (licenças + libunity na Play).

## Evidências (06/12/2026, 05:20–05:55)

- **Compilação:** `assembleStableDebug`, `assembleBetaDebug`, `assembleDevDebug` → BUILD SUCCESSFUL.
- **Testes de unidade:** stable 201 testes, 0 falhas (40 pulados de propósito: autoatualização e catálogo do site); beta suíte inteira
  0 falhas; dev, os testes novos, 0 falhas. `node --test ferramentas/apk-do-catalogo.test.js` → 10/10.
- **AAB:** `build/play/CriCri-Mods-0.4.0-stable-TESTE-sem-codigo.aab` (46 MB, fora do git), `jar verified`, assinado por
  "CN=CriCri Mods TESTE (nao usar em producao)" SHA-256 CE:28:F5:33:…:4C:AF, tudo alinhado em 16 KB,
  sha256 `1566c073a1bb3c501c110c3def50ba3dfe8d38da54fd3beb524f9cc8a307f40a`. Manifesto do AAB: pacote `br.com.cricribr.mods`, 0.4.0,
  **sem** `REQUEST_INSTALL_PACKAGES` (o `DUMP` que aparece é só a proteção do receptor do profileinstaller do AndroidX).
- **Emulador** (AVD `CriCriPlayStore35`, Android 15, Pixel 7; nada no celular dele): os 3 instalados lado a lado, versionCode 40000,
  targetSdk 36. Em cada um: abre → boas-vindas (3 passos) → "Concordo, começar" → Início → aba Mods com 6 mods (CriCri Replay,
  Servidor CRICRI BR, Among Arms, CriCri Oficina, Otimização, Login). Reabrir não mostra as boas-vindas de novo.
  Logcat: o **stable não procurou o site**; beta e dev aceitaram o catálogo assinado nº 21 e baixaram os mods. `dumpsys package`:
  stable sem `REQUEST_INSTALL_PACKAGES`, beta/dev com.
  Capturas em `docs/play-store/capturas/` (stable-1…7, beta-1…3, dev-1…3, icones-gaveta).
- **Não provado:** JOGAR (o Among Us não está no emulador e, no stable, sem a libunity embutida o mod não carrega no 2026.12.1);
  instalar por cima do APK 0.3.7 do site (precisa da chave do site, que não é minha para usar).
