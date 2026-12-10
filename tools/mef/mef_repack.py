#!/usr/bin/env python3
# Recompute SwUpdate.mef integrity values after editing section bytes, and optionally DROP sections
# from the header so the HU updater skips them (verified: the writer is section-presence-driven, so a
# dropped section is never written -- see docs/notes/LoadingApp-VersionGate.txt).
#
# Every checksum in the package is: cksum = (~(sum of bytes)) & 0xFFFFFFFF  (one's-complement byte sum).
# Checks fixed: (1) header checksum @0x00 = ~sum(bytes 0x04..0x0FFF);
#               (2) each "NAME_INF=off,size,CKSUM,flag,addr" section checksum = ~sum(section bytes);
#               (3) file-size field @0x14 = total size.
#
# The header also carries a BINARY section table at 0x404 (0x20-byte records:
#   {u64 off, u64 size, u32 ck, u32 addr, u32 rsv, u32 flag}); the updater parses the ASCII block, but
#   --drop zeros the matching binary record too (defensive; no .text loads its base).
#
# Usage:
#   python3 -I mef_repack.py in.mef out.mef                      # recompute all checks, write out.mef
#   python3 -I mef_repack.py in.mef out.mef --drop SYS_INF,LDA_INF   # drop sections, then recompute
#   python3 -I mef_repack.py in.mef --verify                     # report which values are wrong
#   python3 -I mef_repack.py in.mef --verify --drop SYS_INF      # report a drop without writing
#
# Patch section bytes yourself first (e.g. the SYS display patch at 0x4AFD51C: 38 FF -> A3 FE), then run.
# Dropped sections keep their payload bytes in place as DEAD SPACE, so file offsets and size do not move.
# RECOMMENDED for the CarPlay->iMID WinCE-only patch: --drop SYS_INF,LDA_INF  (the two brick vectors:
#   SYS = the V850 sub-CPU serial download, LDA = the updater replacing itself). Keep NAVI (your patch).
# Also bump VER/VER_STR in the header (same length) or Diag.exe refuses a same-version package.
#
# NOTE: this satisfies the HU updater only. It does NOT address any check the sub-CPU bootloader may do
# (moot if you drop SYS_INF). Back up the internal SD card and have a recovery path before flashing.
# On the first real attempt read SER_MSG.LOG to confirm acceptance. Your own device; verify everything.
import sys, re, struct

HDR_LEN   = 0x1000
TBL_OFF   = 0x404     # binary section table start
TBL_STRIDE = 0x20     # one record per section
LINE = re.compile(
    r'([A-Z0-9_]+_INF)=0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+),0x([0-9a-fA-F]+)')

WORDSUM_IMAGES = ('NAVI_INF', 'SSI_INF')   # carry an internal ~sum-of-u32 image checksum

def ocsum(buf):            # one's-complement 32-bit byte sum
    return (~sum(buf)) & 0xFFFFFFFF

def ocsum32(buf):          # one's-complement sum of little-endian u32 words
    if len(buf) % 4:
        raise ValueError('word-sum payload not a multiple of 4 bytes')
    return (~sum(struct.unpack('<%dI' % (len(buf) // 4), buf))) & 0xFFFFFFFF

def find_table_record(b, sec_off):
    # Scan the 0x20-byte binary records for the one whose u64 offset == sec_off. Returns file offset or None.
    i = 0
    while TBL_OFF + (i + 1) * TBL_STRIDE <= 0x700:
        rec = TBL_OFF + i * TBL_STRIDE
        if struct.unpack_from('<Q', b, rec)[0] == sec_off:
            return rec
        i += 1
    return None

def main():
    args = sys.argv[1:]
    drops = []
    if '--drop' in args:
        di = args.index('--drop')
        if di + 1 >= len(args):
            print('ERROR: --drop needs a comma-separated list, e.g. --drop SYS_INF,LDA_INF'); return 2
        drops = [x.strip() for x in args[di + 1].split(',') if x.strip()]
        del args[di:di + 2]
    if len(args) < 2:
        print(__doc__); return 1
    src, dst = args[0], args[1]
    verify = (dst == '--verify')
    b = bytearray(open(src, 'rb').read())
    report = []

    # (0) DROP sections: blank the ASCII NAME_INF line (so the updater's key search misses it) and
    #     zero its 0x20-byte binary record. Payload bytes are left untouched (dead space).
    if drops:
        hdr = b[:HDR_LEN].decode('latin1')
        hit = []
        def drop_sub(m):
            if m.group(1) in drops:
                hit.append((m.group(1), int(m.group(2), 16)))
                return ' ' * len(m.group(0))     # equal-length blank keeps header length fixed
            return m.group(0)
        hdr2 = LINE.sub(drop_sub, hdr)
        nb = hdr2.encode('latin1')
        if len(nb) != HDR_LEN:
            print('ERROR: header length changed during drop; aborting'); return 2
        if not verify:
            b[:HDR_LEN] = nb                      # write blanked ASCII FIRST ...
        for name, off in hit:
            rec = find_table_record(b, off)
            report.append(('drop:' + name, off, -1 if rec is None else rec))
            if rec is not None and not verify:
                b[rec:rec + TBL_STRIDE] = b'\x00' * TBL_STRIDE   # ... then zero the binary record
        missing = [d for d in drops if d not in {h[0] for h in hit}]
        if missing:
            print('WARNING: --drop section(s) not found in header:', ','.join(missing))

    # (3) file size (unchanged for in-place edits, but recompute to be safe)
    size_field = struct.unpack_from('<I', b, 0x14)[0]
    report.append(('filesize@0x14', size_field, len(b)))
    if not verify:
        struct.pack_into('<I', b, 0x14, len(b) & 0xFFFFFFFF)

    # (2) per-section checksums — rewrite the ASCII-hex value in each surviving NAME_INF line.
    # Some sections are images with their OWN 0x200-byte header: [0:4] = payload size,
    # [4:8] = a checksum of the payload at 0x200..0x200+size. Fix that FIRST, because it is
    # inside the section and changes the section checksum.
    #   flag 2 (SYS, the V850 image): ~ (sum of BYTES)       - checked by the sub-CPU side
    #   NAVI, SSI (WinCE images):     ~ (sum of u32 LE WORDS) - NOT checked by LoadingApp; most
    #     likely the boot loader's "OS image 32-bit checksum". Verified on the stock package.
    #     A NAVI patch that leaves it stale may not boot. Always keep it right.
    hdr = b[:HDR_LEN].decode('latin1')
    def fix_section(m):
        name, off, size, ck, flag, addr = m.groups()
        off_i, size_i, flag_i = int(off, 16), int(size, 16), int(flag, 16)
        if flag_i == 2 or name in WORDSUM_IMAGES:
            psize = struct.unpack_from('<I', b, off_i)[0]
            payload = b[off_i + 0x200: off_i + 0x200 + psize]
            pay_actual = ocsum(payload) if flag_i == 2 else ocsum32(payload)
            pay_stored = struct.unpack_from('<I', b, off_i + 4)[0]
            report.append((name + '/internal', pay_stored, pay_actual))
            if not verify:
                struct.pack_into('<I', b, off_i + 4, pay_actual)
        actual = ocsum(b[off_i:off_i + size_i])
        report.append((name, int(ck, 16), actual))
        rec_updates.append((off_i, actual))
        return f'{name}=0x{off},0x{size},0x%08x,0x{flag},0x{addr}' % actual
    rec_updates = []
    new_hdr = LINE.sub(fix_section, hdr)
    if not verify:
        nb = new_hdr.encode('latin1')
        if len(nb) != HDR_LEN:
            print('ERROR: header length changed; aborting'); return 2
        b[:HDR_LEN] = nb
        # AFTER the text is written back: keep each binary record's checksum in step with it
        for off_i, actual in rec_updates:
            rec = find_table_record(b, off_i)
            if rec is not None:
                struct.pack_into('<I', b, rec + 16, actual)

    # (1) header checksum @0x00 = ~sum(0x04..0x0FFF)  (recompute AFTER all header edits)
    old_hdr_ck = struct.unpack_from('<I', b, 0)[0]
    new_hdr_ck = ocsum(b[0x04:HDR_LEN])
    report.append(('header@0x00', old_hdr_ck, new_hdr_ck))
    if not verify:
        struct.pack_into('<I', b, 0, new_hdr_ck)

    print('%-18s %-12s %-12s %s' % ('field', 'stored/old', 'computed/rec', 'status'))
    for name, stored, actual in report:
        if name.startswith('drop:'):
            st = 'DROPPED (rec@0x%x)' % actual if actual >= 0 else 'DROPPED (ascii only; no binary record)'
            print('%-18s off=0x%-9x %s' % (name, stored, st))
        else:
            st = 'ok' if stored == actual else ('MISMATCH -> fixed' if not verify else 'MISMATCH')
            print('%-18s 0x%08x   0x%08x   %s' % (name, stored, actual, st))
    if not verify:
        open(dst, 'wb').write(b)
        print('\nwrote', dst)
    return 0

if __name__ == '__main__':
    raise SystemExit(main())
