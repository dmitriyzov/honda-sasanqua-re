# MiconMsgLib.dll export ordinal -> message class, for the ordinals a head-unit module imports.
# A constructor is identified by the RTTI vtable it loads (SH4 mov.l @(disp,PC) literals in its
# first 64 instructions); a virtual method by its slot in a class vtable. Plain getters are
# shared (identical-code folded) between classes and come out as "-": identify those by the
# constructor called next to them instead.
#
# usage: python3 -I micon_ord_class.py <MiconMsgLib.dll> <rtti.json> <ordinal> [ordinal ...]
#   <rtti.json>  from tools/sh4/rtti_map.py over the same DLL
import sys, os, struct, json
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, os.pardir, 'sh4'))
from pe import PE

if len(sys.argv) < 4:
    print(__doc__ or "usage"); raise SystemExit(1)
p = PE(sys.argv[1]); b = p.b
m = json.load(open(sys.argv[2]))
vt, meth = {}, {}
for k, vs in m.items():
    n = k.replace('.?AV', '').replace('@@', '')
    for v in vs:
        vt[v['vtable']] = n
        for i, f in enumerate(v['methods']): meth.setdefault(f, []).append('%s[%d]' % (n, i))
o = struct.unpack_from('<I', b, 0x3c)[0]; ed = struct.unpack_from('<I', b, o + 24 + 96)[0]
e = p.off(p.base + ed); _, _, _, _, nm, base, nf, nn, af, an, ao = struct.unpack_from('<IIHHIIIIIII', b, e)
ords = {base + i: p.base + struct.unpack_from('<I', b, p.off(p.base + af) + 4 * i)[0] for i in range(nf)}
for a in sys.argv[3:]:
    n = int(a); va = ords.get(n)
    if va is None: print(n, '?'); continue
    out = []
    if va in meth: out.append('vmethod of ' + ','.join(meth[va][:3]))
    off = p.off(va)
    for i in range(64):
        ins = struct.unpack_from('<H', b, off + 2 * i)[0]
        if ins >> 12 == 0xD:
            lit = ((va + 2 * i) & ~3) + 4 + (ins & 0xff) * 4
            lo = p.off(lit)
            if lo is not None:
                w = struct.unpack_from('<I', b, lo)[0]
                if w in vt: out.append('loads vtable ' + vt[w])
        if ins == 0x000b: break      # rts
    print(n, hex(va), '; '.join(dict.fromkeys(out)) or '-')
