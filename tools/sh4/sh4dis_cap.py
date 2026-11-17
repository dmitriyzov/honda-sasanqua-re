# SH4 LE disassembler for any WinCE PE in this firmware (capstone-based).
# Needs capstone >= 5 (CS_ARCH_SH):   python3 -m pip install --target <dir> capstone
#                                     PYTHONPATH=<dir> python3 -I sh4dis_cap.py ...
# usage: python3 -I sh4dis_cap.py <pefile> <startVA-hex> <len-hex>
# Every "mov.l/mov.w <addr>,rN" is annotated with the loaded value, its section, one extra
# deref for .data/.rdata, and "IAT dll!name-or-#ordinal" when the value is an import slot.
# generic SH4 LE disassembler for any PE:  dis.py <pefile> <startva> <len> [--iat]
import sys,struct,os,re
HERE=os.path.dirname(os.path.abspath(__file__))
# capstone is vendored one level up (tools/pylibs), installed with:
#   python3 -m pip install --target tools/pylibs capstone
sys.path.insert(0,os.path.join(HERE,os.pardir,'pylibs'))
sys.path.insert(0,os.path.join(HERE,'pylibs'))
sys.path.insert(0,HERE)
import capstone
from pe import PE
def iatmap(p):
    b=p.b; o=struct.unpack_from('<I',b,0x3c)[0]
    imp=struct.unpack_from('<I',b,o+24+104)[0]
    iat={}
    if not imp: return iat
    e=p.off(p.base+imp); i=0
    while True:
        oft,ts,fc,nameva,fthunk=struct.unpack_from('<IIIII',b,e+20*i)
        if not (oft or fthunk): break
        dll=p.cstr(p.base+nameva); names=oft or fthunk; k=0
        while True:
            t=p.u32(p.base+names+4*k)
            if not t: break
            nm=f"#{t&0xffff}" if t&0x80000000 else p.cstr(p.base+t+2)
            iat[p.base+fthunk+4*k]=(dll,nm); k+=1
        i+=1
    return iat
def main():
    path,s,n=sys.argv[1],int(sys.argv[2],16),int(sys.argv[3],16)
    p=PE(path); IAT=iatmap(p)
    md=capstone.Cs(capstone.CS_ARCH_SH,capstone.CS_MODE_SH4|capstone.CS_MODE_LITTLE_ENDIAN)
    md.skipdata=True
    def sec(v):
        for nm,vv,szz,ra,rs in p.secs:
            if p.base+vv<=v<p.base+vv+szz: return nm.decode()
        return '?'
    off=p.off(s)
    for i in md.disasm(p.b[off:off+n],s):
        note=''
        m=re.match(r'^(0x[0-9a-f]+),(r\d+)$',i.op_str)
        if m and i.mnemonic in ('mov.l','mov.w'):
            ea=int(m.group(1),16)
            v=p.u32(ea) if i.mnemonic=='mov.l' else p.u16(ea)
            if v is not None:
                if i.mnemonic=='mov.w' and v>=0x8000: v-=0x10000
                note=f"   ; = {v:#x} ({v}) [{sec(v)}]"
                if v in IAT: note+=f" IAT {IAT[v][0]}!{IAT[v][1]}"
                else:
                    d=p.u32(v) if sec(v) in ('.data','.rdata') else None
                    if d is not None:
                        note+=f" ->{d:#x}"
                        if v in IAT: pass
        if i.mnemonic=='mov.l' and re.match(r'^@r\d+,r\d+$',i.op_str): pass
        print(f"{i.address:#010x}  {i.bytes.hex():8s} {i.mnemonic:12s}{i.op_str}{note}")
main()
