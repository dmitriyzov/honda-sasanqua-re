# Find the SH4 instructions that load given literal-pool addresses (mov.l @(disp,PC),Rn = 0xDndd).
# Prints the instruction VA for each pool VA; feed those to ScanBackDecomp/CreateDecompSafe.
# usage: python3 -I poolusers.py <pefile> <hexPoolVA> [...]
import sys, os, struct
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
from pe import PE
p = PE(sys.argv[1]); b = p.b
want = {int(a, 16) for a in sys.argv[2:]}
for n, v, sz, ra, rs in p.secs:
    if n != b'.text': continue
    base = p.base + v
    for off in range(ra, ra + min(sz, rs) - 1, 2):
        ins = struct.unpack_from('<H', b, off)[0]
        if ins >> 12 != 0xD: continue
        pc = base + off - ra
        lit = (pc & ~3) + 4 + (ins & 0xff) * 4
        if lit in want: print('%06x loads %06x' % (pc, lit))
