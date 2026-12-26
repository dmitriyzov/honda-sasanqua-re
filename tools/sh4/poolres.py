# Resolve SH4 literal-pool words: for each VA, print the dword stored there and what it points
# at (an import "dll!name/ordN", a UTF-16 string, or an ASCII string).
# Ghidra shows these as _LAB_xxxxxxxx / _DAT_xxxxxxxx in decompiles; this names them.
#
# usage: python3 -I poolres.py <pefile> <hexVA> [hexVA ...]
import sys, os, struct
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from pe import PE

if len(sys.argv) < 3:
    print(__doc__ or "usage: poolres.py <pefile> <hexVA>..."); raise SystemExit(1)
p = PE(sys.argv[1]); b = p.b
o = struct.unpack_from('<I', b, 0x3c)[0]
idir = struct.unpack_from('<I', b, o + 24 + 96 + 8)[0]
imp = {}
i = p.off(p.base + idir)
while i is not None:
    oft, ts, fc, nm, ft = struct.unpack_from('<IIIII', b, i)
    if nm == 0: break
    dll = b[p.off(p.base + nm):].split(b'\0')[0].decode()
    t = oft or ft; k = 0
    while True:
        e = struct.unpack_from('<I', b, p.off(p.base + t) + 4 * k)[0]
        if e == 0: break
        name = ('ord%d' % (e & 0xffff)) if e & 0x80000000 else b[p.off(p.base + e) + 2:].split(b'\0')[0].decode()
        imp[p.base + ft + 4 * k] = dll + '!' + name; k += 1
    i += 20

def text_at(va):
    off = p.off(va)
    if off is None: return None
    e = off
    while e < len(b) - 1 and b[e:e + 2] != b'\0\0': e += 2
    try:
        s = b[off:e].decode('utf-16le')
        if 2 < len(s) < 200 and all(32 <= ord(c) < 127 for c in s): return 'u"' + s + '"'
    except UnicodeDecodeError:
        pass
    t = b[off:].split(b'\0')[0]
    if 3 < len(t) < 200 and all(32 <= c < 127 for c in t): return '"' + t.decode() + '"'
    return None

for a in sys.argv[2:]:
    va = int(a, 16); off = p.off(va)
    if off is None: print(hex(va), 'not mapped'); continue
    w = struct.unpack_from('<I', b, off)[0]
    print(hex(va), hex(w), imp.get(w) or text_at(w) or '')
