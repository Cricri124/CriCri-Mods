# Troca UM arquivo dentro do BepInEx-arm64.zip; as outras entradas sao copiadas byte a byte (mesmos dados comprimidos, mesma ordem, mesma data).
# Uso: py -P troca_no_zip.py <zip de entrada> <core/Nome.dll> <arquivo novo> <zip de saida>
import hashlib, struct, sys, zipfile, zlib


def main():
    entrada, nome, novo, saida = sys.argv[1:5]
    z = open(entrada, 'rb').read()
    dados = open(novo, 'rb').read()
    fim = z.rfind(b'PK\x05\x06')
    total, tam_central, pos_central = struct.unpack_from('<HII', z, fim + 10)
    comentario = z[fim + 20:]
    out, central, trocas = bytearray(), bytearray(), 0
    p = pos_central
    entradas = []
    for _ in range(total):
        assert z[p:p + 4] == b'PK\x01\x02'
        n, e, c = struct.unpack_from('<HHH', z, p + 28)
        entradas.append((bytearray(z[p:p + 46 + n + e + c]), z[p + 46:p + 46 + n].decode('utf-8'), struct.unpack_from('<I', z, p + 42)[0]))
        p += 46 + n + e + c
    ordem = sorted(range(total), key=lambda i: entradas[i][2])
    limites = [entradas[i][2] for i in ordem] + [pos_central]
    for k, i in enumerate(ordem):
        reg, arq, desl = entradas[i]
        bruto = bytearray(z[desl:limites[k + 1]])          # cabecalho local + dados (+ descritor, se houver), como esta
        assert bruto[:4] == b'PK\x03\x04'
        if arq == nome:
            trocas += 1
            comp = zlib.compressobj(9, zlib.DEFLATED, -15)
            c = comp.compress(dados) + comp.flush()
            crc = zlib.crc32(dados) & 0xffffffff
            bandeira = struct.unpack_from('<H', bruto, 6)[0] & ~0x8    # sem descritor depois dos dados
            ln, le = struct.unpack_from('<HH', bruto, 26)
            cab = bytearray(bruto[:30 + ln + le])
            struct.pack_into('<HH', cab, 6, bandeira, 8)
            struct.pack_into('<III', cab, 14, crc, len(c), len(dados))
            struct.pack_into('<HH', reg, 8, bandeira, 8)
            struct.pack_into('<III', reg, 16, crc, len(c), len(dados))
            bruto = cab + c
        struct.pack_into('<I', reg, 42, len(out))
        out += bruto
    if trocas != 1:
        raise SystemExit('esperava 1 entrada %s, achei %d' % (nome, trocas))
    pc = len(out)
    for reg, _, _ in entradas:
        central += reg
    out += central + struct.pack('<4sHHHHII', b'PK\x05\x06', 0, 0, total, total, len(central), pc) + comentario
    open(saida, 'wb').write(out)
    # prova: mesmas entradas, so uma diferente
    a, b = zipfile.ZipFile(entrada), zipfile.ZipFile(saida)
    assert b.testzip() is None and a.namelist() == b.namelist()
    dif = [x for x in a.namelist() if a.read(x) != b.read(x)]
    datas = [x.filename for x, y in zip(a.infolist(), b.infolist()) if x.date_time != y.date_time or x.external_attr != y.external_attr]
    print('entradas', total, 'diferentes', dif, 'datas mudadas', datas)
    print('antes ', hashlib.sha256(z).hexdigest(), len(z))
    print('depois', hashlib.sha256(out).hexdigest(), len(out))
    print(nome, hashlib.sha256(b.read(nome)).hexdigest())


main()
