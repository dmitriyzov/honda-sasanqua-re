#!/usr/bin/env python3
# Remove section entries from a SwUpdate.mef table of contents WITHOUT moving any bytes.
#
# WHY: LoadingApp.exe locates each section by SUBSTRING SEARCH for its key ("SYS_INF=" etc.) in
# the header's ASCII block, and when a key is absent it simply ZEROES that entry's record and
# carries on (verified: NAVI 0x1a712, SYS 0x1a76c, LDA 0x1a78c, DATA 0x1a97a; the parser returns
# 0 on not-found via the epilogue at 0x18310).  The stock package already omits FONT_INF /
# TLP_INF / MODELA_INF / MODELD_INF and flashes fine, so "not listed => not written" is normal,
# exercised behaviour.  Dropping SYS_INF removes the V850 sub-CPU serial download; dropping
# LDA_INF stops the updater replacing itself.  Those are the two hard-to-recover operations.
# Full reasoning: analysis/LoadingApp-VersionGate.txt
#
# HOW: the dropped ASCII line is overwritten with SPACES of exactly the same length, and the
# matching 0x20-byte binary record is zeroed.  Nothing moves: no offset, no size, no payload.
# The dropped payload stays in the file as dead space that nothing points at any more.
#
# The binary table is at 0x404, stride 0x20, fields:
#   +0x00 u64 offset | +0x08 u64 size | +0x10 u32 cksum | +0x14 u32 loadaddr
#   +0x18 u32 reserved | +0x1c u32 flag
# Records are matched to ASCII entries by (offset,size,cksum), not by position, so a layout
# surprise is detected rather than silently mis-zeroed.
#
# USAGE
#   python3 -I mef_drop_sections.py in.mef out.mef SYS_INF LDA_INF
#   python3 -I mef_drop_sections.py in.mef --list
# THEN run mef_repack.py on the output to fix the header checksum and size field.
import sys, re, struct

HDR = 0x1000
TBL = 0x404
STRIDE = 0x20
LINE = re.compile(rb'^([A-Z0-9]+)_INF=0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+)[ \t\r]*$', re.M)

def entries(b):
    out = []
    for m in LINE.finditer(b[:HDR]):
        nm, off, size, ck, flag, addr = m.groups()
        out.append(dict(name=nm.decode()+'_INF', span=m.span(),
                        off=int(off,16), size=int(size,16), ck=int(ck,16),
                        flag=int(flag,16), addr=int(addr,16)))
    return out

def find_record(b, e):
    """Return the binary-table offset whose (offset,size,cksum) match this ASCII entry."""
    hits = []
    base = TBL
    while base + STRIDE <= HDR:
        off  = struct.unpack_from('<Q', b, base)[0]
        size = struct.unpack_from('<Q', b, base+8)[0]
        ck   = struct.unpack_from('<I', b, base+0x10)[0]
        if (off, size, ck) == (e['off'], e['size'], e['ck']) and size:
            hits.append(base)
        base += STRIDE
    return hits

def main():
    if len(sys.argv) < 3:
        print(__doc__); return 1
    src, dst = sys.argv[1], sys.argv[2]
    drop = [a.upper() for a in sys.argv[3:]]
    b = bytearray(open(src, 'rb').read())
    es = entries(b)

    print("table of contents (%d entries):" % len(es))
    for e in es:
        recs = find_record(b, e)
        print("  %-9s off=0x%010x size=0x%08x ck=0x%08x flag=%d addr=0x%08x  record@%s"
              % (e['name'], e['off'], e['size'], e['ck'], e['flag'], e['addr'],
                 ','.join(hex(r) for r in recs) or 'NONE'))
    if dst == '--list':
        return 0

    if not drop:
        print("ERROR: nothing to drop"); return 1
    names = {e['name'] for e in es}
    for d in drop:
        if d not in names:
            print("ERROR: %s is not in this package" % d); return 1
    if 'NAVI_INF' in drop:
        print("ERROR: refusing to drop NAVI_INF (it carries HMIManager.exe)"); return 1

    for e in es:
        if e['name'] not in drop:
            continue
        recs = find_record(b, e)
        if len(recs) != 1:
            print("ERROR: %s matched %d binary records, expected exactly 1" % (e['name'], len(recs)))
            return 1
        s, t = e['span']
        if t > s and b[t-1] == 0x0d:                  # keep the line's CR so the blanked line
            t -= 1                                    # still ends CRLF, exactly like the others
        b[s:t] = b' ' * (t - s)                       # blank the ASCII line, same length
        b[recs[0]:recs[0]+STRIDE] = b'\0' * STRIDE    # zero the binary record
        print("DROPPED %-9s ascii 0x%x..0x%x blanked (%d bytes), record @0x%x zeroed"
              % (e['name'], s, t, t - s, recs[0]))

    assert len(b) == len(open(src,'rb').read()), "file size changed - refusing to write"
    open(dst, 'wb').write(b)
    print("wrote %s (size unchanged: %d bytes)" % (dst, len(b)))
    print("NEXT: python3 -I mef_repack.py %s <final.mef>   # fixes header checksum + size field" % dst)
    return 0

sys.exit(main())
