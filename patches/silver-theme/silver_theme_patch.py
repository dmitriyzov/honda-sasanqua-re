#!/usr/bin/env python3
"""Turn the PURPLE colour theme into SILVER (data only, no code change).

The HU ships five colour sets but its menu offers four; the fifth (columns "Gray"/
"GrayImagePath", files _05) is only used during Siri / voice control. This copies the Gray
column over the Green column (= the PURPLE menu row, files _04) in the five tables that
HMIManager FUN_0060f5cc switches, and relabels the menu text. See
docs/notes/HMI-Themes-and-Home-Icons.txt for the mechanism and the file format.

  python3 -I silver_theme_patch.py <SwUpdate.mef|initDB.dat> --verify
  python3 -I silver_theme_patch.py <file> --out <patched-copy>

Every edit is same-length and in place. Rows whose silver cell is empty keep purple (one row:
P24_BG_METALIC, a preview thumbnail on the clock-type screen). For a MEF, run mef_repack /
mef_sync_bintoc / mef_repack afterwards (NAVI section).
"""
import argparse
import struct
import sys

HEADER = bytes.fromhex('960002c0a081110030aa1900')      # 150 tables, name pool, string pool
SIZE = 0x373528
GREEN, GRAY = 3, 4
TABLES = {                                              # name: (column prefix check, value type)
    'Parts__ButtonBackgroundColor': ('Green', 'Gray', '0'),
    'Parts__ColorVariationDBAnime': ('GreenImagePath', 'GrayImagePath', '2'),
    'Parts__ButtonImageDBAnime': ('GreenImagePath', 'GrayImagePath', '2'),
    'Parts__CaptionPictureImageDBAnime': ('GreenImagePath', 'GrayImagePath', '2'),
    'IndexColorDB': ('Green', 'Gray', '3'),
}
# (string index, old, new): "Violet" is the English and French label; "Violeta" the Spanish one.
LABELS = [(0x3576, 'Violet', 'Silver'), (0x1adc7, 'Violeta', 'Plata')]


class DB:
    """initDB.dat tables, walked the way EBLib.dll FUN_41320cd4 does."""

    def __init__(self, b):
        self.b = b
        h, self.A, self.W = struct.unpack_from('<3I', b, 0)
        self.t = {}
        o = 0xc
        for _ in range(h & 0xffff):
            n, k, rc = struct.unpack_from('<3I', b, o)
            kind, stride, rows, cols = k >> 16, k & 0xffff, rc >> 16, rc & 0xffff
            nt = (cols + 7) // 8
            types = ''.join('%08x' % self.u32(o + 12 + 4 * i) for i in range(nt))[:cols]
            q = o + 12 + 4 * nt
            if kind & 2:
                q += 4 * ((rows + 1) // 2)
            names = [self.name(x) for x in self.halves(q, cols)]
            q += 4 * ((cols + 1) // 2)
            self.t[self.name(n)] = (q, stride, rows, names, types)
            o = q + stride * rows
        if o != self.A:
            sys.exit(f'table chain ends at {o:#x}, not at the name pool {self.A:#x}')

    def u32(self, o):
        return struct.unpack_from('<I', self.b, o)[0]

    def name(self, i):
        o = self.A + 16 * i
        return self.b[o:self.b.index(b'\0', o)].decode('latin1')

    def text(self, i):
        if i == 0xffffffff:
            return ''
        o = e = self.W + 4 * i
        while self.b[e:e + 2] != b'\0\0':
            e += 2
        return self.b[o:e].decode('utf-16le')

    def halves(self, o, n):
        r = []
        for k in range((n + 1) // 2):
            v = self.u32(o + 4 * k)
            r += [v >> 16, v & 0xffff]
        return r[:n]


def plan(db):
    """[(offset, old u32, new u32)], [rows kept purple], per-table counts"""
    edits, kept, counts = [], [], {}
    for name, (green, gray, typ) in TABLES.items():
        cells, stride, rows, cols, types = db.t[name]
        if cols[GREEN] != green or cols[GRAY] != gray or set(types[:5]) != {typ}:
            sys.exit(f'{name}: unexpected columns {cols} {types}')
        counts[name] = 0
        for r in range(rows):
            o = cells + r * stride
            old, new = db.u32(o + 4 * GREEN), db.u32(o + 4 * GRAY)
            if old == new:
                continue
            if typ == '2' and not db.text(new):
                kept.append((name, r, db.text(old)))
                continue
            edits.append((o + 4 * GREEN, old, new))
            counts[name] += 1
    return edits, kept, counts


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('target')
    ap.add_argument('--out')
    ap.add_argument('--verify', action='store_true')
    a = ap.parse_args()
    f = bytearray(open(a.target, 'rb').read())
    base = f.find(HEADER)
    if base < 0 or f.find(HEADER, base + 1) >= 0:
        sys.exit('initDB.dat not found exactly once - wrong file or build')
    db = DB(bytes(f[base:base + SIZE]))
    edits, kept, counts = plan(db)
    labels = [db.text(i) for i, _, _ in LABELS]
    print(f'{a.target}: initDB.dat @ {base:#x}, {len(db.t)} tables, chain OK')
    print('  cells where purple != silver:', sum(counts.values()), counts)
    print('  rows without a silver value (left alone):', kept)
    print('  labels:', labels)
    state = ('PATCHED' if not edits and labels == [n for _, _, n in LABELS] else
             'stock' if labels == [o for _, o, _ in LABELS] else 'UNEXPECTED')
    print('  state:', state)
    if a.verify or not a.out:
        return 0 if state != 'UNEXPECTED' else 1
    if state != 'stock':
        sys.exit('not a stock initDB.dat; nothing written')
    if a.out == a.target:
        sys.exit('refusing to patch in place')
    for o, _, new in edits:
        struct.pack_into('<I', f, base + o, new)
    for i, old, new in LABELS:
        o, n = base + db.W + 4 * i, 2 * len(old)
        f[o:o + n] = new.encode('utf-16le').ljust(n, b'\0')
    open(a.out, 'wb').write(f)
    print(f'wrote {a.out}: {len(edits)} cells, {len(LABELS)} labels')
    return 0


sys.exit(main())
