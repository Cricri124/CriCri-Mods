'use strict';
// Só prepara o arquivo e o campo app. Não lê chaves, não assina e não envia nada.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const LIMITE_APK = 400 * 1024 * 1024; // AtualizacaoDoApp.LIMITE_APK
const OPCOES = ['--apk', '--apk-versao', '--apk-codigo', '--apk-campo'];
// (06/12/2026, canais) cada canal lê o seu campo do catálogo: "app" = APKs do site até 0.3.x (pacote br.com.cricribr.mods),
// "app_beta" = CriCri Mods Beta (br.com.cricribr.mods.beta), "app_teste" = app de teste. O Stable (Play) não lê nenhum.
const CAMPOS_APP = ['app', 'app_beta', 'app_teste'];

function lerOpcoesApk(args) {
  const valores = {};
  for (let i = 0; i < args.length; i++) {
    if (!OPCOES.includes(args[i])) continue;
    const nome = args[i], valor = args[i + 1];
    if (valores[nome] !== undefined) throw new Error(nome + ' foi informado mais de uma vez');
    if (!valor || valor.startsWith('--')) throw new Error('falta o valor de ' + nome);
    valores[nome] = valor;
    i++;
  }
  if (Object.keys(valores).length === 0) return null;
  if (OPCOES.filter(nome => nome !== '--apk-campo').some(nome => valores[nome] === undefined))
    throw new Error('use --apk <arquivo> --apk-versao X.Y.Z --apk-codigo N juntos (e, se quiser, --apk-campo)');
  const campo = valores['--apk-campo'] || 'app';
  if (!CAMPOS_APP.includes(campo)) throw new Error('--apk-campo deve ser um de: ' + CAMPOS_APP.join(', '));
  const versao = valores['--apk-versao'];
  // "app" (pacote antigo do site) segue só 0.3.x; os canais novos aceitam X.Y.Z com o sufixo do canal
  const formato = campo === 'app' ? /^0\.3\.\d+$/ : /^\d{1,2}\.\d{1,2}\.\d{1,2}(-(beta|dev))?$/;
  if (!formato.test(versao) || versao.length > 20)
    throw new Error(campo === 'app' ? '--apk-versao deve ser 0.3.x' : '--apk-versao deve ser X.Y.Z, X.Y.Z-beta ou X.Y.Z-dev');
  const codigo = valores['--apk-codigo'];
  if (!/^[1-9]\d*$/.test(codigo) || !Number.isSafeInteger(Number(codigo)) || Number(codigo) > 2147483647)
    throw new Error('--apk-codigo deve ser um inteiro positivo de até 2147483647');
  const arquivo = path.resolve(valores['--apk']);
  if (!/\.apk$/i.test(arquivo)) throw new Error('--apk deve apontar para um arquivo .apk');
  return { arquivo, versao, versionCode: Number(codigo), campo };
}

function hashArquivo(arquivo) {
  const fd = fs.openSync(arquivo, 'r');
  try {
    const hash = crypto.createHash('sha256');
    const buffer = Buffer.alloc(1024 * 1024);
    let n;
    while ((n = fs.readSync(fd, buffer, 0, buffer.length, null)) > 0) hash.update(buffer.subarray(0, n));
    return hash.digest('hex');
  } finally { fs.closeSync(fd); }
}

function prepararApk(opcoes, catalogoAnterior, saida, campo) {
  campo = campo || (opcoes && opcoes.campo) || 'app';
  const anterior = catalogoAnterior ? catalogoAnterior[campo] : undefined;
  if (!opcoes) return anterior;
  const stat = fs.statSync(opcoes.arquivo);
  if (!stat.isFile() || stat.size <= 0 || stat.size > LIMITE_APK)
    throw new Error('o APK deve ser um arquivo de 1 byte até 400 MiB');
  const nome = 'CriCri-Mods-' + opcoes.versao + '.apk';
  const app = {
    versionCode: opcoes.versionCode,
    versao: opcoes.versao,
    url: 'https://cricribr.com.br/mods/' + nome,
    sha256: hashArquivo(opcoes.arquivo),
    tamanho: stat.size
  };
  if (anterior && (app.versionCode < anterior.versionCode
      || (app.versionCode === anterior.versionCode
          && (app.versao !== anterior.versao || app.sha256 !== anterior.sha256 || app.tamanho !== anterior.tamanho))))
    throw new Error('o APK mudou: aumente --apk-versao e --apk-codigo em relação ao catálogo anterior');
  const destino = path.join(saida, nome);
  if (fs.existsSync(destino)) {
    if (hashArquivo(destino) !== app.sha256) throw new Error(nome + ' já existe com outro conteúdo: aumente a versão do APK');
  } else {
    fs.mkdirSync(saida, { recursive: true });
    fs.copyFileSync(opcoes.arquivo, destino, fs.constants.COPYFILE_EXCL);
  }
  // O hash e o tamanho do catálogo descrevem a cópia que será servida, mesmo se a origem mudar durante a cópia.
  if (fs.statSync(destino).size !== app.tamanho || hashArquivo(destino) !== app.sha256)
    throw new Error('a cópia do APK não confere; verifique o arquivo de origem e a pasta de saída');
  return app;
}

module.exports = { lerOpcoesApk, prepararApk, CAMPOS_APP };
