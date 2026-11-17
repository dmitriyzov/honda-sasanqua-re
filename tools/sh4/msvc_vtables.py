# List MSVC vtables for classes whose RTTI name contains a substring. usage: msvc_vtables.py pe substr [nmethods]
import sys,struct,re,os; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__))); from pe import PE
p=PE(sys.argv[1]); b=p.b; sub=sys.argv[2].encode(); N=int(sys.argv[3]) if len(sys.argv)>3 else 40
def va(off):
    for n,v,sz,ra,rs in p.secs:
        if ra<=off<ra+rs: return p.base+v+off-ra
def words(val):
    pat=struct.pack('<I',val); return [va(m.start()) for m in re.finditer(re.escape(pat),b) if m.start()%4==0]
text=[(p.base+v,p.base+v+sz) for n,v,sz,ra,rs in p.secs if n==b'.text'][0]
for m in re.finditer(rb'\.\?AV[^\x00]*'+re.escape(sub)+rb'[^\x00]*@@\x00',b):
    name=m.group()[:-1].decode(); td=va(m.start())-8
    for col_ref in words(td):
        col=col_ref-0xc
        for vt_m1 in words(col):
            vt=vt_m1+4; meths=[]
            for k in range(N):
                f=p.u32(vt+4*k)
                if f is None or not (text[0]<=f<text[1]): break
                meths.append(f)
            print(f'{name} vtable {vt:#x} (offset-in-obj {p.u32(col+4):#x}) {len(meths)} methods')
            print('   '+' '.join(f'{k}:{f:#x}' for k,f in enumerate(meths)))
