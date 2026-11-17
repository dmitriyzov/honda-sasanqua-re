# Find the SH4 function start (push chain + sts.l pr,@-r15) at or before each address.
import sys,struct,os; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__))); from pe import PE
p=PE(sys.argv[1])
def h(a): return struct.unpack_from('<H',p.b,p.off(a))[0]
def is_push(w): return (w & 0xff0f)==0x2f06 and ((w>>4)&0xf)>=8   # mov.l rN,@-r15 (r8..r14)
for s in sys.argv[2:]:
    a=int(s,16)&~1
    x=a
    while x>a-0x4000:
        if h(x)==0x4f22:  # sts.l pr,@-r15
            st=x
            while is_push(h(st-2)): st-=2
            # skip if this is not preceded by a function end / pool (heuristic accepted)
            print(s,'->',hex(st)); break
        x-=2
