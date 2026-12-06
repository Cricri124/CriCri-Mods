# Plano de distribuição do Beta (APK do site)

06/12/2026. Decisão dele (06/12): "Por mim é play store, mesmo demorando pra instalar, daria pra fazer um apk de beta pra atualizar mods
mais rápido".

## O que é

- App **CriCri Mods Beta**, pacote `br.com.cricribr.mods.beta`, ícone com etiqueta BETA, instalável ao lado do da loja.
- Baixa do site o catálogo assinado (ECDSA P-256, chave pública fixa no app, anti-rollback, sha256 por arquivo) e os mods novos, sem
  esperar a revisão da Play.
- Se atualiza pelo campo **`app_beta`** do mesmo catálogo (não o `app` antigo, que continua servindo só aos 0.3.x).
- É fora da Play: as regras da Play não se aplicam ao APK do site, mas valem a verificação de desenvolvedor do Android (pacote
  registrado com a chave) e o Play Protect.

## Como sai uma versão Beta (nada disso foi executado — publicar só com o "pode" dele)

1. Build: `gradlew :fusionApp:assembleBetaRelease -PcricriVersao=X.Y.Z -PcricriSourceUrl=<código da versão>` com a chave do SITE
   (`gerar-apk-final.ps1` precisa ganhar o sabor; ver pendências).
2. Registrar `br.com.cricribr.mods.beta` na verificação de desenvolvedor (Android Developer Console / Play Console) com a mesma chave
   do site — é um pacote novo (DELE).
3. `node ferramentas/publicar-mods.js --apk <apk> --apk-versao X.Y.Z-beta --apk-codigo N --apk-campo app_beta` → gera o catálogo com o
   campo do Beta (opção `--apk-campo` nova, ver `apk-do-catalogo.js`).
4. Conferir (`confere-mods.js`) e subir a pasta /mods/ com o "pode" dele (regra: produção só de madrugada, 1x por dia).
5. `assetlinks.json` do site: acrescentar o pacote `.beta` com o certificado do site (para o link da fila abrir o Beta).

## Quem recebe

- Página "Baixar" do site: botão principal = Play Store; abaixo, "Quer os mods antes de todo mundo? Baixe o Beta" com o aviso: versão
  de teste, pode ter defeito, precisa permitir instalar de fonte desconhecida.
- Mod novo: entra primeiro no Beta (horas), depois de 3–7 dias sem queda vai embutido numa versão do Stable para a Play.

## Ciclo de um mod

`desenvolve → Dev (.teste, cabo) → Beta (site, catálogo) → 3–7 dias estável → embutido no Stable → teste interno da Play → produção`
