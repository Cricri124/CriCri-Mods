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
- `src/stable/AndroidManifest.xml`: tira `REQUEST_INSTALL_PACKAGES`.
- `src/beta`, `src/dev`: nome do app, ícone com etiqueta BETA/TESTE (`ferramentas/gerar-icones-canal.ps1`, só a arte dele + texto) e
  os textos das boas-vindas que mudam por canal.
- `BoasVindasActivity` + `activity_boas_vindas.xml` + `strings_boas_vindas.xml`: boas-vindas da 1ª abertura em 3 passos (o que é, como
  funciona, **Seus dados** = aviso claro exigido pela Play), política de privacidade inteira dentro do app, aviso de não afiliação.
  Gancho de 1 linha em `SelectorActivity.onCreate`.
- Abertura (splash): Android 7–11 ganha a arte no meio da tela (`drawable/abertura.xml`, tema `Theme.CriCriMods.Abertura`); 12+ já
  usava a SplashScreen do sistema.
- `ModsRemotos.CAMPO_APP`: cada canal lê o seu campo do catálogo (`app` antigo, `app_beta`, `app_teste`; o stable nenhum).
- `ferramentas/apk-do-catalogo.js` + `publicar-mods.js`: `--apk-campo app_beta|app_teste` (com testes).
- `ferramentas/alinhamento-16kb.js`: confere o alinhamento de 16 KB das .so (pasta, APK ou AAB).
- `gerar-aab-stable.sh`: monta, assina e confere o AAB do stable.

## Como compilar

```bash
# os três sabores (debug)
bash ./gradlew :fusionApp:assembleStableDebug :fusionApp:assembleBetaDebug :fusionApp:assembleDevDebug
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

## Evidências

(preenchido ao fim da frente — ver também `C:\Users\chris\CriCri-Operacao-2.0\frentes\play-store.md`)
