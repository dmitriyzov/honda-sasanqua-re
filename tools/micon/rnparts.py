import sys,struct; import os; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__))); from pe import PE
p=PE(sys.argv[1]); T=int(sys.argv[2],16); n=int(sys.argv[3]); filt=sys.argv[4] if len(sys.argv)>4 else ''
for i in range(n):
    r=p.u32(T+4*i)
    if not r or p.b[p.off(r)+2:p.off(r)+5]!=b'RN_': print(f'{i:3d} 0x{i:02x}  (empty -> {r:#x})'); continue
    nm=p.cstr(r+2); a0=p.u16(r); ver,n1,n2=p.u16(r+0x42),p.u16(r+0x44),p.u16(r+0x46)
    ptrs=[p.u32(r+0x48+4*k) for k in range(4)]
    print(f'{i:3d} 0x{i:02x} {nm:24s} hdr={a0:#06x} ver={ver} nfunc={n1} n2={n2} ptrs={[hex(x) for x in ptrs]}')
    if filt and filt in nm:
        ft=ptrs[0]
        for k in range(n1):
            d=p.u32(ft+4*k); print('      func',k,hex(d),[hex(p.u32(d+4*j)) for j in range(4)])
