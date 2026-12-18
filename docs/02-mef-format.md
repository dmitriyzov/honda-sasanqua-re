# The `SwUpdate.mef` package format — solved

Source notes: [notes/MEF-Section-Checksum-Notes.txt](notes/MEF-Section-Checksum-Notes.txt),
`LoadingApp-CheckSum-Decomp.txt` (raw decompile, kept offline: not published, see LEGAL.md)

## Shape

A 4 KiB header followed by payload. The header holds the section list **twice** — once as
ASCII text, once as binary records. The unit reads the ASCII copy.

```
0x0000  header checksum (u32 LE)
0x0004  magic "HdNaApUpv"
0x0014  total file size (u32 LE)
0x0404  binary TOC, 0x20-byte records
0x05a0  Shift-JIS packaging-tool commentary — NOT read by the unit
0x0704  [MODULE_0] + ASCII TOC + HW=/VER=/VER_STR=/MAP=/DST=/MODEL= + END
0x1000  payload
```

ASCII entry form — `NAME_INF=offset,size,CHECKSUM,flag,loadaddr`, all `0x`-prefixed hex:

```
NAVI_INF=0x0000001000,0x0004ad33bc,0x879bd525,0x1,0x12000000
SYS_INF =0x0004ad4800,0x000016b300,0xfa40d091,0x2,0x0
```

`flag` is the write device: **1** = internal SD / NOR, **2** = V850 sub-CPU over serial,
**0** = seen on the small trailing DATA section.

Binary record at `0x404 + 0x20*n`:
`+0x00` u64 offset · `+0x08` u64 size · `+0x10` u32 cksum · `+0x14` u32 loadaddr ·
`+0x18` u32 reserved · `+0x1c` u32 flag. Slots are fixed per section kind, so unused kinds
appear as runs of zeros.

## The one checksum algorithm

Every integrity value in the package is the same function:

```python
checksum = (~sum(bytes)) & 0xFFFFFFFF      # one's complement of a 32-bit byte sum
```

Confirmed in `LoadingApp.exe` at `FUN_00011ad8` (`WriteNorFlashCheck`), `FUN_00019054`
(`disc_data_check`) and `FUN_00018dc0` (`up_Check_MefFile`), each doing
`uVar = 0; for (n = size; n--;) uVar += *p++; if (~uVar == stored) OK;`

*(This is why an earlier brute-force search missed it — two's complement `-sum` was tested,
not `~sum`. They differ by exactly 1.)*

Four places use it:

1. **Header** `@0x00` = `~sum(0x04..0x0FFF)`
2. **File size** `@0x14` — exact total size, not a checksum but checked
3. **Per-section**, stored as ASCII hex in each `NAME_INF` line
4. **Sub-CPU image internal**, for `flag=2` only: a 0x200-byte image header where
   `[0:4]` = payload size and `[4:8]` = `~sum(payload[0x200 : 0x200+size])`

## Section map in the 2016 CR-V CarPlay build

| Section | Size | Flag → target | Contents |
|---|---|---|---|
| NAVI | 74.8 MiB | 1 → SD | WinCE OS image: `HMIManager.exe`, `Diag.exe`, libraries |
| SYS | 1.4 MiB | 2 → V850 | Sub-CPU firmware |
| LDA | 2.3 MiB | 1 → NOR | **gzipped**; decompresses to `NK.bin` containing `LoadingApp.exe` |
| SSI | 12.9 MiB | 1 → SD | |
| DATA ×2 | 76.0 + 33.2 MiB | 1 → SD | |
| DATA | 0.02 MiB | 0 → NOR | |

**LDA is compressed** (`1f 8b 08 08`, inner name `NK.bin`). A patch there needs re-gzip.
NAVI is stored raw, so NAVI patches are direct byte edits — but NAVI (and SSI) is an image
with its **own** 0x200-byte header: `[0:4]` payload size, `[4:8]` = `~` (sum of 32-bit LE
words over payload `0x200..0x200+size`). The updater never checks it; the boot loader most
likely does. **Any NAVI patch must recompute it** (`mef_repack.py` does; `mef_audit.py`
checks). NAVI is a WinCE ROM image: module headers and `.data` are not stored as in the
extracted files, and each `.text` is stored only to its own stored size, so check patch
sites and code caves against the MEF, not against `MEF_extracted/`.

## Tools

```
tools/mef/mef_repack.py        recompute header, section and image-internal checksums and the size field
tools/mef/mef_audit.py         independent check of every integrity value + byte diff against stock
tools/mef/mef_drop_sections.py remove entries from the TOC without moving any bytes
tools/mef/mef_sync_bintoc.py   make the binary TOC agree with the ASCII one
tools/mef/cksum_id.py, ck2.py  the search harness that originally identified the algorithm
```

Order matters: **repack → sync → repack**. See [10-gotchas.md](10-gotchas.md).
