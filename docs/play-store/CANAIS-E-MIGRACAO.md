# Canais Stable / Beta / Dev, versões, atualização e migração

06/12/2026, frente 8. Implementado em `fusionApp/build.gradle.kts` (sabores na dimensão `canal`).

## Os três canais

| | **Stable** (loja) | **Beta** (site) | **Dev** (teste) |
|---|---|---|---|
| Onde | Google Play (AAB) | APK em cricribr.com.br | só cabo/adb, nunca distribuído |
| Pacote | `br.com.cricribr.mods` | `br.com.cricribr.mods.beta` | `br.com.cricribr.mods.teste` |
| Nome na tela | CriCri Mods | CriCri Mods Beta (ícone com etiqueta BETA) | CriCri Mods TESTE (etiqueta TESTE) |
| `ALLOW_RUNTIME_DOWNLOADS` | **false, fixo** | true (padrão) | true (padrão) |
| `MODS_URL` (catálogo de mods) | **vazio** | `https://cricribr.com.br/mods/` | idem, ou `-PcricriModsUrl=` do teste |
| Atualização do app | só pela Play | campo `app_beta` do catálogo assinado | campo `app_teste` |
| `REQUEST_INSTALL_PACKAGES` | **removida** | sim | sim |
| `BuildConfig.CANAL` | `"stable"` | `"beta"` | `"dev"` |
| Tarefa do build | `:fusionApp:bundleStableRelease` | `:fusionApp:assembleBetaRelease` | `:fusionApp:assembleDevDebug` |

Os APKs antigos do site (0.3.x, pacote `br.com.cricribr.mods`) continuam lendo o campo `app` do catálogo; por isso cada canal novo tem o
seu campo e um APK de um canal nunca é oferecido a outro (o instalador também recusa pacote diferente: `setAppPackageName`).

## Versão

- `versionName` = `-PcricriVersao=X.Y.Z` (padrão 0.4.0). Beta ganha `-beta`, Dev `-dev`.
- `versionCode` = `X*1.000.000 + Y*10.000 + Z*100 + cricriBuild` → 0.4.0 = **40000**. Sempre maior que os 1…11 já usados no site,
  então a versão da Play passa por cima do APK antigo (quando a assinatura bate, ver abaixo).
- Os três canais usam o mesmo número para a mesma versão do código (pacotes diferentes não disputam versionCode).
- Refazer a mesma versão (só para a Play, que não aceita repetir): `-PcricriBuild=1`.

## Compatibilidade entre versões

- Dados ficam por pacote: Stable, Beta e Dev nunca misturam pasta, login, chave do CRICRI BR nem mods.
- Instalar o Beta não mexe no Stable e vice-versa (podem ficar os dois; o ícone diz qual é qual).
- Mods: o mesmo DLL roda nos três; o Stable só tem os embutidos naquela versão.
- App Link `https://cricribr.com.br/f/<código>`: cada pacote que declara o link precisa estar no `/.well-known/assetlinks.json` do site
  com o certificado dele. Com Stable e Beta instalados, o Android pergunta qual abrir (os dois verificados) — esperado.

## DECISÃO DELE (06/12/2026): opção A, "A, chave do site"

Stable = o mesmo pacote `br.com.cricribr.mods`, assinado pela Play com a chave do site (Play App Signing, enviada por PEPK). Quem tem o
APK do site recebe a versão da Play por cima, sem perder login nem escolhas. A chave de UPLOAD é outra, nova, também dele. Ninguém além
dele lê, imprime ou move a chave e as senhas: os passos abaixo são para ELE fazer.

### Passo a passo dele no Play Console (quando a conta for aprovada)

1. Criar o app: Play Console → Criar app → nome "CriCri Mods", app, gratuito. O pacote `br.com.cricribr.mods` fica fixo no 1º envio.
2. Chave de assinatura (antes do 1º envio): Testar e lançar → Configuração → Assinatura de apps → "Mudar chave de assinatura do app" →
   "Exportar e enviar uma chave de um repositório Java (Java keystore)". O Console mostra o botão para baixar o `pepk.jar` e a chave
   pública de criptografia, e o comando pronto para copiar: rode no PC dele, na pasta do keystore do site, e digite as senhas quando
   pedir (nunca em arquivo, chat ou print). Envie o arquivo .zip que ele gerar e confirme.
3. Chave de upload (nova): no PC dele, `keytool -genkeypair -v -keystore upload-cricri.jks -alias upload -keyalg RSA -keysize 4096
   -validity 10000`; exportar só o certificado: `keytool -export -rfc -keystore upload-cricri.jks -alias upload -file upload_certificate.pem`
   e enviar o .pem quando o Console pedir. Guardar o upload-cricri.jks e a senha em 2 lugares (o PEPK não volta: perdeu a de upload, o
   Google troca; perdeu a do site, não tem volta).
4. Conferir: Assinatura de apps → o "Certificado da chave de assinatura" tem que ser o SHA-256 DF:22:56:E7:…:19:F1 (o mesmo do APK 0.3.7).
5. Build do AAB: `-PcricriAssinatura=<arquivo .properties com a chave de UPLOAD>` (CHECKLIST e seção Assinatura abaixo).

### O que a versão do site precisa (antes da Play)

- versionCode: o do site é 11 (0.3.7) e o Stable começa em 40000 (0.4.0): a Play passa por cima. Regra daqui em diante: o APK do site no
  pacote `br.com.cricribr.mods` nunca chega a 40000 (o sabor `site` fica na linha 0.3.x).
- Aviso de migração: uma última 0.3.x do site com "O CriCri Mods agora está na Play Store" (migração, passo 1). Sai com a chave do site e
  a senha do catálogo, que são dele.
- Depois da Play no ar: tirar o campo `app` do catálogo estável (para o site não oferecer APK por cima da Play).

## Mesmo pacote com Play App Signing x pacote separado — recomendação (a escolha é DELE)

**Recomendo: Stable = `br.com.cricribr.mods` na Play, assinado pela Play com a MESMA chave do site (enviada por PEPK); Beta = pacote
separado `br.com.cricribr.mods.beta`.**

| Opção | Prós | Contras |
|---|---|---|
| **A. Stable = mesmo pacote do site, com a chave do site enviada à Play (PEPK)** ✅ | quem tem o APK 0.3.x recebe a versão da Play POR CIMA, sem perder login/dados; assetlinks.json não muda; o pacote já registrado na verificação de desenvolvedor | a chave sai do PC dele e passa a ficar também no Google (não volta); não dá para "trocar" depois sem upgrade de chave |
| B. Stable = mesmo pacote, chave gerada pelo Google | chave nunca sai do Google; upgrade fácil | quem tem o APK do site precisa DESINSTALAR para instalar da Play (perde login, chave, preferências); assetlinks.json ganha outro certificado |
| C. Stable = pacote novo (`.play`) | nenhum conflito | dois "CriCri Mods" na mesma tela; nome feio; perde o pacote já registrado |
| Beta no MESMO pacote do Stable | um só app | um APK que baixa código com o MESMO pacote da Play: confunde a revisão ("versão escondida"), briga de atualização Play x site, risco de política |

A chave do site vale até 2054 (exigência: depois de 22/10/2033) e é RSA 4096 — serve para o PEPK. Conferido no certificado PÚBLICO do
APK 0.3.7 (SHA-256 DF:22:56:E7:…:19:F1), sem tocar no keystore.

## Plano de migração de quem já tem o APK do site

1. **Antes da Play:** sai uma última versão do site no pacote antigo (`br.com.cricribr.mods`, campo `app` do catálogo) com um aviso:
   "O CriCri Mods agora está na Play Store. Quer os mods antes de todo mundo? Instale o CriCri Mods Beta." (texto a escrever junto com
   a sessão das telas; nada publicado).
2. **Play no ar (opção A):** a Play oferece a versão 0.4.x por cima (mesma assinatura, versionCode maior). Login, chave e escolhas ficam.
   Mods que vinham do catálogo e não estão embutidos no Stable deixam de carregar (a `Integridade` tira o que não é oficial daquela
   versão) — a tela de boas-vindas da loja explica que mod novo chega por atualização. O catálogo e os DLLs que o APK antigo
   baixou continuam na pasta, mas o Stable **não lê nem executa** nada deles (`ModsRemotos.atual()`/`baixado()` devolvem null quando o
   catálogo está desligado; provado em `CanalDoAppNaLojaTest`).
3. **Quem quer rapidez:** instala o Beta (pacote novo, ao lado). Precisa conectar a conta de novo no Beta (dados são por pacote).
4. **Depois:** o campo `app` do catálogo some (para de oferecer APK ao pacote da loja); o site passa a mandar para a Play e oferece o
   Beta como opção avançada.
5. Se ele escolher a opção B: o passo 2 vira "desinstale o app do site e instale pela Play" (com aviso na última versão do site).

## Assinatura

- `-PcricriAssinatura=<arquivo.properties>` com `storeFile`, `storePassword`, `keyAlias`, `keyPassword` (fora do repositório). Sem ele, as
  variáveis de ambiente antigas (`KEYSTORE_PATH`…) que o `gerar-apk-final.ps1` usa.
- **Chave de TESTE** (gerada por esta sessão, não é a dele): `C:\Users\chris\CriCri-PlayStore-teste\` (`upload-TESTE.jks` +
  `assinatura-TESTE.properties`, senha pública de propósito). Só prova que o AAB/APK de release monta e assina.
- Na Play: a chave de UPLOAD é uma chave nova dele (keytool), separada da chave de assinatura do app (a do site, via PEPK, opção A).

## 4º sabor: `site` (06/12, depois do merge do canal BETA da sessão do link)

O APK do site no pacote principal (`br.com.cricribr.mods`, linha 0.3.x) continua existindo até a Play assumir o pacote (passo 4 acima),
e é nele que a sessão do link trabalha. Por isso há o sabor **site**: igual ao app de antes dos sabores (versionCode/versionName do
`defaultConfig`, hoje 11 / 0.3.7; catálogo `app`; canal Estável/Beta trocável; baixa as peças da Unity). `gerar-apk-final.ps1`
(`assembleSiteRelease`), `compilar-debug.sh` (`testSiteDebugUnitTest assembleSiteDebug`) e `testar-no-celular.ps1`
(`apk\site\debug\fusionApp-site-debug.apk`) montam esse sabor. Stable/beta/dev usam `-PcricriVersao` (0.4.0 → 40000).
