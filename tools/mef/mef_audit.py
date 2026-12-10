#!/usr/bin/env python3
"""Audit SwUpdate.mef packages before they go on a USB stick.

Independent of mef_repack.py: re-implements every integrity check the updater makes
(LoadingApp up_Check_MefFile / disc_data_check, see docs/notes/MEF-Section-Checksum-Notes.txt)
and, given a stock reference, lists every byte that differs from it, labelled by
header / section, so nothing unintended can ride along.

    python3 -I mef_audit.py STOCK.mef [PATCHED.mef ...]

Checks: header checksum (~sum of 0x04..0x0FFF) @0x00, file-size field @0x14, and for each
NAME_INF line in the header text: ~sum(section bytes) == its CHECKSUM, plus the matching
0x20-byte binary record at 0x404 (same checksum). Image sections also carry an internal
checksum at section+4 over payload [0x200, 0x200+size): SYS = ~byte sum, NAVI/SSI = ~sum of
u32 words (not checked by the updater; most likely by the boot loader - keep it right).
Exit status 1 if any check fails.
"""
import re
import struct
import sys

CHUNK = 1 << 16
INF = re.compile(r'(\w+_INF)=0x([0-9a-f]+),0x([0-9a-f]+),0x([0-9a-f]+),0x([0-9a-f]+),0x([0-9a-f]+)$')


WORDSUM_IMAGES = ('NAVI_INF', 'SSI_INF')


def nsum(b):
    return (~sum(b)) & 0xFFFFFFFF


def nsum32(b):
    return (~sum(struct.unpack('<%dI' % (len(b) // 4), b[:len(b) // 4 * 4]))) & 0xFFFFFFFF


def parse(b):
    secs, kv = [], {}
    for line in b[0x200:0x1000].decode('latin1').split('\r\n'):
        line = line.strip('\x00 ')
        m = INF.match(line)
        if m:
            secs.append((m.group(1),) + tuple(int(m.group(i), 16) for i in range(2, 7)))
        elif '=' in line and not line.startswith('//'):
            k, v = line.split('=', 1)
            kv[k] = v
    return secs, kv


def records(b):
    # 13 fixed 0x20-byte slots at 0x404 (stock: 0 NAVI, 1 SYS, 2 LDA, 3 SSI, 10-12 DATA);
    # the header text starts right after slot 12.
    out = []
    for i in range(13):
        r = b[0x404 + i * 0x20:0x404 + (i + 1) * 0x20]
        if any(r):
            off, size, ck, addr, _rsv, flag = struct.unpack('<QQIIII', r)
            out.append((off, size, ck, addr, flag))
    return out


def audit(path, stock=None):
    b = open(path, 'rb').read()
    ok = True

    def check(label, good):
        nonlocal ok
        ok &= good
        print(f'  {label:<62} {"OK" if good else "BAD"}')

    print(f'== {path}  ({len(b):#x} bytes)')
    hc = struct.unpack_from('<I', b, 0)[0]
    check(f'header checksum {hc:08x}', hc == nsum(b[4:0x1000]))
    fs = struct.unpack_from('<I', b, 0x14)[0]
    check(f'size field {fs:#x}', fs == len(b))
    secs, kv = parse(b)
    recs = {(o, s): (ck, a, f) for o, s, ck, a, f in records(b)}
    for name, off, size, ck, flag, addr in secs:
        check(f'{name:<9} @{off:#x} size {size:#x} flag {flag} ck {ck:08x}', nsum(b[off:off + size]) == ck)
        if flag == 2 or name in WORDSUM_IMAGES:
            psize, ick = struct.unpack_from('<II', b, off)
            pay = b[off + 0x200:off + 0x200 + psize]
            got = nsum(pay) if flag == 2 else nsum32(pay)
            check(f'{name:<9} internal image checksum {ick:08x}', got == ick)
        rec = recs.get((off, size))
        check(f'{name:<9} binary record matches', rec is not None and rec[0] == ck)
    listed = {(o, s) for _, o, s, *_ in secs}
    for (o, s) in recs:
        check(f'binary record @{o:#x} has a header line', (o, s) in listed)
    print('  sections:', ' '.join(n for n, *_ in secs))
    print('  ', {k: kv.get(k) for k in ('HW', 'VER', 'VER_STR', 'BLD_VER', 'MODEL', 'MAP')})
    if any(n == 'SYS_INF' for n, *_ in secs):
        print('  NOTE: SYS_INF present - this package REFLASHES THE V850 SUB-CPU')
    if any(n == 'LDA_INF' for n, *_ in secs):
        print('  NOTE: LDA_INF present - this package rewrites the updater itself')

    if stock:
        s = open(stock, 'rb').read()
        if len(s) != len(b):
            check('same length as stock', False)
        else:
            ssecs, _ = parse(s)

            def where(o):
                if o < 0x1000:
                    return 'header'
                for n, so, sz, *_ in ssecs:
                    if so <= o < so + sz:
                        return n
                return 'outside sections'

            runs = []
            for c in range(0, len(b), CHUNK):
                if b[c:c + CHUNK] != s[c:c + CHUNK]:
                    for j in range(c, min(c + CHUNK, len(b))):
                        if b[j] != s[j]:
                            if runs and j - runs[-1][1] <= 16:
                                runs[-1][1] = j
                            else:
                                runs.append([j, j])
            print(f'  differs from {stock.split("/")[-1]} in {len(runs)} runs:')
            for a, z in runs:
                print(f'    {a:#010x}-{z:#010x} {where(a):<16} '
                      f'{s[a:z + 1][:20].hex()} -> {b[a:z + 1][:20].hex()}')
    print('  RESULT:', 'all checks OK' if ok else 'FAILED')
    return ok


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    stock = sys.argv[1]
    good = audit(stock)
    for p in sys.argv[2:]:
        good &= audit(p, stock)
    sys.exit(0 if good else 1)


if __name__ == '__main__':
    main()
