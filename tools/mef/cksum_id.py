import sys,struct,zlib
secs=[('NAVI',0x1000,0x4ad33bc,0x879bd525),('SYS',0x4ad4800,0x16b300,0xfa40d091),
 ('LDA',0x4c40000,0x257a7b,0xecc4d4d4),('SSI',0x4e98000,0xced82c,0xe422a65e),
 ('DATA0',0x5b86000,0x4c00000,0x05589ad3),('DATA1',0xa786000,0x213bad8,0x161d41ca),
 ('DATA2',0xc8c2000,0x65ff,0xffc7f9a9)]
f=open(sys.argv[1],'rb')
def read(off,size):
    f.seek(off); return f.read(size)
def reflect(x,n=32):
    r=0
    for i in range(n):
        r=(r<<1)|((x>>i)&1)
    return r
# CRC poly list (normal form)
polys=[0x04C11DB7,0x1EDC6F41,0xA833982B,0x814141AB,0x000000AF,0x741B8CD7,0x32583499,
 0x04C11DB6,0x00000007,0x1021<<16|0x1021,0x000000D5,0x00000001,0x80000057,0x80000062,
 0x82608EDB,0x8F6E37A0,0x5D6DCB4C,0x00400007,0xEB31D82E,0xC1467855]
def mktbl(poly,refin):
    t=[]
    if refin:
        rp=reflect(poly)
        for i in range(256):
            c=i
            for _ in range(8): c=(c>>1)^rp if c&1 else c>>1
            t.append(c&0xffffffff)
    else:
        for i in range(256):
            c=(i<<24)&0xffffffff
            for _ in range(8): c=((c<<1)^poly)&0xffffffff if c&0x80000000 else (c<<1)&0xffffffff
            t.append(c&0xffffffff)
    return t
def crc_raw(data,t,init,refin):
    c=init&0xffffffff
    if refin:
        for b in data: c=(c>>8)^t[(c^b)&0xff]
    else:
        for b in data: c=((c<<8)&0xffffffff)^t[((c>>24)^b)&0xff]
    return c&0xffffffff
def crc_finals(c):
    # candidate final values from refout x xorout
    out=set()
    for v in (c, reflect(c)):
        out.add(v); out.add(v^0xffffffff)
    return out

# screen on smallest section
nm,off,size,target=secs[-1]
data=read(off,size)
cands=[]
for poly in polys:
    for refin in (True,False):
        t=mktbl(poly,refin)
        for init in (0,0xffffffff):
            c=crc_raw(data,t,init,refin)
            fin=crc_finals(c)
            if target in fin:
                cands.append((poly,refin,init))
# also simple checksums on screen section
def simple(data):
    r={}
    r['sum8']=sum(data)&0xffffffff
    r['sum8_neg']=(-sum(data))&0xffffffff
    r['xor32']=0
    import array
    pad=data+b'\x00'*((-len(data))%4)
    w=struct.unpack('<%dI'%(len(pad)//4),pad)
    s=0
    x=0
    for v in w: s=(s+v)&0xffffffff; x^=v
    r['sum32le']=s; r['xor32']=x; r['sum32le_neg']=(-s)&0xffffffff
    wb=struct.unpack('>%dI'%(len(pad)//4),pad); r['sum32be']=sum(wb)&0xffffffff
    r['adler32']=zlib.adler32(data)&0xffffffff
    r['crc32_std']=zlib.crc32(data)&0xffffffff
    # fletcher32
    s1=s2=0
    h=struct.unpack('<%dH'%(len(pad)//2),pad)
    for v in h: s1=(s1+v)%65535; s2=(s2+s1)%65535
    r['fletcher32']=(s2<<16)|s1
    return r
sm=simple(data)
print(f"screen on {nm} ({size} bytes), target {target:#010x}")
print("simple matches:",[k for k,v in sm.items() if v==target] or "none")
print("CRC candidate configs matching screen:",len(cands))
for poly,refin,init in cands: print(f"   poly={poly:#010x} refin={refin} init={init:#010x}")
# confirm candidates on ALL sections
print("\nConfirming on all 7 sections:")
for poly,refin,init in cands:
    t=mktbl(poly,refin); okall=True; detail=None
    # find which (final-transform,xorout) worked on screen, reuse
    for ref_final in (False,True):
        for xorout in (0,0xffffffff):
            good=True
            for snm,soff,ssize,sck in secs:
                d=read(soff,ssize); c=crc_raw(d,t,init,refin)
                v=reflect(c) if ref_final else c
                if (v^xorout)&0xffffffff != sck: good=False; break
            if good:
                print(f"  *** ALL MATCH: poly={poly:#010x} refin={refin} init={init:#010x} reflect_out={ref_final} xorout={xorout:#010x}")
                detail=True
    if detail is None:
        print(f"  (screen-only) poly={poly:#010x} refin={refin} init={init:#010x} did not match all")
