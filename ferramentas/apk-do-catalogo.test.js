'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { lerOpcoesApk, prepararApk } = require('./apk-do-catalogo');

function pastaDeTeste(t) {
  const base = path.resolve(__dirname, '../build/testes-apk-catalogo');
  fs.mkdirSync(base, { recursive: true });
  const pasta = fs.mkdtempSync(path.join(base, 'caso-'));
  t.after(() => {
    assert.equal(path.dirname(pasta), base);
    fs.rmSync(pasta, { recursive: true, force: true });
  });
  return pasta;
}

function opcoes(arquivo, versao = '0.3.6', codigo = '10') {
  return lerOpcoesApk(['--apk', arquivo, '--apk-versao', versao, '--apk-codigo', codigo]);
}

test('sem opções de APK mantém exatamente o app anterior, sem criar arquivos', t => {
  const saida = path.join(pastaDeTeste(t), 'saida');
  const app = { versionCode: 10, versao: '0.3.6', url: 'https://cricribr.com.br/mods/CriCri-Mods-0.3.6.apk',
    sha256: 'a'.repeat(64), tamanho: 1234 };
  assert.equal(lerOpcoesApk(['--origem', 'mods']), null);
  assert.strictEqual(prepararApk(null, { app }, saida), app);
  assert.equal(prepararApk(null, { numero: 1 }, saida), undefined);
  assert.equal(prepararApk(null, null, saida), undefined);
  assert.equal(prepararApk(null, { app: null }, saida), null);
  assert.equal(fs.existsSync(saida), false);
});

test('exige as três opções com valores e recusa duplicatas', () => {
  for (const args of [
    ['--apk'], ['--apk', '--apk-versao', '0.3.6'], ['--apk', 'a.apk'],
    ['--apk-versao', '0.3.6', '--apk-codigo', '10'],
    ['--apk', 'a.apk', '--apk-versao', '0.3.6', '--apk-codigo'],
    ['--apk', 'a.apk', '--apk', 'b.apk', '--apk-versao', '0.3.6', '--apk-codigo', '10']
  ]) assert.throws(() => lerOpcoesApk(args), Error);
});

test('recusa versão/código/nome de arquivo fora do formato', () => {
  for (const versao of ['../0.3.6', '0.4.0', '0.3.x', '0.3.6?x', '0.3.' + '1'.repeat(21)])
    assert.throws(() => opcoes('a.apk', versao), /versao/);
  for (const codigo of ['0', '-1', '1.5', 'NaN', '10x', '2147483648', '9007199254740992'])
    assert.throws(() => opcoes('a.apk', '0.3.6', codigo), /codigo/);
  assert.throws(() => opcoes('a.zip'), /\.apk/);
});

test('copia o APK e usa somente os cinco campos lidos pelo Android', t => {
  const pasta = pastaDeTeste(t), arquivo = path.join(pasta, 'meu app.apk'), saida = path.join(pasta, 'saida');
  const bytes = Buffer.from('APK falso apenas para testar cópia e hash');
  fs.writeFileSync(arquivo, bytes);
  const app = prepararApk(opcoes(arquivo), null, saida);
  assert.deepEqual(app, { versionCode: 10, versao: '0.3.6',
    url: 'https://cricribr.com.br/mods/CriCri-Mods-0.3.6.apk',
    sha256: crypto.createHash('sha256').update(bytes).digest('hex'), tamanho: bytes.length });
  assert.deepEqual(fs.readFileSync(path.join(saida, 'CriCri-Mods-0.3.6.apk')), bytes);
  assert.deepEqual(prepararApk(opcoes(arquivo), { app }, saida), app);
});

test('recusa origem ausente, vazia ou diretório', t => {
  const pasta = pastaDeTeste(t), arquivo = path.join(pasta, 'app.apk'), saida = path.join(pasta, 'saida');
  assert.throws(() => prepararApk(opcoes(arquivo), null, saida), /ENOENT/);
  fs.writeFileSync(arquivo, '');
  assert.throws(() => prepararApk(opcoes(arquivo), null, saida), /400 MiB/);
  const dir = path.join(pasta, 'pasta.apk');
  fs.mkdirSync(dir);
  assert.throws(() => prepararApk(opcoes(dir), null, saida), /400 MiB/);
  assert.equal(fs.existsSync(saida), false);
});

test('recusa APK acima do limite antes de ler seu conteúdo', t => {
  const pasta = pastaDeTeste(t), arquivo = path.join(pasta, 'grande.apk'), saida = path.join(pasta, 'saida');
  const fd = fs.openSync(arquivo, 'w');
  try { fs.ftruncateSync(fd, 400 * 1024 * 1024 + 1); } finally { fs.closeSync(fd); }
  assert.throws(() => prepararApk(opcoes(arquivo), null, saida), /400 MiB/);
  assert.equal(fs.existsSync(saida), false);
});

test('preserva arquivo já preparado se outro APK reutilizar o nome', t => {
  const pasta = pastaDeTeste(t), arquivo = path.join(pasta, 'app.apk'), saida = path.join(pasta, 'saida');
  fs.writeFileSync(arquivo, 'original');
  prepararApk(opcoes(arquivo), null, saida);
  fs.writeFileSync(arquivo, 'mudou');
  assert.throws(() => prepararApk(opcoes(arquivo), null, saida), /outro conteúdo/);
  assert.equal(fs.readFileSync(path.join(saida, 'CriCri-Mods-0.3.6.apk'), 'utf8'), 'original');
});

test('exige código crescente para APK diferente e mantém versões anteriores', t => {
  const pasta = pastaDeTeste(t), arquivo = path.join(pasta, 'app.apk'), saida = path.join(pasta, 'saida');
  fs.writeFileSync(arquivo, 'versão 0.3.6');
  const app = prepararApk(opcoes(arquivo), null, saida);
  fs.writeFileSync(arquivo, 'versão 0.3.7');
  assert.throws(() => prepararApk(opcoes(arquivo, '0.3.7', '9'), { app }, saida), /aumente/);
  assert.throws(() => prepararApk(opcoes(arquivo, '0.3.7', '10'), { app }, saida), /aumente/);
  const novo = prepararApk(opcoes(arquivo, '0.3.7', '11'), { app }, saida);
  assert.equal(novo.versionCode, 11);
  assert.equal(fs.existsSync(path.join(saida, 'CriCri-Mods-0.3.6.apk')), true);
  assert.equal(fs.existsSync(path.join(saida, 'CriCri-Mods-0.3.7.apk')), true);
});

// (06/12/2026, canais) cada canal no seu campo do catálogo
test('canal Beta: --apk-campo app_beta lê e grava só o campo do Beta', t => {
  const pasta = pastaDeTeste(t), arquivo = path.join(pasta, 'beta.apk'), saida = path.join(pasta, 'saida');
  fs.writeFileSync(arquivo, Buffer.from('APK falso do beta'));
  const op = lerOpcoesApk(['--apk', arquivo, '--apk-versao', '0.4.0-beta', '--apk-codigo', '40000', '--apk-campo', 'app_beta']);
  assert.equal(op.campo, 'app_beta');
  const antigo = { versionCode: 11, versao: '0.3.7', url: 'https://cricribr.com.br/mods/CriCri-Mods-0.3.7.apk', sha256: 'b'.repeat(64), tamanho: 9 };
  const beta = prepararApk(op, { app: antigo }, saida);
  assert.equal(beta.versao, '0.4.0-beta');
  assert.equal(beta.url, 'https://cricribr.com.br/mods/CriCri-Mods-0.4.0-beta.apk');
  // o campo antigo não é tocado quando o APK é do Beta
  assert.strictEqual(prepararApk(null, { app: antigo, app_beta: beta }, saida, 'app'), antigo);
  assert.strictEqual(prepararApk(null, { app: antigo, app_beta: beta }, saida, 'app_beta'), beta);
});

test('canal: campo desconhecido e versão fora do formato do canal são recusados', () => {
  assert.throws(() => lerOpcoesApk(['--apk', 'a.apk', '--apk-versao', '0.4.0', '--apk-codigo', '1', '--apk-campo', 'app_play']), /apk-campo/);
  assert.throws(() => lerOpcoesApk(['--apk', 'a.apk', '--apk-versao', '0.4.0', '--apk-codigo', '1']), /0\.3\.x/);
  for (const versao of ['0.4', '0.4.0-rc', '100.0.0', '0.4.0/../x'])
    assert.throws(() => lerOpcoesApk(['--apk', 'a.apk', '--apk-versao', versao, '--apk-codigo', '1', '--apk-campo', 'app_beta']), /versao/);
});
