import sys,struct
secs=[('NAVI',0x1000,0x4ad33bc,0x879bd525),('SYS',0x4ad4800,0x16b300,0xfa40d091),
 ('LDA',0x4c40000,0x257a7b,0xecc4d4d4),('SSI',0x4e98000,0xced82c,0xe422a65e),
 ('DATA0',0x5b86000,0x4c00000,0x05589ad3),('DATA1',0xa786000,0x213bad8,0x161d41ca),
 ('DATA2',0xc8c2000,0x65ff,0xffc7f9a9)]
f=open(sys.argv[1],'rb')
def read(off,size): f.seek(off); return f.read(size)
def bswap(x): return struct.unpack('<I',struct.pack('>I',x))[0]
M=0xffffffff
def words(data,endian,wsz,skip):
    d=data[skip:]
    d=d[:len(d)-(len(d)%wsz)]
    fmt='<' if endian=='le' else '>'
    code={1:'B',2:'H',4:'I'}[wsz]
    return struct.unpack('%s%d%s'%(fmt,len(d)//wsz,code),d)
mults=[1,2,3,5,7,9,17,31,33,37,39,41,65,101,127,129,257,65599,16777619]
inits=[0,1,M,0xdeadbeef,0x811c9dc5]
def run_screen():
    nm,off,size,target=secs[-1]; data=read(off,size)
    hits=[]
    for wsz in (1,2,4):
        for endian in ('le','be'):
            W=words(data,endian,wsz,0)
            Ws=words(data,endian,wsz,0x200)
            for src,sk in ((W,0),(Ws,0x200)):
                for m in mults:
                    for op in ('add','xor'):
                        for init in inits:
                            h=init
                            if op=='add':
                                for x in src: h=(h*m+x)&M
                            else:
                                for x in src: h=((h*m)&M)^x
                            for cand in (h,bswap(h)):
                                if cand==target:
                                    hits.append((wsz,endian,sk,m,op,init,'bswap' if cand!=h else 'plain'))
    return hits
hits=run_screen()
print("word-hash screen on DATA2, target 0xffc7f9a9:",len(hits),"hits")
for h in hits[:20]: print("  ",h)
# confirm any hit on all sections
def compute(off,size,wsz,endian,sk,m,op,init):
    d=read(off,size); W=words(d,endian,wsz,sk); h=init
    if op=='add':
        for x in W: h=(h*m+x)&M
    else:
        for x in W: h=((h*m)&M)^x
    return h
for (wsz,endian,sk,m,op,init,bs) in hits:
    allok=True
    for snm,soff,ssize,sck in secs:
        h=compute(soff,ssize,wsz,endian,sk,m,op,init)
        v=bswap(h) if bs=='bswap' else h
        if v!=sck: allok=False;break
    if allok: print("  *** ALL 7 MATCH:",wsz,endian,'skip',sk,'mult',m,op,'init',hex(init),bs)
if not hits: print("  (no word-hash hit on screen)")
