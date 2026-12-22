# Conserto de UM metodo do MonoMod.Core.dll (MIT): PosixNativeLibraryDrop.DropLibrary fechava o mesmo descritor duas vezes.
# Troca so 8 bytes de IL (o bloco finally que chamava CloseFileDescriptor depois de o FileStream ja ter fechado) por nop.
# O arquivo continua do mesmo tamanho; nenhuma tabela, assinatura ou recurso muda. Recusa qualquer DLL que nao seja a do app.
# Uso: py -P corrige_monomod.py <entrada.dll> <saida.dll>
import hashlib, struct, sys

ORIGINAL = '3235e775af7c2c60364338463b5cbeeeb2f3aeba0c56a681c5e52ad393054524'
# IL_0197-01c0 .. IL_01c2-01cd (Dispose do FileStream), IL_01ce ldarg.0 / ldloc.s V_4 / callvirt CloseFileDescriptor / endfinally / ldloc.s V_5 / ret
DEPOIS_DO_USING = bytes.fromhex('1111' '2c07' '1111' '6f')      # ldloc.s V_17; brfalse.s; ldloc.s V_17; callvirt (Dispose)


def main():
    entrada, saida = sys.argv[1], sys.argv[2]
    d = bytearray(open(entrada, 'rb').read())
    sha = hashlib.sha256(d).hexdigest()
    if sha != ORIGINAL:
        raise SystemExit('Recusado: esta DLL nao e a do app (' + sha + ')')
    achados = []
    i = d.find(DEPOIS_DO_USING)
    while i >= 0:
        # depois do Dispose: endfinally(dc) | 02 11 04 6f xx xx xx 06 | dc | 11 05 | 2a
        f = i + len(DEPOIS_DO_USING) + 4
        if d[f] == 0xDC and d[f + 1:f + 5] == b'\x02\x11\x04\x6f' and d[f + 8] == 0x06 and d[f + 9:f + 13] == b'\xdc\x11\x05\x2a':
            achados.append(f + 1)
        i = d.find(DEPOIS_DO_USING, i + 1)
    if len(achados) != 1:
        raise SystemExit('Recusado: esperava 1 lugar, achei %d' % len(achados))
    p = achados[0]
    antes = bytes(d[p:p + 8])
    d[p:p + 8] = b'\x00' * 8
    open(saida, 'wb').write(d)
    print('posicao 0x%x: %s -> %s' % (p, antes.hex(' '), '00 ' * 8))
    print('antes  ', sha, len(d))
    print('depois ', hashlib.sha256(d).hexdigest(), len(d))


main()
