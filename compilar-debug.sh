#!/usr/bin/env bash
# Execute no Git Bash: bash compilar-debug.sh
# Usa o wrapper da raiz e somente as tarefas DEBUG do módulo fusionApp.
set -euo pipefail

projeto_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd -- "$projeto_dir"

if [[ ! -f gradlew || ! -f gradle/wrapper/gradle-wrapper.jar ]]; then
    printf '%s\n' 'Não achei o wrapper Gradle completo na raiz do projeto.' >&2
    exit 1
fi
if [[ ! -f fusionApp/build.gradle.kts ]]; then
    printf '%s\n' 'Não achei o módulo fusionApp.' >&2
    exit 1
fi
if (( $# > 0 )); then
    printf '%s\n' 'Este script não recebe argumentos: compila DEBUG e roda os testes de unidade.' >&2
    exit 1
fi

# Falhe antes de produzir o APK se um teste quebrar. Não aciona tarefa release.
mkdir -p fusionApp/build
bash ./gradlew --no-daemon --stacktrace :fusionApp:testSiteDebugUnitTest :fusionApp:assembleSiteDebug 2>&1 | tee fusionApp/build/compilacao-debug.log

printf '%s\n' \
    'APK debug: fusionApp/build/outputs/apk/site/debug/' \
    'Relatório dos testes: fusionApp/build/reports/tests/testSiteDebugUnitTest/index.html' \
    'Imagens dos testes de tela: fusionApp/build/telas/'
