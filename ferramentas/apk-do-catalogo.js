'use strict';
// Só prepara o arquivo e o campo app. Não lê chaves, não assina e não envia nada.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const LIMITE_APK = 400 * 1024 * 1024; // AtualizacaoDoApp.LIMITE_APK
const OPCOES = ['--apk', '--apk-versao', '--apk-codigo'];

// (06/12) canal 'beta': a versão pode ter o sufixo -betaN (0.3.8-beta1) e o APK fica em /mods/beta/.
function lerOpcoesApk(args, canal) {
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
  if (OPCOES.some(nome => valores[nome] === undefined))
    throw new Error('use --apk <arquivo> --apk-versao 0.3.x --apk-codigo N juntos');
  const versao = valores['--apk-versao'];
  const formato = canal === 'beta' ? /^0\.3\.\d+-beta\d+$/ : /^0\.3\.\d+$/;
  if (!formato.test(versao) || versao.length > 20)
    throw new Error(canal === 'beta' ? '--apk-versao do beta deve ser 0.3.x-betaN' : '--apk-versao deve ser 0.3.x');
  const codigo = valores['--apk-codigo'];
  if (!/^[1-9]\d*$/.test(codigo) || !Number.isSafeInteger(Number(codigo)) || Number(codigo) > 2147483647)
    throw new Error('--apk-codigo deve ser um inteiro positivo de até 2147483647');
  const arquivo = path.resolve(valores['--apk']);
  if (!/\.apk$/i.test(arquivo)) throw new Error('--apk deve apontar para um arquivo .apk');
  return { arquivo, versao, versionCode: Number(codigo) };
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

function prepararApk(opcoes, catalogoAnterior, saida, canal) {
  const anterior = catalogoAnterior ? catalogoAnterior.app : undefined;
  if (!opcoes) return anterior;
  const stat = fs.statSync(opcoes.arquivo);
  if (!stat.isFile() || stat.size <= 0 || stat.size > LIMITE_APK)
    throw new Error('o APK deve ser um arquivo de 1 byte até 400 MiB');
  const nome = 'CriCri-Mods-' + opcoes.versao + '.apk';
  const app = {
    versionCode: opcoes.versionCode,
    versao: opcoes.versao,
    url: 'https://cricribr.com.br/mods/' + (canal === 'beta' ? 'beta/' : '') + nome,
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

module.exports = { lerOpcoesApk, prepararApk };
