# Print SH4 function starts (push chain + sts.l pr) within [lo,hi). Leaf functions are missed.
import sys,struct,os; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__))); from pe import PE
p=PE(sys.argv[1]); lo=int(sys.argv[2],16); hi=int(sys.argv[3],16)
def h(a): return struct.unpack_from('<H',p.b,p.off(a))[0]
def is_push(w): return (w & 0xff0f)==0x2f06 and ((w>>4)&0xf)>=8
st=set()
for a in range(lo,hi,2):
    if h(a)==0x4f22:
        s=a
        while is_push(h(s-2)): s-=2
        st.add(s)
print(' '.join('%x'%s for s in sorted(st)))
