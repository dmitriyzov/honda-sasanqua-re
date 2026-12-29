# Extract the HMI image archive (windows\image.iarc) from SwUpdate.mef.
# usage: python3 -I extract_iarc.py <SwUpdate.mef> <outdir>
#
# Layout (worked out 2026-12-27 for the 2016 CR-V CarPlay MEF, VER 014E):
#   DATA_INF #1 (MEF offset 0x5b86000) starts with a "UIDF" file list:
#     "UIDF" u32 ? u64 ?  then repeated { u32 size, u16 namelen, UTF-16 name }.
#     The size printed before a name belongs to the PREVIOUS entry (the list is
#     shifted by one), so image.iarc = 0x21dfce0 bytes, beginning at dir end 0x521a.
#   image.iarc (offsets relative to its start):
#     +0x00 u32 count(5753), then u32 offsets: 0x2c hash buckets (10753 x {u32 start,u32 n}),
#     0x15034 entry table, 0x31084 UTF-16 name pool, 0x9ea58 data size word, data at 0x9ea5c.
#     Entry table starts at 0x15038: 16-byte {u32 type, u32 nameoff, u32 dataoff, u32 size},
#     type 1=gif 3=png 2=jpg 0=bmp. Name = pool + 4 + nameoff (UTF-16, NUL-terminated).
#     Data = 0x9ea5c + dataoff. 7172 entries; ~1 png-named file is stored as GIF.
import sys, os, struct

mef, out = sys.argv[1], sys.argv[2]
f = open(mef, 'rb'); f.seek(0x5b86000)
hdr = f.read(0x6000)
assert hdr[:4] == b'UIDF', 'DATA section does not start with UIDF'
f.seek(0x5b86000 + 0x521a)
b = f.read(0x21dfce4)
T, POOL, DATA = 0x15038, 0x31088, 0x9ea5c

def name_at(p):
    e = p
    while b[e:e + 2] != b'\0\0': e += 2
    return b[p:e].decode('utf-16le')

os.makedirs(out, exist_ok=True)
idx = open(os.path.join(out, 'index.tsv'), 'w')
idx.write('name\ttype\tsize\tdata_off\tstored_as\n')
n = 0
for i in range((0x31084 - T) // 16):
    t, no, do, sz = struct.unpack_from('<4I', b, T + 16 * i)
    if POOL + no >= DATA or DATA + do + sz > len(b): continue
    nm = name_at(POOL + no); blob = b[DATA + do:DATA + do + sz]
    ext = ('png' if blob[:4] == b'\x89PNG' else 'gif' if blob[:3] == b'GIF' else
           'jpg' if blob[:2] == b'\xff\xd8' else 'bmp' if blob[:2] == b'BM' else 'bin')
    rel = os.path.splitext(nm.replace('\\', '/'))[0] + '.' + ext
    p = os.path.join(out, 'files', rel); os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, 'wb').write(blob); n += 1
    idx.write(f'{nm}\t{t}\t{sz}\t{do:#x}\t{ext}\n')
print(n, 'files ->', out)
