import sys,struct; sys.path.insert(0,'/private/tmp/claude-501/-Users-user-Documents-CR-V-Radio-firmware/0fe8000e-e140-456b-afa8-ecb7be0e9509/scratchpad'); from pe import PE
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
