#!/usr/bin/env bash
# CriCri Mods (06/12/2026): monta o AAB do canal STABLE (Google Play), confere e guarda em build/play/.
# Uso (Git Bash, da raiz):
#   bash gerar-aab-stable.sh <assinatura.properties> <versao X.Y.Z> [<endereco do codigo desta versao>]
# - assinatura.properties: storeFile, storePassword, keyAlias, keyPassword (a chave de UPLOAD dele; ou a de TESTE desta sessao em
#   C:\Users\chris\CriCri-PlayStore-teste\assinatura-TESTE.properties, que so prova que monta).
# - sem o endereco do codigo (GPL), o AAB sai marcado como TESTE e NAO pode ir para a Play.
# - CRICRI_FAIXA=teste-fechado no ambiente: o AAB do TESTE FECHADO (Tester Fundador, tools/TesterFundador.java). Sem ela, o de producao.
# Nao envia nada para lugar nenhum.
set -euo pipefail
raiz="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd -- "$raiz"
if (( $# < 2 )); then echo "uso: bash gerar-aab-stable.sh <assinatura.properties> <versao> [<endereco do codigo>]" >&2; exit 64; fi
assinatura="$1"; versao="$2"; codigo="${3:-}"
[[ -f "$assinatura" ]] || { echo "nao achei $assinatura" >&2; exit 66; }
[[ "$versao" =~ ^[0-9]{1,2}\.[0-9]{1,2}\.[0-9]{1,2}$ ]] || { echo "versao precisa ser X.Y.Z" >&2; exit 64; }
if [[ -n "$codigo" && ! "$codigo" =~ ^https:// ]]; then echo "o endereco do codigo precisa ser https://" >&2; exit 64; fi

bash ./gradlew --no-daemon :fusionApp:bundleStableRelease \
  "-PcricriAssinatura=$assinatura" "-PcricriVersao=$versao" ${codigo:+"-PcricriSourceUrl=$codigo"} \
  ${CRICRI_FAIXA:+"-PcricriFaixa=$CRICRI_FAIXA"}

aab="fusionApp/build/outputs/bundle/stableRelease/fusionApp-stable-release.aab"
[[ -f "$aab" ]] || { echo "o AAB nao saiu" >&2; exit 1; }
mkdir -p build/play
nome="CriCri-Mods-$versao-stable${codigo:+}${CRICRI_FAIXA:+-$CRICRI_FAIXA}"
[[ -z "$codigo" ]] && nome="$nome-TESTE-sem-codigo"
cp -f "$aab" "build/play/$nome.aab"

echo "== assinatura do AAB"
"${JAVA_HOME:?JAVA_HOME}/bin/jarsigner" -verify "build/play/$nome.aab" | grep -E "verified|unsigned"
"$JAVA_HOME/bin/keytool" -printcert -jarfile "build/play/$nome.aab" | grep -E "SHA256:|Propriet|Owner" | head -2
echo "== 16 KB"
node ferramentas/alinhamento-16kb.js "build/play/$nome.aab" | tail -1
echo "== sha256"
sha256sum "build/play/$nome.aab"
echo "pronto: build/play/$nome.aab"
