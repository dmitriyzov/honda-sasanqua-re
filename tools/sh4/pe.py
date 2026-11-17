import struct,sys
class PE:
    def __init__(s,p):
        b=s.b=open(p,'rb').read(); o=struct.unpack_from('<I',b,0x3c)[0]
        n=struct.unpack_from('<H',b,o+6)[0]; sz=struct.unpack_from('<H',b,o+20)[0]
        s.base=struct.unpack_from('<I',b,o+24+28)[0]; s.secs=[]
        for i in range(n):
            q=o+24+sz+40*i; nm=b[q:q+8].rstrip(b'\0'); vs,va,rs,ra=struct.unpack_from('<IIII',b,q+8)
            s.secs.append((nm,va,max(vs,rs),ra,rs))
    def off(s,va):
        r=va-s.base
        for nm,v,size,ra,rs in s.secs:
            if v<=r<v+size: return ra+r-v if r-v<rs else None
    def u32(s,va): o=s.off(va); return None if o is None else struct.unpack_from('<I',s.b,o)[0]
    def u16(s,va): o=s.off(va); return struct.unpack_from('<H',s.b,o)[0]
    def cstr(s,va,wide=False):
        o=s.off(va); 
        if wide: e=o
        if wide:
            while s.b[e:e+2]!=b'\0\0': e+=2
            return s.b[o:e].decode('utf-16le')
        e=s.b.index(b'\0',o); return s.b[o:e].decode('latin1')
if __name__=='__main__':
    p=PE(sys.argv[1]); print('base',hex(p.base))
    for a in sys.argv[2:]: v=p.u32(int(a,16)); print(a,'->',hex(v) if v is not None else None)
