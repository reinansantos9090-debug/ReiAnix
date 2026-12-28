#!/usr/bin/env python3
"""Gate CI: nenhum metodo do APK release pode passar do teto de
registradores. VerifyError A15/Android 16 (2026-12-24): R8 gerou
metodo com v306 e o ART rejeitou a classe ao abrir a tela.
Uso: check_dex_registers.py <apk> [teto=240]
Diagnostico: sempre imprime o top-20 de registradores com a
assinatura (proto) de cada metodo, mesmo em falha, pra identificar
o metodo exato no mapping do R8 sem adivinhar pelo nome ofuscado."""
import struct, sys, zipfile

def uleb(data, off):
    result = shift = 0
    while True:
        b = data[off]; off += 1
        result |= (b & 0x7f) << shift
        if not b & 0x80:
            return result, off
        shift += 7

def check_dex(data, limit):
    methods = []
    # header: string_ids_size/off 56/60, type_ids 64/68,
    # proto_ids 72/76, method_ids 88/92, class_defs 96/100
    def u32(o): return struct.unpack_from('<I', data, o)[0]
    string_off, type_off = u32(60), u32(68)
    proto_size, proto_off = u32(72), u32(76)
    method_size, method_off = u32(88), u32(92)
    class_size, class_off = u32(96), u32(100)
    def string_at(idx):
        off = u32(string_off + idx * 4)
        _, p = uleb(data, off)
        end = data.index(b'\0', p)
        return data[p:end].decode('utf-8', 'replace')
    def type_name(idx):
        return string_at(u32(type_off + idx * 4))
    def proto_name(idx):
        if idx >= proto_size:
            return '(?)'
        _, return_idx, params_off = struct.unpack_from(
            '<III', data, proto_off + idx * 12)
        params = []
        if params_off:
            size = u32(params_off)
            for i in range(size):
                type_idx = struct.unpack_from(
                    '<H', data, params_off + 4 + i * 2)[0]
                params.append(type_name(type_idx))
        return f"({','.join(params)}){type_name(return_idx)}"
    def method_name(idx):
        class_idx, proto_idx, name_idx = struct.unpack_from(
            '<HHI', data, method_off + idx * 8)
        return (f"{type_name(class_idx)}->{string_at(name_idx)}"
                f"{proto_name(proto_idx)}")
    for ci in range(class_size):
        base = class_off + ci * 32
        class_data_off = u32(base + 24)
        if not class_data_off:
            continue
        off = class_data_off
        static_sz, off = uleb(data, off)
        inst_sz, off = uleb(data, off)
        direct_sz, off = uleb(data, off)
        virtual_sz, off = uleb(data, off)
        for _ in range(static_sz + inst_sz):
            _, off = uleb(data, off); _, off = uleb(data, off)
        for group in (direct_sz, virtual_sz):
            midx = 0
            for _ in range(group):
                diff, off = uleb(data, off); midx += diff
                _, off = uleb(data, off)
                code_off, off = uleb(data, off)
                if code_off:
                    regs = struct.unpack_from('<H', data, code_off)[0]
                    methods.append(
                        (regs, method_name(midx)
                         if midx < method_size else str(midx)))
    return sorted(methods, reverse=True)

def main():
    apk, limit = sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 240
    all_methods = []
    with zipfile.ZipFile(apk) as z:
        for name in z.namelist():
            if name.startswith('classes') and name.endswith('.dex'):
                all_methods += [(r, name, m)
                                for r, m in check_dex(z.read(name), limit)]
    all_methods.sort(reverse=True)
    # Top-20 sempre (sucesso ou falha): mostra a margem ate o teto
    # e a assinatura de quem esta no topo.
    for regs, dex, method in all_methods[:20]:
        print(f"DEX_TOP {dex} registers={regs} limit={limit} {method}")
    bad = [entry for entry in all_methods if entry[0] > limit]
    for regs, dex, method in bad[:20]:
        print(f"DEX_REGISTER_LIMIT {dex} registers={regs} limit={limit} {method}")
    if bad:
        print(f"FAIL: {len(bad)} metodo(s) acima de {limit} registradores")
        return 1
    print(f"OK: nenhum metodo acima de {limit} registradores")
    return 0

if __name__ == '__main__':
    sys.exit(main())
