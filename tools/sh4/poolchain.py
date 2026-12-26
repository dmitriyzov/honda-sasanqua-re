# Annotate a Ghidra decompile: for every _LAB_/_DAT_/PTR_..._XXXXXXXX token, follow the pointer
# chain (up to 3 levels) through the PE and print what it ends at (import, UTF-16/ASCII string).
# usage: python3 -I poolchain.py <pefile> <decompile.c>   -> prints "addr: chain" lines, deduped
import sys, os, re, struct
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
from pe import PE
p = PE(sys.argv[1]); b = p.b
o = struct.unpack_from('<I', b, 0x3c)[0]; idir = struct.unpack_from('<I', b, o + 24 + 96 + 8)[0]
imp = {}; i = p.off(p.base + idir)
while i is not None:
    oft, ts, fc, nm, ft = struct.unpack_from('<IIIII', b, i)
    if nm == 0: break
    dll = b[p.off(p.base + nm):].split(b'\0')[0].decode(); t = oft or ft; k = 0
    while True:
        e = struct.unpack_from('<I', b, p.off(p.base + t) + 4 * k)[0]
        if e == 0: break
        imp[p.base + ft + 4 * k] = dll + '!' + (('ord%d' % (e & 0xffff)) if e & 0x80000000 else b[p.off(p.base + e) + 2:].split(b'\0')[0].decode()); k += 1
    i += 20
def txt(va):
    off = p.off(va)
    if off is None: return None
    e = off
    while e < len(b) - 1 and b[e:e + 2] != b'\0\0' and e - off < 400: e += 2
    try:
        s = b[off:e].decode('utf-16le')
        if 2 < len(s) < 200 and all(32 <= ord(c) < 127 for c in s): return 'u"%s"' % s
    except UnicodeDecodeError: pass
    t = b[off:off + 200].split(b'\0')[0]
    if 3 < len(t) < 200 and all(32 <= c < 127 for c in t): return '"%s"' % t.decode()
def chain(va, d=0):
    if va in imp: return imp[va]
    s = txt(va)
    if s and d > 0: return s
    off = p.off(va)
    if off is None or d >= 3: return None
    w = struct.unpack_from('<I', b, off)[0]
    if w in imp: return imp[w]
    r = chain(w, d + 1)
    return r
seen = set()
for m in re.finditer(r'(?:_LAB|_DAT|LAB|DAT|PTR_[A-Za-z0-9_]*?)_00([0-9a-f]{6})\b', open(sys.argv[2]).read()):
    va = int(m.group(1), 16)
    if va in seen: continue
    seen.add(va); r = chain(va)
    if r: print('%06x: %s' % (va, r))
