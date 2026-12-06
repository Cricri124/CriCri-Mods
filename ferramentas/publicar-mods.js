#!/usr/bin/env node
// CriCri Mods: prepares the mods folder for the site (https://cricribr.com.br/mods/), so a mod reaches the players
// WITHOUT a new APK. Writes catalogo.json (numbered, signed), catalogo.json.sig and the DLLs with the version in their
// names. Nothing is sent anywhere: the CRICRI BR session uploads the folder, and only with the CriCri's "pode".
//
//   node ferramentas/publicar-mods.js                       the mods inside the app (fusionApp/src/main/assets/mods)
//   node ferramentas/publicar-mods.js --origem <pasta>      another mods.json + DLLs (a mod update)
//   node ferramentas/publicar-mods.js --retirar <id>        emergency: takes that mod out of every phone
//   node ferramentas/publicar-mods.js --apk <arquivo> --apk-versao 0.3.x --apk-codigo N
//     Copia o APK para a saída e inclui app no catálogo. Sem essas opções, mantém o app anterior.
//   node ferramentas/publicar-mods.js --nova-chave          new signing key (then the app needs a new APK)
//   node ferramentas/publicar-mods.js --canal beta [...]    (06/12) o canal BETA: outro catálogo, assinado com a MESMA chave, em
//     <saída>/beta (servido em /mods/beta/), com "canal":"beta" dentro da parte assinada e número próprio. Só quem escolhe Beta no
//     app lê. --apk aceita 0.3.x-betaN. Sem --canal, nada muda (estável).
//
// Rules the app enforces (ModsRemotos.java): signature with the key fixed in the APK, "numero" never goes down,
// sha256 of every DLL, plain file names. Rules for the mods themselves (the CRICRI BR rule for public mods):
// a DLL on the site is public and can be decompiled, so it never builds game packets (no Hazel) and talks to the
// server only through /api/mod/* with the account key.
//
// What came in a version (the CriCri, 13/11: "quando eu clico no mod aparece, quando foi atualizado, oque chegou").
// In mods.json, next to "version", optional:
//     "novidades": ["Frase curta do que chegou nesta versão.", "Outra."]      1 to 8 sentences, up to 160 characters each
// They are signed with the catalog. When the version goes up, write the new version's sentences (the same list as the
// last catalog's is refused: they would be the old version's) or take the field out. "atualizado" (YYYY-MM-DD) is
// written here, never by hand: the day this version first went out (kept while the version stays the same). The app
// lights "Atualizado" on the mod until the person opens it, and shows the day and the sentences in its details.
'use strict';
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const REPO = path.resolve(__dirname, '..');
const args = process.argv.slice(2);
const { lerOpcoesApk, prepararApk } = require('./apk-do-catalogo');
function opcao(nome, padrao) {
  const i = args.indexOf(nome);
  return i >= 0 && i + 1 < args.length ? args[i + 1] : padrao;
}
const CANAL = opcao('--canal', 'estavel');
if (CANAL !== 'estavel' && CANAL !== 'beta') falhar('--canal e "estavel" ou "beta"');
let opcoesApk;
try { opcoesApk = lerOpcoesApk(args, CANAL); }
catch (e) { falhar(e.message); }
function varias(nome) {
  const r = [];
  args.forEach((a, i) => { if (a === nome && i + 1 < args.length) r.push(args[i + 1]); });
  return r;
}

const PASTA_CHAVES = path.join(require('os').homedir(), 'CriCri-Mods-chaves');   // never inside the repository
const CHAVE = opcao('--chave', path.join(PASTA_CHAVES, 'catalogo-mods-privada.pem'));
const PUBLICA = path.join(path.dirname(CHAVE), 'catalogo-mods-publica.txt');
const ORIGEM = opcao('--origem', path.join(REPO, 'fusionApp/src/main/assets/mods'));
const SAIDA_ESTAVEL = path.join(require('os').homedir(), 'CriCri-Mods-publicar', 'mods');
const SAIDA = opcao('--saida', CANAL === 'beta' ? path.join(SAIDA_ESTAVEL, 'beta') : SAIDA_ESTAVEL);
// a test build (fake friends, test server, test news) must never be signed: mods-de-teste.js leaves this mark while one is in the assets
const MARCA_TESTE = path.join(REPO, 'fusionApp/build/mods-de-teste.txt');
const PROIBIDO_NAS_DLLS = ['CriarMentira', '22034', 'Notícia de teste'];
const NOME_SEGURO = /^[A-Za-z0-9][A-Za-z0-9._-]{0,95}$/;

function falhar(msg) { console.error('ERRO: ' + msg); process.exit(1); }

// the password is typed here on every use and is never written anywhere
function pedirSenha(texto) {
  const script = "$s=Read-Host '" + texto + "' -AsSecureString; [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))";
  return require('child_process').execFileSync('powershell.exe', ['-NoProfile', '-Command', script], { stdio: ['inherit', 'pipe', 'inherit'], encoding: 'utf8' }).replace(/\r?\n$/, '');
}

function chavePrivada() {
  const pem = fs.readFileSync(CHAVE, 'utf8');
  if (!pem.includes('ENCRYPTED')) {
    console.warn('AVISO: a chave do catalogo esta sem senha. Proteja com: node ferramentas/publicar-mods.js --cifrar-chave');
    return crypto.createPrivateKey(pem);
  }
  return crypto.createPrivateKey({ key: pem, passphrase: pedirSenha('Senha da chave do catalogo') });
}
const sha256 = (b) => crypto.createHash('sha256').update(b).digest('hex');

if (args.includes('--nova-chave')) {
  if (fs.existsSync(CHAVE) && !args.includes('--forcar'))
    falhar('ja existe ' + CHAVE + ' (use --forcar pra trocar; os celulares com o APK velho param de aceitar o catalogo)');
  const { publicKey, privateKey } = crypto.generateKeyPairSync('ec', { namedCurve: 'P-256' });
  fs.mkdirSync(path.dirname(CHAVE), { recursive: true });
  fs.writeFileSync(CHAVE, privateKey.export({ type: 'pkcs8', format: 'pem' }), { mode: 0o600 });
  const pub = publicKey.export({ type: 'spki', format: 'der' }).toString('base64');
  fs.writeFileSync(PUBLICA, pub + '\n');
  console.log('Chave nova. Ponha esta publica em ModsRemotos.CHAVE_PUBLICA e gere um APK novo:\n' + pub);
  process.exit(0);
}

if (!fs.existsSync(CHAVE)) falhar('nao achei a chave privada em ' + CHAVE);

// writes a protected copy and leaves the original for the person to delete after checking it: losing this key means a new APK for everyone
if (args.includes('--cifrar-chave')) {
  const saida = CHAVE + '.cifrada';
  if (fs.existsSync(saida)) falhar('ja existe ' + saida);
  const a = pedirSenha('Senha nova da chave'), b = pedirSenha('Repita a senha');
  if (a !== b || a.length < 12) falhar('as senhas nao batem ou tem menos de 12 caracteres');
  const chave = crypto.createPrivateKey(fs.readFileSync(CHAVE, 'utf8'));
  fs.writeFileSync(saida, chave.export({ type: 'pkcs8', format: 'pem', cipher: 'aes-256-cbc', passphrase: a }), { mode: 0o600 });
  const conferida = crypto.createPrivateKey({ key: fs.readFileSync(saida, 'utf8'), passphrase: a });
  const m = Buffer.from('teste');
  if (!crypto.verify('sha256', m, crypto.createPublicKey(conferida), crypto.sign('sha256', m, chave))) falhar('a copia nao confere');
  console.log('Copia protegida em ' + saida + '. Guarde a senha e, depois de publicar uma vez com ela, troque o arquivo e apague o sem senha.');
  process.exit(0);
}
const origem = JSON.parse(fs.readFileSync(path.join(ORIGEM, 'mods.json'), 'utf8'));
if (fs.existsSync(MARCA_TESTE) && fs.readFileSync(MARCA_TESTE, 'utf8').trim() !== 'oficial') falhar('os mods do app sao de teste: rode "node ferramentas/mods-de-teste.js oficial" antes de publicar');
fs.mkdirSync(SAIDA, { recursive: true });

// the number only goes up: one more than the last catalog written here
let numero = 1;
const anterior = path.join(SAIDA, 'catalogo.json');
const catalogoAnterior = fs.existsSync(anterior) ? JSON.parse(fs.readFileSync(anterior, 'utf8')) : null;
if (catalogoAnterior) numero = (catalogoAnterior.numero || 0) + 1;
// (06/12) a pasta de um canal nunca recebe o catálogo do outro (o app recusaria, e o número de um passaria para o outro)
if (catalogoAnterior && (catalogoAnterior.canal || 'estavel') !== CANAL)
  falhar(SAIDA + ' tem o catalogo do canal ' + (catalogoAnterior.canal || 'estavel') + ', nao do ' + CANAL + ': confira --saida/--canal');
let app;
try { app = prepararApk(opcoesApk, catalogoAnterior, SAIDA, CANAL); }
catch (e) { falhar(e.message); }

// ---- "novidades" and "atualizado" (see the top of this file) ----
const DIA = /^\d{4}-\d{2}-\d{2}$/;
const PROIBIDO_NOS_TEXTOS = /hack|mod menu|burlar/i;   // the channel's rule for anything people read
function diaLocal(d) {
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}
const HOJE = diaLocal(new Date());
const anteriorPorId = new Map();
for (const a of (catalogoAnterior && Array.isArray(catalogoAnterior.mods)) ? catalogoAnterior.mods : []) if (a && a.id) anteriorPorId.set(a.id, a);
const emitidoAnterior = catalogoAnterior && !isNaN(new Date(catalogoAnterior.emitido)) ? diaLocal(new Date(catalogoAnterior.emitido)) : null;

// the day this version first went out: the same version as the last catalog keeps its day (a catalog written before this
// field existed: that catalog's day, the closest known); a new version is today
function diaDaVersao(m) {
  const a = anteriorPorId.get(m.id);
  if (!a || a.retirado || a.version !== m.version) return HOJE;
  return typeof a.atualizado === 'string' && DIA.test(a.atualizado) ? a.atualizado : (emitidoAnterior || HOJE);
}

function novidadesDe(m) {
  if (m.novidades === undefined) return undefined;
  const n = m.novidades;
  if (!Array.isArray(n) || n.length < 1 || n.length > 8) falhar(m.name + ': "novidades" e uma lista de 1 a 8 frases');
  const frases = n.map((f, i) => {
    if (typeof f !== 'string' || !f.trim()) falhar(m.name + ': a novidade ' + (i + 1) + ' esta vazia');
    f = f.trim();
    if (f.length > 160) falhar(m.name + ': a novidade ' + (i + 1) + ' passa de 160 caracteres (frase curta)');
    if (PROIBIDO_NOS_TEXTOS.test(f)) falhar(m.name + ': a novidade ' + (i + 1) + ' usa uma palavra proibida nos textos ("' + f.match(PROIBIDO_NOS_TEXTOS)[0] + '")');
    return f;
  });
  const a = anteriorPorId.get(m.id);
  if (a && !a.retirado && a.version !== m.version && Array.isArray(a.novidades) && JSON.stringify(a.novidades) === JSON.stringify(frases))
    falhar(m.name + ': as novidades sao as mesmas da versao ' + a.version + '; escreva as da ' + m.version + ' ou tire o campo "novidades"');
  return frases;
}

const retirar = new Set(varias('--retirar'));
const mods = [];
let bytes = 0;
for (const m of origem.mods) {
  if (retirar.has(m.id)) { mods.push({ id: m.id, file: m.file, retirado: true }); retirar.delete(m.id); continue; }
  if (!NOME_SEGURO.test(m.file) || !m.file.endsWith('.dll')) falhar('nome de arquivo invalido: ' + m.file);
  const novidades = novidadesDe(m);
  const dll = fs.readFileSync(path.join(ORIGEM, m.file));
  for (const p of PROIBIDO_NAS_DLLS)
    if ([dll.toString('latin1'), dll.toString('utf16le'), dll.subarray(1).toString('utf16le')].some((t) => t.includes(p))) falhar(m.file + ' e uma versao de teste (tem "' + p + '"): rode "node ferramentas/mods-de-teste.js oficial"');
  const hash = sha256(dll);
  if (m.sha256 && m.sha256.toLowerCase() !== hash) falhar(m.file + ': sha256 ' + hash + ' nao bate com o mods.json (' + m.sha256 + ')');
  const url = m.file.replace(/\.dll$/, '') + '-' + m.version + '.dll';
  if (!NOME_SEGURO.test(url)) falhar('versao gera nome invalido: ' + url);
  const destino = path.join(SAIDA, url);
  // a published versioned file never changes (the server caches DLLs for long): same name = same bytes
  if (fs.existsSync(destino) && sha256(fs.readFileSync(destino)) !== hash)
    falhar(url + ' ja foi publicado com outro conteudo: suba a versao do mod');
  fs.writeFileSync(destino, dll);
  bytes += dll.length;
  const entrada = Object.assign({}, m, { sha256: hash, url, atualizado: diaDaVersao(m) });
  if (novidades) entrada.novidades = novidades;
  mods.push(entrada);
}
for (const id of retirar) mods.push({ id, retirado: true });

// News for everyone using the launcher: signed together with the catalog, so nobody else can post them.
// File next to the output folder: [{ "numero": 1, "titulo": "...", "subtitulo": "...", "data": "2026-11-09", "texto": "..." }]
// (06/12) o beta usa as mesmas notícias do estável (o arquivo fica ao lado da pasta mods/, nunca dentro dela)
const ARQUIVO_NOTICIAS = opcao('--noticias', path.join(CANAL === 'beta' ? path.dirname(path.dirname(SAIDA)) : path.dirname(SAIDA), 'noticias.json'));
let noticias = [];
if (fs.existsSync(ARQUIVO_NOTICIAS)) {
  noticias = JSON.parse(fs.readFileSync(ARQUIVO_NOTICIAS, 'utf8'));
  if (!Array.isArray(noticias) || noticias.length > 20) falhar('noticias.json: lista de ate 20 noticias');
  const vistos = new Set();
  for (const n of noticias) {
    if (!Number.isInteger(n.numero) || n.numero < 1 || vistos.has(n.numero)) falhar('noticias.json: numero invalido ou repetido');
    vistos.add(n.numero);
    for (const c of ['titulo', 'data', 'texto']) if (typeof n[c] !== 'string' || !n[c]) falhar('noticias.json: falta ' + c + ' na ' + n.numero);
    if (n.titulo.length > 60 || n.texto.length > 4000) falhar('noticias.json: texto grande demais na ' + n.numero);
  }
}

const catalogo = CANAL === 'beta'
  ? { formato: 1, numero, canal: 'beta', emitido: new Date().toISOString(), mods, noticias }
  : { formato: 1, numero, emitido: new Date().toISOString(), mods, noticias };
if (app !== undefined) catalogo.app = app;
const json = Buffer.from(JSON.stringify(catalogo, null, 2) + '\n', 'utf8');
const privada = chavePrivada();
const assinatura = crypto.sign('sha256', json, privada);   // DER, what Java's SHA256withECDSA reads

// check with the public half that goes in the APK, before writing anything final
if (fs.existsSync(PUBLICA)) {
  const publica = crypto.createPublicKey({ key: Buffer.from(fs.readFileSync(PUBLICA, 'utf8').trim(), 'base64'), format: 'der', type: 'spki' });
  if (!crypto.verify('sha256', json, publica, assinatura)) falhar('a assinatura nao confere com ' + PUBLICA);
}
fs.writeFileSync(path.join(SAIDA, 'catalogo.json'), json);
fs.writeFileSync(path.join(SAIDA, 'catalogo.json.sig'), assinatura.toString('base64') + '\n');

// old versioned DLLs stay (phones on the previous catalog may still be downloading them); list what is there
const arquivos = fs.readdirSync(SAIDA);
let total = 0;
for (const f of arquivos) total += fs.statSync(path.join(SAIDA, f)).size;
console.log('Catalogo ' + (CANAL === 'beta' ? 'BETA ' : '') + 'n ' + numero + ' em ' + SAIDA);
for (const m of mods) console.log('  ' + (m.retirado ? 'RETIRADO ' + m.id : m.name + ' ' + m.version + ' -> ' + m.url
    + ' (atualizado ' + m.atualizado + (m.novidades ? ', ' + m.novidades.length + (m.novidades.length === 1 ? ' novidade' : ' novidades') : ', sem novidades') + ')'));
console.log(arquivos.length + ' arquivos, ' + (total / 1024 / 1024).toFixed(2) + ' MB na pasta (' + (bytes / 1024 / 1024).toFixed(2) + ' MB de DLLs neste catalogo)');
console.log('Pra subir: peca pra sessao CriCri Br, com o "pode" do CriCri, copiar esta pasta pra /mods/ do site.');
