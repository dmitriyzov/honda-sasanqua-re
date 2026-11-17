import sys; import os; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__))); from pe import PE
p=PE(sys.argv[1]); PT=int(sys.argv[2],16); NP=int(sys.argv[3],16); RT=int(sys.argv[4],16); NS=int(sys.argv[5]); flt=[int(x,16) for x in sys.argv[6:]]
names={}
for i in range(NP):
    r=p.u32(PT+4*i); names[i]=p.cstr(r+2) if r and p.b[p.off(r)+2:p.off(r)+5]==b'RN_' else '-'
for s in range(NS):
    t=p.u32(RT+4*s); k=0; out=[]
    while True:
        e=p.u32(t+4*k)
        if not e: break
        code=p.u32(e); n=p.u16(e+4); lst=p.u32(e+8); b0=p.b[p.off(e)+0xc] if p.off(e+0xc) else None
        part=code>>24; fn=(code>>16)&0xff
        dests=[p.u16(lst+2*j) for j in range(n)] if lst else []
        if not flt or part in flt or any(d in flt for d in dests):
            out.append(f'   {names.get(part,part)}[{part:#04x}].f{fn} (code {code:#010x}, b={b0}) -> '+', '.join(f'{names.get(d,d)}' for d in dests))
        k+=1
    print(f'site {s}: {k} entries'); print('\n'.join(out))
