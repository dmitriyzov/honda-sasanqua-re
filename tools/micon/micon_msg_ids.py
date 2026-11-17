# MiconMsgLib.dll: message class -> 2-byte Micon wire id (read from each ctor: this+4/this+5).
#
# usage: python3 -I micon_msg_ids.py <MiconMsgLib.dll> <rtti.json> [name-substring]
#   <rtti.json>       produced by tools/sh4/rtti_map.py over the same DLL
#   [name-substring]  filter on class name; default "Camera"
#
# Example:
#   python3 -I tools/sh4/rtti_map.py  .../MiconMsgLib.dll  > micon_rtti.json
#   python3 -I tools/micon/micon_msg_ids.py .../MiconMsgLib.dll micon_rtti.json Camera

import sys,os,struct,json
HERE=os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0,HERE)
sys.path.insert(0,os.path.join(HERE,os.pardir,'sh4'))    # pe.py
from pe import PE

if len(sys.argv) < 3:
    print(__doc__ or "usage: micon_msg_ids.py <MiconMsgLib.dll> <rtti.json> [substring]")
    raise SystemExit(1)
p=PE(sys.argv[1]); b=p.b
m=json.load(open(sys.argv[2]))
o=struct.unpack_from('<I',b,0x3c)[0]; ed=struct.unpack_from('<I',b,o+24+96)[0]
e=p.off(p.base+ed); _,_,_,_,nm,base,nf,nn,af,an,ao=struct.unpack_from('<IIHHIIIIIII',b,e)
ords={base+i:p.base+p.u32(p.base+af+4*i) for i in range(nf)}
vt2n={}
for k,vs in m.items():
    for v in vs: vt2n[v['vtable']]=k.replace('.?AV','').replace('@@','')
def ids(va):
    off=p.off(va)
    if off is None: return None
    d=b[off:off+0x30]; r0=None; f4=f5=None; vt=None
    for j in range(0,len(d)-1,2):
        w=struct.unpack_from('<H',d,j)[0]
        if (w&0xf000)==0xe000 and ((w>>8)&0xf)==0: r0=w&0xff
        elif (w&0xff00)==0x7000 and r0 is not None:
            i8=w&0xff; r0=(r0+(i8-256 if i8>127 else i8))&0xff
        elif (w&0xff00)==0x8000 and (w&0xf)==4 and r0 is not None: f4=r0
        elif (w&0xff00)==0x8000 and (w&0xf)==5 and r0 is not None: f5=r0
        elif (w&0xf000)==0xd000:
            ea=((va+j+4)&~3)+(w&0xff)*4
            v=p.u32(ea)
            if v in vt2n: vt=vt2n[v]
    return f4,f5,vt
want=sys.argv[3] if len(sys.argv)>3 else "Camera"
seen={}
for ordn,va in sorted(ords.items()):
    r=ids(va)
    if not r: continue
    f4,f5,vt=r
    if vt and f4 is not None and f5 is not None and want in vt:
        seen.setdefault((f4,f5),set()).add(vt)
for (a,c),names in sorted(seen.items()):
    print(f"id bytes {a:#04x} {c:#04x}   word {(a<<8|c):#06x}   {sorted(names)}")
