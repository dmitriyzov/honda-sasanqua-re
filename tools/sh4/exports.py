import sys,os
HERE=os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0,HERE)                                  # pe.py lives beside the sh4 tools
sys.path.insert(0,os.path.join(HERE,os.pardir,'sh4'))    # ...or one level over, for other dirs
sys.path.insert(0,os.path.join(HERE,os.pardir,'pylibs')) # vendored capstone, if present
import struct
from pe import PE
p=PE(sys.argv[1]); b=p.b
o=struct.unpack_from('<I',b,0x3c)[0]; ed=struct.unpack_from('<I',b,o+24+96)[0]
e=p.off(p.base+ed); _,_,_,_,nm,base,nf,nn,af,an,ao=struct.unpack_from('<IIHHIIIIIII',b,e)
names={}
for i in range(nn):
    names[p.u16(p.base+ao+2*i)+base]=p.cstr(p.base+p.u32(p.base+an+4*i))
want=[int(x) for x in sys.argv[2:]]
print('nfuncs',nf,'nnames',nn,'base',base)
for ordn in (want or range(base,base+nf)):
    print(ordn, hex(p.base+p.u32(p.base+af+4*(ordn-base))), names.get(ordn,''))
