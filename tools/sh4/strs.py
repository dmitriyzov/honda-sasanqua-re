import re,sys,os
# usage: strs.py pattern dir  -> per-file counts + up to N samples (ascii + utf16le)
pat=re.compile(sys.argv[1].encode()); d=sys.argv[2]; N=int(sys.argv[3]) if len(sys.argv)>3 else 0
A=re.compile(rb'[\x20-\x7e]{5,}'); U=re.compile(rb'(?:[\x20-\x7e]\x00){5,}')
for f in sorted(os.listdir(d)):
    if not f.lower().endswith(('.exe','.dll')): continue
    b=open(os.path.join(d,f),'rb').read()
    hits=[m.group() for m in A.finditer(b) if pat.search(m.group())]
    hits+=[m.group().decode('utf-16le').encode()+b' [u16]' for m in U.finditer(b) if pat.search(m.group().decode('utf-16le').encode())]
    if hits:
        print(f"{f}: {len(hits)}")
        for h in sorted(set(hits))[:N]: print("   ",h.decode(errors='replace'))
