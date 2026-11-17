#!/usr/bin/env python3
# Recompute SwUpdate.mef integrity values after editing section bytes.
# Every checksum in the package is: cksum = (~(sum of bytes)) & 0xFFFFFFFF  (one's-complement byte sum).
# Checks fixed: (1) header checksum @0x00 = ~sum(bytes 0x04..0x0FFF);
#               (2) each "NAME_INF=off,size,CKSUM,flag,addr" section checksum = ~sum(section bytes);
#               (3) file-size field @0x14 = total size.
# Usage:
#   python3 -I mef_repack.py in.mef out.mef          # recompute all checks, write out.mef
#   python3 -I mef_repack.py in.mef --verify         # just report which values are wrong
# Patch the bytes yourself first (e.g. the SYS display patch at 0x4AFD51C: 38 FF -> A3 FE), then run.
# NOTE: this satisfies the HU updater only. It does NOT address any check the sub-CPU bootloader
# may do when it receives SYS_INF over serial. Back up the internal SD card and have a recovery
# path before flashing. Your own device; verify everything.
import sys, re, struct

def ocsum(buf):            # one's-complement 32-bit byte sum
    return (~sum(buf)) & 0xFFFFFFFF

def main():
    if len(sys.argv) < 3:
        print(__doc__); return 1
    src = sys.argv[1]; dst = sys.argv[2]
    b = bytearray(open(src, 'rb').read())
    hdr = b[:0x1000].decode('latin1')
    report = []

    # (3) file size
    size_field = struct.unpack_from('<I', b, 0x14)[0]
    report.append(('filesize@0x14', size_field, len(b)))
    if dst != '--verify':
        struct.pack_into('<I', b, 0x14, len(b) & 0xFFFFFFFF)

    # (2) per-section checksums — rewrite the ASCII-hex value in each NAME_INF line.
    # A flag==2 section (the sub-CPU / Syscon image) ALSO carries an internal self-checksum the
    # sub-CPU bootloader verifies: a 0x200-byte image header where [0:4]=payload size and
    # [4:8]=~sum(payload at 0x200..0x200+payload_size). Fix that FIRST so the outer section
    # checksum is taken over the corrected bytes.
    def fix_section(m):
        name, off, size, ck, flag, addr = m.groups()
        off_i, size_i, flag_i = int(off, 16), int(size, 16), int(flag, 16)
        if flag_i == 2:
            psize = struct.unpack_from('<I', b, off_i)[0]           # payload size @ image+0
            pay_actual = ocsum(b[off_i + 0x200: off_i + 0x200 + psize])
            pay_stored = struct.unpack_from('<I', b, off_i + 4)[0]   # internal cksum @ image+4
            report.append((name + '/internal', pay_stored, pay_actual))
            if dst != '--verify':
                struct.pack_into('<I', b, off_i + 4, pay_actual)
        actual = ocsum(b[off_i:off_i + size_i])
        report.append((name, int(ck, 16), actual))
        newck = '0x%08x' % actual        # keep width/format identical
        return f'{name}=0x{off},0x{size},{newck},0x{flag},0x{addr}'
    pat = re.compile(r'([A-Z0-9_]+_INF)=0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+)')
    new_hdr = pat.sub(fix_section, hdr)
    if dst != '--verify':
        nb = new_hdr.encode('latin1')
        if len(nb) != len(hdr.encode('latin1')):
            print('ERROR: header length changed; aborting'); return 2
        b[:0x1000] = nb

    # (1) header checksum @0x00 = ~sum(0x04..0x0FFF)  (recompute AFTER section/size edits)
    old_hdr_ck = struct.unpack_from('<I', b, 0)[0]
    new_hdr_ck = ocsum(b[0x04:0x1000])
    report.append(('header@0x00', old_hdr_ck, new_hdr_ck))
    if dst != '--verify':
        struct.pack_into('<I', b, 0, new_hdr_ck)

    print('%-14s %-12s %-12s %s' % ('field', 'stored', 'computed', 'status'))
    for name, stored, actual in report:
        st = 'ok' if stored == actual else 'MISMATCH -> fixed' if dst != '--verify' else 'MISMATCH'
        print('%-14s 0x%08x   0x%08x   %s' % (name, stored, actual, st))
    if dst != '--verify':
        open(dst, 'wb').write(b)
        print('\nwrote', dst)
    return 0

if __name__ == '__main__':
    raise SystemExit(main())
