#!/usr/bin/env node
// CriCri Mods: the "interop pronto" (13/11/2026). On the FIRST launch (and after every Among Us update) BepInEx builds the interop
// (Cpp2IL + Il2CppInterop generator) on the phone. Measured on the CriCri's Redmi 14C (the same MT6769 chip as the Moto g24): the app
// reached 3.0-3.1 GB during that launch, against 1.0-1.4 GB on the next ones. Phones with 4 GB of RAM (Moto g24) are killed in the
// middle ("o mod fecha ao carregar"). So the interop is built once, on the CriCri's phone, and the app downloads it from the site:
// InteropPronto.java checks the signature (the same key as the mods catalog) and the sha256, puts it in place and tells BepInEx not to
// build it again while the game and BepInEx stay the ones of the package.
//
// The three files of a package: interop-<versionCode>-<first 8 of the BepInEx sha256>.json (+ .json.sig) and interop-<versionCode>-<sha8>.zip.
//
//   node ferramentas/pacote-interop.js montar --do-celular            pulls BepInEx/interop from the phone on the cable (adb)
//   node ferramentas/pacote-interop.js montar --interop <pasta> --codigo 7616 --versao 2026.11.3
//   node ferramentas/pacote-interop.js assinar --pasta <saida>        signs with the catalog key (the password is typed here)
//   node ferramentas/pacote-interop.js conferir --pasta <saida>       checks signature, sha256 and contents (before and after uploading)
//
// Rules: the interop must come from the app with the SAME BepInEx-arm64.zip as the one in this repository (its sha256 goes in the
// package; the app refuses a package made with another one), from a launch that finished (assembly-hash.txt present). Nothing is
// sent anywhere: the CRICRI BR session uploads the three files to /mods/, and only with the CriCri's "pode".
'use strict';
const fs = require('fs');
const os = require('os');
const path = require('path');
const zlib = require('zlib');
const crypto = require('crypto');
const { execFileSync } = require('child_process');

const REPO = path.resolve(__dirname, '..');
const args = process.argv.slice(2);
const acao = args[0];
function opcao(nome, padrao) {
  const i = args.indexOf(nome);
  return i >= 0 && i + 1 < args.length ? args[i + 1] : padrao;
}
function falhar(msg) { console.error('ERRO: ' + msg); process.exit(1); }

const PACOTE_DO_JOGO = 'com.innersloth.spacemafia';
const APP = 'br.com.cricribr.mods';
const PASTA_NO_CELULAR = '/sdcard/Android/data/' + APP + '/files/' + PACOTE_DO_JOGO + '/BepInEx/interop';
const ADB = opcao('--adb', path.join(os.homedir(), 'scrcpy', 'scrcpy-win64-v5.0.1', 'adb.exe'));
const ZIP_DO_BEPINEX = opcao('--bepinex-zip', path.join(REPO, 'fusionApp/src/main/assets/BepInEx-arm64.zip'));
const PASTA_CHAVES = path.join(os.homedir(), 'CriCri-Mods-chaves');   // never inside the repository
const CHAVE = opcao('--chave', path.join(PASTA_CHAVES, 'catalogo-mods-privada.pem'));
const PUBLICA = opcao('--publica', path.join(REPO, 'ferramentas', 'catalogo-mods-publica.txt'));
// The same limits as InteropPronto.java: what the app accepts.
const NOME_SEGURO = /^[A-Za-z0-9_][A-Za-z0-9._-]{0,95}$/;   // "_" first: the generator writes __Generated.dll
const EXTENSOES = ['.dll', '.db', '.txt'];
const MAX_ARQUIVOS = 400;
const MAX_DESCOMPACTADO = 160 * 1024 * 1024;
const MAX_ZIP = 64 * 1024 * 1024;
const OBRIGATORIOS = ['assembly-hash.txt', 'UnityEngine.CoreModule.dll', 'Assembly-CSharp.dll'];

const sha256 = (b) => crypto.createHash('sha256').update(b).digest('hex');

// ---------------- zip (deterministic: names in order, fixed date, deflate) ----------------

const DATA_DOS = ((2026 - 1980) << 9) | (1 << 5) | 1;   // 2026-01-01, 00:00
function escreverZip(entradas) {
  const partes = [];
  const central = [];
  let posicao = 0;
  for (const { nome, dados } of entradas) {
    const nomeBytes = Buffer.from(nome, 'utf8');
    const comprimido = zlib.deflateRawSync(dados, { level: 9 });
    const crc = zlib.crc32(dados) >>> 0;
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);            // version needed
    local.writeUInt16LE(0x0800, 6);        // UTF-8 names
    local.writeUInt16LE(8, 8);             // deflate
    local.writeUInt16LE(0, 10);            // time
    local.writeUInt16LE(DATA_DOS, 12);
    local.writeUInt32LE(crc, 14);
    local.writeUInt32LE(comprimido.length, 18);
    local.writeUInt32LE(dados.length, 22);
    local.writeUInt16LE(nomeBytes.length, 26);
    local.writeUInt16LE(0, 28);
    const cab = Buffer.alloc(46);
    cab.writeUInt32LE(0x02014b50, 0);
    cab.writeUInt16LE(20, 4);
    cab.writeUInt16LE(20, 6);
    cab.writeUInt16LE(0x0800, 8);
    cab.writeUInt16LE(8, 10);
    cab.writeUInt16LE(0, 12);
    cab.writeUInt16LE(DATA_DOS, 14);
    cab.writeUInt32LE(crc, 16);
    cab.writeUInt32LE(comprimido.length, 20);
    cab.writeUInt32LE(dados.length, 24);
    cab.writeUInt16LE(nomeBytes.length, 28);
    cab.writeUInt32LE(posicao, 42);
    central.push(cab, nomeBytes);
    partes.push(local, nomeBytes, comprimido);
    posicao += local.length + nomeBytes.length + comprimido.length;
  }
  const tamanhoCentral = central.reduce((s, b) => s + b.length, 0);
  const fim = Buffer.alloc(22);
  fim.writeUInt32LE(0x06054b50, 0);
  fim.writeUInt16LE(entradas.length, 8);
  fim.writeUInt16LE(entradas.length, 10);
  fim.writeUInt32LE(tamanhoCentral, 12);
  fim.writeUInt32LE(posicao, 16);
  return Buffer.concat([...partes, ...central, fim]);
}

function lerZip(buf) {
  const fimEm = buf.lastIndexOf(Buffer.from([0x50, 0x4b, 0x05, 0x06]));
  if (fimEm < 0) falhar('zip sem diretorio central');
  const quantos = buf.readUInt16LE(fimEm + 10);
  let p = buf.readUInt32LE(fimEm + 16);
  const r = [];
  for (let i = 0; i < quantos; i++) {
    if (buf.readUInt32LE(p) !== 0x02014b50) falhar('zip mal formado');
    const metodo = buf.readUInt16LE(p + 10), crc = buf.readUInt32LE(p + 16), comp = buf.readUInt32LE(p + 20), tam = buf.readUInt32LE(p + 24);
    const nl = buf.readUInt16LE(p + 28), el = buf.readUInt16LE(p + 30), cl = buf.readUInt16LE(p + 32), loc = buf.readUInt32LE(p + 42);
    const nome = buf.slice(p + 46, p + 46 + nl).toString('utf8');
    const lnl = buf.readUInt16LE(loc + 26), lel = buf.readUInt16LE(loc + 28);
    const bruto = buf.slice(loc + 30 + lnl + lel, loc + 30 + lnl + lel + comp);
    const dados = metodo === 8 ? zlib.inflateRawSync(bruto) : bruto;
    if (dados.length !== tam || (zlib.crc32(dados) >>> 0) !== crc) falhar('zip: ' + nome + ' nao confere');
    r.push({ nome, dados });
    p += 46 + nl + el + cl;
  }
  return r;
}

// ---------------- the interop folder ----------------

function conferirPasta(pasta) {
  if (!fs.existsSync(pasta) || !fs.statSync(pasta).isDirectory()) falhar('nao achei a pasta ' + pasta);
  const nomes = fs.readdirSync(pasta).sort();
  const entradas = [];
  let total = 0;
  for (const nome of nomes) {
    const caminho = path.join(pasta, nome);
    const st = fs.lstatSync(caminho);
    if (!st.isFile()) falhar('so arquivos soltos no interop (achei ' + nome + ')');
    if (!NOME_SEGURO.test(nome) || !EXTENSOES.includes(path.extname(nome).toLowerCase())) falhar('nome fora do padrao: ' + nome);
    const dados = fs.readFileSync(caminho);
    total += dados.length;
    entradas.push({ nome, dados });
  }
  for (const o of OBRIGATORIOS) if (!nomes.includes(o)) falhar('faltou ' + o + ' (o BepInEx terminou de gerar?)');
  if (entradas.length > MAX_ARQUIVOS) falhar('arquivos demais: ' + entradas.length);
  if (total > MAX_DESCOMPACTADO) falhar('grande demais: ' + total + ' bytes');
  // privacy: nothing of this PC or of a phone's folders inside the files that go public
  for (const { nome, dados } of entradas) {
    const texto = dados.toString('latin1');
    for (const proibido of ['C:\\Users', '/storage/emulated', '/data/user/', os.userInfo().username]) {
      if (proibido.length >= 4 && texto.includes(proibido)) falhar(nome + ' tem "' + proibido + '" dentro');
    }
  }
  return { entradas, total };
}

function doCelular() {
  if (!fs.existsSync(ADB)) falhar('nao achei o adb em ' + ADB + ' (use --adb)');
  const adb = (...a) => execFileSync(ADB, a, { encoding: 'utf8' });
  const dispositivos = adb('devices').split(/\r?\n/).filter((l) => /\tdevice$/.test(l));
  if (dispositivos.length !== 1) falhar('preciso de exatamente um celular no cabo (adb devices achou ' + dispositivos.length + ')');
  const pacote = adb('shell', 'dumpsys', 'package', PACOTE_DO_JOGO);
  const codigo = (pacote.match(/versionCode=(\d+)/) || [])[1];
  const versao = (pacote.match(/versionName=([^\s]+)/) || [])[1];
  if (!codigo || !versao) falhar('nao achei a versao do Among Us no celular');
  const abi = adb('shell', 'getprop', 'ro.product.cpu.abi').trim();
  if (abi !== 'arm64-v8a') falhar('o celular nao e arm64-v8a (' + abi + ')');
  const temp = fs.mkdtempSync(path.join(os.tmpdir(), 'interop-'));
  adb('pull', PASTA_NO_CELULAR, temp);
  return { pasta: path.join(temp, 'interop'), codigo: Number(codigo), versao, temp };
}

function arquivosDaPasta(pasta) {
  const jsons = fs.readdirSync(pasta).filter((f) => /^interop-\d+-[0-9a-f]{8}\.json$/.test(f));
  if (jsons.length !== 1) falhar('preciso de exatamente um interop-<codigo>-<bepinex>.json em ' + pasta + ' (achei ' + jsons.length + ')');
  const manifesto = path.join(pasta, jsons[0]);
  return { manifesto, assinatura: manifesto + '.sig' };
}

function conferirManifesto(json, pasta) {
  const m = JSON.parse(json.toString('utf8'));
  const nome = arquivosDaPasta(pasta).manifesto;
  if (path.basename(nome) !== 'interop-' + m.codigoDoJogo + '-' + String(m.bepinex).slice(0, 8) + '.json') falhar('o nome do manifesto nao bate com o conteudo');
  if (m.formato !== 1 || m.jogo !== PACOTE_DO_JOGO || m.abi !== 'arm64-v8a') falhar('manifesto: formato, jogo ou abi errado');
  if (!Number.isInteger(m.codigoDoJogo) || m.codigoDoJogo <= 0) falhar('manifesto: codigoDoJogo');
  if (!/^[0-9a-f]{64}$/.test(m.sha256) || !/^[0-9a-f]{64}$/.test(m.bepinex)) falhar('manifesto: sha256');
  if (!NOME_SEGURO.test(m.arquivo) || !m.arquivo.endsWith('.zip')) falhar('manifesto: nome do zip');
  const zip = fs.readFileSync(path.join(pasta, m.arquivo));
  if (zip.length !== m.tamanho || sha256(zip) !== m.sha256) falhar('o zip nao e o do manifesto');
  if (zip.length > MAX_ZIP) falhar('zip grande demais');
  const entradas = lerZip(zip);
  let total = 0;
  for (const e of entradas) {
    if (!NOME_SEGURO.test(e.nome)) falhar('zip: nome fora do padrao ' + e.nome);
    total += e.dados.length;
  }
  for (const o of OBRIGATORIOS) if (!entradas.some((e) => e.nome === o)) falhar('zip: faltou ' + o);
  if (entradas.length !== m.arquivos || total !== m.descompactado) falhar('zip: contagem ou tamanho diferente do manifesto');
  return m;
}

// ---------------- the actions ----------------

if (acao === 'montar') {
  let origem;
  if (args.includes('--do-celular')) {
    origem = doCelular();
  } else {
    const pasta = opcao('--interop');
    const codigo = Number(opcao('--codigo'));
    const versao = opcao('--versao');
    if (!pasta || !Number.isInteger(codigo) || codigo <= 0 || !versao) falhar('use --do-celular, ou --interop <pasta> --codigo <versionCode> --versao <versionName>');
    origem = { pasta, codigo, versao };
  }
  if (!/^[0-9][0-9.]{0,30}$/.test(origem.versao)) falhar('versao do jogo estranha: ' + origem.versao);
  const { entradas, total } = conferirPasta(origem.pasta);
  const bepinex = sha256(fs.readFileSync(ZIP_DO_BEPINEX));
  const zip = escreverZip(entradas);
  if (zip.length > MAX_ZIP) falhar('zip grande demais: ' + zip.length);
  const shaZip = sha256(zip);
  const arquivo = 'interop-' + origem.codigo + '-' + shaZip.slice(0, 8) + '.zip';
  const saida = opcao('--saida', path.join(os.homedir(), 'Downloads', 'CriCri-Mods-interop-' + origem.versao));
  fs.mkdirSync(saida, { recursive: true });
  for (const f of fs.readdirSync(saida)) if (/^interop-/.test(f)) falhar('a pasta ' + saida + ' ja tem um pacote (' + f + '): use outra --saida');
  const manifesto = {
    formato: 1,
    jogo: PACOTE_DO_JOGO,
    codigoDoJogo: origem.codigo,
    versaoDoJogo: origem.versao,
    abi: 'arm64-v8a',
    bepinex,
    hashDoBepInEx: entradas.find((e) => e.nome === 'assembly-hash.txt').dados.toString('utf8').trim(),
    arquivo,
    sha256: shaZip,
    tamanho: zip.length,
    arquivos: entradas.length,
    descompactado: total,
    emitido: new Date().toISOString(),
  };
  // the app asks for exactly this name (game versionCode + start of its BepInEx sha256): a published file never changes, and an app with
  // another BepInEx on the same game gets a package of its own
  const nomeDoManifesto = 'interop-' + origem.codigo + '-' + bepinex.slice(0, 8) + '.json';
  fs.writeFileSync(path.join(saida, arquivo), zip);
  fs.writeFileSync(path.join(saida, nomeDoManifesto), JSON.stringify(manifesto, null, 2) + '\n');
  conferirManifesto(fs.readFileSync(path.join(saida, nomeDoManifesto)), saida);
  if (origem.temp) fs.rmSync(origem.temp, { recursive: true, force: true });
  console.log('Pacote do Among Us ' + origem.versao + ' (codigo ' + origem.codigo + ') em ' + saida);
  console.log('  ' + arquivo + ': ' + (zip.length / 1024 / 1024).toFixed(1) + ' MB (' + entradas.length + ' arquivos, '
      + (total / 1024 / 1024).toFixed(1) + ' MB descompactado), sha256 ' + shaZip);
  console.log('  BepInEx-arm64.zip do app: ' + bepinex);
  console.log('Falta: node ferramentas/pacote-interop.js assinar --pasta "' + saida + '" (o CriCri, com a senha da chave do catalogo).');
  process.exit(0);
}

if (acao === 'assinar') {
  const pasta = opcao('--pasta');
  if (!pasta) falhar('use --pasta <saida do montar>');
  const { manifesto, assinatura } = arquivosDaPasta(pasta);
  const json = fs.readFileSync(manifesto);
  conferirManifesto(json, pasta);
  if (!fs.existsSync(CHAVE)) falhar('nao achei a chave privada em ' + CHAVE);
  const pem = fs.readFileSync(CHAVE, 'utf8');
  let privada;
  if (pem.includes('ENCRYPTED')) {
    const script = "$s=Read-Host 'Senha da chave do catalogo' -AsSecureString; [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))";
    const senha = execFileSync('powershell.exe', ['-NoProfile', '-Command', script], { stdio: ['inherit', 'pipe', 'inherit'], encoding: 'utf8' }).replace(/\r?\n$/, '');
    privada = crypto.createPrivateKey({ key: pem, passphrase: senha });
  } else {
    privada = crypto.createPrivateKey(pem);
  }
  const sig = crypto.sign('sha256', json, privada);   // DER, what Java's SHA256withECDSA reads
  const publica = crypto.createPublicKey({ key: Buffer.from(fs.readFileSync(PUBLICA, 'utf8').trim(), 'base64'), format: 'der', type: 'spki' });
  if (!crypto.verify('sha256', json, publica, sig)) falhar('a assinatura nao confere com ' + PUBLICA + ' (a chave do app)');
  fs.writeFileSync(assinatura, sig.toString('base64') + '\n');
  console.log('Assinado: ' + path.basename(assinatura));
  console.log('Pra subir: os 3 arquivos (zip, json, json.sig) vao para /mods/ do site, com o "pode" do CriCri.');
  process.exit(0);
}

if (acao === 'conferir') {
  const pasta = opcao('--pasta');
  if (!pasta) falhar('use --pasta <pasta com o pacote>');
  const { manifesto, assinatura } = arquivosDaPasta(pasta);
  const json = fs.readFileSync(manifesto);
  const m = conferirManifesto(json, pasta);
  if (!fs.existsSync(assinatura)) falhar('falta ' + path.basename(assinatura) + ' (rode o assinar)');
  const publica = crypto.createPublicKey({ key: Buffer.from(fs.readFileSync(PUBLICA, 'utf8').trim(), 'base64'), format: 'der', type: 'spki' });
  const sig = Buffer.from(fs.readFileSync(assinatura, 'utf8').trim(), 'base64');
  if (!crypto.verify('sha256', json, publica, sig)) falhar('assinatura NAO confere com ' + PUBLICA);
  const bepinex = sha256(fs.readFileSync(ZIP_DO_BEPINEX));
  console.log('OK: Among Us ' + m.versaoDoJogo + ' (codigo ' + m.codigoDoJogo + '), ' + m.arquivos + ' arquivos, zip ' + m.sha256);
  console.log(m.bepinex === bepinex ? 'BepInEx igual ao deste repositorio.' : 'AVISO: o BepInEx deste repositorio mudou (' + bepinex + '): o app novo vai recusar este pacote.');
  process.exit(0);
}

falhar('use: montar | assinar | conferir (veja o comeco do arquivo)');
