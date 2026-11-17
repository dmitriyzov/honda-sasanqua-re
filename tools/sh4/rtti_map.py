# MSVC RTTI map for a PE: class name -> vtable(s) + virtual methods + base classes.
# Recovers the vtable-only classes Ghidra auto-analysis misses (TypeDescriptor -> COL -> vtable).
# usage: python3 -I rtti_map.py <pefile> <out.json> [name-substring ...]
# Full MSVC RTTI map for a PE: class name -> vtable(s), methods, base classes.
import sys,struct,re,os,json
import sys,os
HERE=os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0,HERE)                                  # pe.py lives beside the sh4 tools
sys.path.insert(0,os.path.join(HERE,os.pardir,'sh4'))    # ...or one level over, for other dirs
sys.path.insert(0,os.path.join(HERE,os.pardir,'pylibs')) # vendored capstone, if present
from pe import PE
p=PE(sys.argv[1]); b=p.b
def va(off):
    for n,v,sz,ra,rs in p.secs:
        if ra<=off<ra+rs: return p.base+v+off-ra
text=[(p.base+v,p.base+v+sz) for n,v,sz,ra,rs in p.secs if n==b'.text'][0]
# index every 4-aligned dword value -> list of VAs holding it
idx={}
for off in range(0,len(b)-3,4):
    val=struct.unpack_from('<I',b,off)[0]
    if val: idx.setdefault(val,[]).append(off)
def refs(val):
    return [va(o) for o in idx.get(val,()) if va(o) is not None]
# TypeDescriptors
td_by_va={}
for m in re.finditer(rb'\.\?A[VU][^\x00]{0,400}@@\x00',b):
    nm=m.group()[:-1].decode(); t=va(m.start())-8
    if t is not None: td_by_va[t]=nm
def bases(chd):
    n=p.u32(chd+8); arr=p.u32(chd+0xc); out=[]
    if not arr: return out
    for i in range(min(n or 0,40)):
        bcd=p.u32(arr+4*i)
        if not bcd: break
        td=p.u32(bcd)
        out.append((td_by_va.get(td,hex(td) if td else '?'), p.u32(bcd+8)))
    return out
classes={}
for td,nm in td_by_va.items():
    for cr in refs(td):
        col=cr-0xc
        if p.u32(col) not in (0,1): continue
        if p.u32(col+0xc)!=td: continue
        chd=p.u32(col+0x10)
        for vr in refs(col):
            vt=vr+4; meths=[]
            for k in range(200):
                f=p.u32(vt+4*k)
                if f is None or not (text[0]<=f<text[1]): break
                meths.append(f)
            if not meths: continue
            classes.setdefault(nm,[]).append(dict(vtable=vt,offset=p.u32(col+4),methods=meths,bases=bases(chd) if chd else []))
json.dump(classes,open(sys.argv[2],'w'),indent=0,default=str)
print("classes:",len(classes))
for q in sys.argv[3:]:
    for nm,vs in classes.items():
        if q in nm:
            for v in vs:
                print(f"\n{nm}  vtable={v['vtable']:#x} off={v['offset']:#x} nmeth={len(v['methods'])}")
                print("  bases: "+", ".join(f"{bn}@{bo}" for bn,bo in v['bases']))
                print("  meths: "+" ".join(f"{k}:{f:#x}" for k,f in enumerate(v['methods'])))
