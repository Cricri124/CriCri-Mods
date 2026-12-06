'use strict';
// (06/12/2026) O canal BETA do publicar-mods.js, de ponta a ponta, com uma chave feita só para o teste (a real nunca é lida aqui):
// catálogo em <saída>/beta com "canal":"beta" assinado, número próprio, APK 0.3.x-betaN em /mods/beta/, e a pasta de um canal recusa o
// catálogo do outro. Rodar: node --test ferramentas/*.test.js
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFileSync } = require('node:child_process');

const SCRIPT = path.resolve(__dirname, 'publicar-mods.js');

function preparar(t) {
  const base = path.resolve(__dirname, '../build/testes-canal-beta');
  fs.mkdirSync(base, { recursive: true });
  const pasta = fs.mkdtempSync(path.join(base, 'caso-'));
  t.after(() => {
    assert.equal(path.dirname(pasta), base);
    fs.rmSync(pasta, { recursive: true, force: true });
  });
  const { privateKey, publicKey } = crypto.generateKeyPairSync('ec', { namedCurve: 'P-256' });
  const chaves = path.join(pasta, 'chaves');
  fs.mkdirSync(chaves);
  const chave = path.join(chaves, 'catalogo-mods-privada.pem');
  fs.writeFileSync(chave, privateKey.export({ type: 'pkcs8', format: 'pem' }));
  fs.writeFileSync(path.join(chaves, 'catalogo-mods-publica.txt'), publicKey.export({ type: 'spki', format: 'der' }).toString('base64'));
  const origem = path.join(pasta, 'origem');
  fs.mkdirSync(origem);
  const dll = Buffer.from('replay beta de teste');
  fs.writeFileSync(path.join(origem, 'CriCriReplay.dll'), dll);
  fs.writeFileSync(path.join(origem, 'mods.json'), JSON.stringify({ mods: [{
    id: 'com.cricri.replay', name: 'CriCri Replay', version: '1.10.0-beta1', file: 'CriCriReplay.dll', description: 'teste',
  }] }));
  const mods = path.join(pasta, 'publicar', 'mods');
  return { pasta, chave, publicKey, origem, mods };
}

function rodar(c, ...extra) {
  return execFileSync(process.execPath, [SCRIPT, '--chave', c.chave, '--origem', c.origem, ...extra],
    { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] });
}

function lido(c, pasta) {
  const json = fs.readFileSync(path.join(pasta, 'catalogo.json'));
  const sig = Buffer.from(fs.readFileSync(path.join(pasta, 'catalogo.json.sig'), 'utf8').trim(), 'base64');
  assert.ok(crypto.verify('sha256', json, c.publicKey, sig), 'assinatura do catálogo');
  return JSON.parse(json.toString('utf8'));
}

test('o beta vai para <saída>/beta com canal assinado e número próprio; o estável não muda', t => {
  const c = preparar(t);
  const beta = path.join(c.mods, 'beta');
  rodar(c, '--saida', c.mods);                 // estável n 1
  rodar(c, '--saida', c.mods);                 // estável n 2
  rodar(c, '--canal', 'beta', '--saida', beta); // beta n 1
  const e = lido(c, c.mods), b = lido(c, beta);
  assert.equal(e.canal, undefined, 'o estável continua sem o campo (apps antigos)');
  assert.equal(e.numero, 2);
  assert.equal(b.canal, 'beta');
  assert.equal(b.numero, 1, 'o número do beta é dele');
  assert.equal(b.mods[0].url, 'CriCriReplay-1.10.0-beta1.dll');
  assert.ok(fs.existsSync(path.join(beta, 'CriCriReplay-1.10.0-beta1.dll')));
});

test('a pasta de um canal recusa o catálogo do outro', t => {
  const c = preparar(t);
  rodar(c, '--saida', c.mods);
  assert.throws(() => rodar(c, '--canal', 'beta', '--saida', c.mods), /catalogo do canal estavel, nao do beta/);
  const beta = path.join(c.mods, 'beta');
  rodar(c, '--canal', 'beta', '--saida', beta);
  assert.throws(() => rodar(c, '--saida', beta), /catalogo do canal beta, nao do estavel/);
  assert.throws(() => rodar(c, '--canal', 'alpha', '--saida', beta), /--canal e "estavel" ou "beta"/);
});

test('o APK beta aceita 0.3.x-betaN e fica em /mods/beta/; o estável continua exigindo 0.3.x', t => {
  const c = preparar(t);
  const apk = path.join(c.pasta, 'app-beta.apk');
  fs.writeFileSync(apk, Buffer.from('apk beta de teste'));
  const beta = path.join(c.mods, 'beta');
  rodar(c, '--canal', 'beta', '--saida', beta, '--apk', apk, '--apk-versao', '0.3.8-beta1', '--apk-codigo', '12');
  const b = lido(c, beta);
  assert.equal(b.app.versao, '0.3.8-beta1');
  assert.equal(b.app.url, 'https://cricribr.com.br/mods/beta/CriCri-Mods-0.3.8-beta1.apk');
  assert.ok(fs.existsSync(path.join(beta, 'CriCri-Mods-0.3.8-beta1.apk')));
  assert.throws(() => rodar(c, '--saida', c.mods, '--apk', apk, '--apk-versao', '0.3.8-beta1', '--apk-codigo', '12'), /deve ser 0\.3\.x/);
});
