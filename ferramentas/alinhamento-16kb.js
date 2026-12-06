#!/usr/bin/env node
// Confere se cada biblioteca nativa (.so ELF64) está alinhada para páginas de 16 KB, como a Google Play exige de apps que
// miram o Android 15 ou mais novo: todo segmento LOAD precisa de p_align >= 16384.
// Uso: node ferramentas/alinhamento-16kb.js <arquivo.so | pasta | arquivo.apk/.aab ...>
//  - pasta: confere todos os .so dentro (recursivo)
//  - .apk/.aab: abre o ZIP (sem dependências) e confere os .so de dentro, e também se o .so não comprimido começa num
//    deslocamento múltiplo de 16 KB (zipalign -P 16), que é o que conta quando a biblioteca é lida direto do APK.
// Sai com 1 se algum falhar.
'use strict';
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

function alinhamentoElf(buf) {
  if (buf.length < 64 || buf.readUInt32BE(0) !== 0x7f454c46) return { erro: 'não é ELF' };
  if (buf[4] !== 2) return { erro: 'não é ELF64' };
  const phoff = Number(buf.readBigUInt64LE(0x20));
  const phentsize = buf.readUInt16LE(0x36);
  const phnum = buf.readUInt16LE(0x38);
  let menor = null;
  for (let i = 0; i < phnum; i++) {
    const o = phoff + i * phentsize;
    if (buf.readUInt32LE(o) !== 1) continue; // PT_LOAD
    const a = Number(buf.readBigUInt64LE(o + 48));
    if (menor === null || a < menor) menor = a;
  }
  return { menor };
}

function linha(nome, r, extra) {
  const ok = r.menor !== null && r.menor >= 16384 && !(extra && extra.erro);
  const txt = r.erro ? r.erro : `p_align mínimo ${r.menor}`;
  console.log(`${ok ? 'OK  ' : 'RUIM'} ${txt}${extra && extra.txt ? ' · ' + extra.txt : ''}  ${nome}`);
  return ok;
}

// Leitor mínimo do diretório central do ZIP.
function entradasZip(buf) {
  let eocd = -1;
  for (let i = buf.length - 22; i >= Math.max(0, buf.length - 65557); i--) {
    if (buf.readUInt32LE(i) === 0x06054b50) { eocd = i; break; }
  }
  if (eocd < 0) throw new Error('ZIP sem diretório central');
  const total = buf.readUInt16LE(eocd + 10);
  let p = buf.readUInt32LE(eocd + 16);
  const lista = [];
  for (let i = 0; i < total; i++) {
    if (buf.readUInt32LE(p) !== 0x02014b50) throw new Error('diretório central estragado');
    const metodo = buf.readUInt16LE(p + 10);
    const comp = buf.readUInt32LE(p + 20);
    const nlen = buf.readUInt16LE(p + 28), xlen = buf.readUInt16LE(p + 30), clen = buf.readUInt16LE(p + 32);
    const local = buf.readUInt32LE(p + 42);
    const nome = buf.toString('utf8', p + 46, p + 46 + nlen);
    const lnlen = buf.readUInt16LE(local + 26), lxlen = buf.readUInt16LE(local + 28);
    const dados = local + 30 + lnlen + lxlen;
    lista.push({ nome, metodo, comp, dados });
    p += 46 + nlen + xlen + clen;
  }
  return lista;
}

function conferirZip(arquivo) {
  const buf = fs.readFileSync(arquivo);
  let tudo = true, achou = 0;
  for (const e of entradasZip(buf)) {
    if (!e.nome.endsWith('.so')) continue;
    achou++;
    const bruto = buf.subarray(e.dados, e.dados + e.comp);
    const so = e.metodo === 0 ? bruto : zlib.inflateRawSync(bruto);
    let extra = null;
    if (e.metodo === 0) {
      extra = e.dados % 16384 === 0 ? { txt: 'sem compressão, início alinhado em 16 KB' } : { erro: true, txt: `sem compressão e início em ${e.dados} (não é múltiplo de 16384)` };
    } else {
      extra = { txt: 'comprimido (extraído na instalação)' };
    }
    tudo = linha(`${path.basename(arquivo)}!${e.nome}`, alinhamentoElf(so), extra) && tudo;
  }
  if (!achou) console.log(`(nenhum .so em ${arquivo})`);
  return tudo;
}

function arquivosSo(p) {
  const st = fs.statSync(p);
  if (st.isFile()) return [p];
  return fs.readdirSync(p).flatMap(n => arquivosSo(path.join(p, n))).filter(f => f.endsWith('.so'));
}

let tudo = true;
for (const alvo of process.argv.slice(2)) {
  if (/\.(apk|aab|zip)$/i.test(alvo)) tudo = conferirZip(alvo) && tudo;
  else for (const f of arquivosSo(alvo)) tudo = linha(f, alinhamentoElf(fs.readFileSync(f))) && tudo;
}
console.log(tudo ? 'RESULTADO: tudo alinhado em 16 KB' : 'RESULTADO: há bibliotecas fora do alinhamento de 16 KB');
process.exit(tudo ? 0 : 1);
