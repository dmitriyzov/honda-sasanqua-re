#!/usr/bin/env python3
# Make the MEF header's BINARY table of contents agree with its ASCII one.
#
# The header carries the section list twice: as ASCII text ("NAVI_INF=0x...,0x...,0x...,0x1,0x...")
# from about 0x704, and as 0x20-byte binary records from 0x404:
#   +0x00 u64 offset | +0x08 u64 size | +0x10 u32 cksum | +0x14 u32 loadaddr
#   +0x18 u32 reserved | +0x1c u32 flag
# LoadingApp.exe reads the ASCII copy (it substring-searches for each key; see
# analysis/LoadingApp-VersionGate.txt), and no .text code was found loading the binary table's
# base - so it looks like packaging-tool output.  "Looks like" is not "is", and making the two
# agree costs nothing, so after mef_repack.py changes an ASCII checksum, run this to carry the
# same value into the binary record.  Records are matched by (offset,size), never by position.
#
# USAGE
#   python3 -I mef_sync_bintoc.py file.mef --verify
#   python3 -I mef_sync_bintoc.py in.mef out.mef
import sys, re, struct

HDR, TBL, STRIDE = 0x1000, 0x404, 0x20
LINE = re.compile(rb'^([A-Z0-9]+)_INF=0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+)[ \t\r]*$', re.M)

def main():
    if len(sys.argv) < 3:
        print(__doc__); return 1
    src, dst = sys.argv[1], sys.argv[2]
    b = bytearray(open(src, 'rb').read())
    ascii_entries = []
    for m in LINE.finditer(b[:HDR]):
        nm, off, size, ck, flag, addr = m.groups()
        ascii_entries.append((nm.decode()+'_INF', int(off,16), int(size,16),
                              int(ck,16), int(flag,16), int(addr,16)))
    bad = 0
    print("%-9s %-12s %-12s %s" % ("section", "ascii cksum", "binary cksum", "status"))
    for name, off, size, ck, flag, addr in ascii_entries:
        found = None
        base = TBL
        while base + STRIDE <= HDR:
            if (struct.unpack_from('<Q', b, base)[0], struct.unpack_from('<Q', b, base+8)[0]) == (off, size) and size:
                found = base; break
            base += STRIDE
        if found is None:
            print("%-9s 0x%08x   %-12s NO BINARY RECORD (nothing to sync)" % (name, ck, "-")); continue
        rck   = struct.unpack_from('<I', b, found+0x10)[0]
        rflag = struct.unpack_from('<I', b, found+0x1c)[0]
        raddr = struct.unpack_from('<I', b, found+0x14)[0]
        probs = []
        if rck   != ck:   probs.append("cksum")
        if rflag != flag: probs.append("flag")
        if raddr != addr: probs.append("addr")
        if not probs:
            print("%-9s 0x%08x   0x%08x   ok  (record@0x%x)" % (name, ck, rck, found)); continue
        bad += 1
        print("%-9s 0x%08x   0x%08x   MISMATCH %s (record@0x%x)%s"
              % (name, ck, rck, "+".join(probs), found, "" if dst == '--verify' else " -> fixed"))
        if dst != '--verify':
            struct.pack_into('<I', b, found+0x10, ck)
            struct.pack_into('<I', b, found+0x14, addr)
            struct.pack_into('<I', b, found+0x1c, flag)
    if dst == '--verify':
        print("\n%d mismatch(es)" % bad); return 1 if bad else 0
    print("\nNOTE: this changed header bytes, so the header checksum @0x00 is now stale.")
    print("      Run mef_repack.py on the output to fix it.")
    open(dst, 'wb').write(b)
    print("wrote %s" % dst)
    return 0

sys.exit(main())
