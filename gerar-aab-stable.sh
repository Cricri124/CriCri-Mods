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
# --ambiente (07/12, GERAR-AAB-FINAL.cmd): a chave vem de KEYSTORE_PATH/KEYSTORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD, so na memoria
if [[ "$assinatura" == "--ambiente" ]]; then
  [[ -f "${KEYSTORE_PATH:-}" && -n "${KEYSTORE_PASSWORD:-}" && -n "${KEY_ALIAS:-}" && -n "${KEY_PASSWORD:-}" ]] \
    || { echo "--ambiente: falta KEYSTORE_PATH (arquivo), KEYSTORE_PASSWORD, KEY_ALIAS ou KEY_PASSWORD" >&2; exit 66; }
  propriedade=()
else
  [[ -f "$assinatura" ]] || { echo "nao achei $assinatura" >&2; exit 66; }
  propriedade=("-PcricriAssinatura=$assinatura")
fi
[[ "$versao" =~ ^[0-9]{1,2}\.[0-9]{1,2}\.[0-9]{1,2}$ ]] || { echo "versao precisa ser X.Y.Z" >&2; exit 64; }
if [[ -n "$codigo" && ! "$codigo" =~ ^https:// ]]; then echo "o endereco do codigo precisa ser https://" >&2; exit 64; fi

bash ./gradlew --no-daemon :fusionApp:bundleStableRelease \
  "${propriedade[@]}" "-PcricriVersao=$versao" ${codigo:+"-PcricriSourceUrl=$codigo"} \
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
echo "== versionCode"
grep -ho 'android:versionCode="[0-9]*"' fusionApp/build/intermediates/merged_manifest/stableRelease/*/AndroidManifest.xml 2>/dev/null | head -1
echo "== 16 KB"
node ferramentas/alinhamento-16kb.js "build/play/$nome.aab" | tail -1
echo "== sha256"
sha256sum "build/play/$nome.aab"
echo "pronto: build/play/$nome.aab"
