# Workbench setup

Read [10-gotchas.md](10-gotchas.md) **before** your first session.

## Unpacking a package

```bash
# sections, by offset/size from the ASCII TOC (see 02-mef-format.md)
python3 -I tools/mef/mef_repack.py SwUpdate.mef --verify   # confirm your copy is intact

# LDA is gzipped and decompresses to NK.bin
python3 -c "import gzip,sys; sys.stdout.buffer.write(gzip.decompress(open('LDA.bin','rb').read()))" > NK.bin
```

The WinCE ROM images (NAVI, and NK.bin from LDA) are unpacked with the `extract-wince-rom`
tooling, yielding `fs/Windows/*.exe|dll`, `Registry/*.hv` and `rom_meta.json`.

## Ghidra import parameters

| Image | Format | Language | Base |
|---|---|---|---|
| `HMIManager.exe`, `Diag.exe`, `LoadingApp.exe`, libraries | PE | SH4 LE (auto) | from PE header |
| Sub-CPU `SYS_INF` image | **Raw Binary** | `V850:LE:32:default` | **file offset + `0x14d00`** |

For the V850 image, Ghidra will report zero cross-references to functions that are clearly
called. Run `MakeFuncBefore.java` over the regions of interest. The decompiler mangles
`callt` prologues into `do { } while(true)`, so read switch tables from the jump table
rather than from decompiled output.

## Capstone-based disassembly (no Ghidra needed)

```bash
python3 -m pip install --target tools/pylibs capstone     # needs capstone >= 5 (CS_ARCH_SH)
python3 -I tools/sh4/sh4dis_cap.py <pefile> <startVA-hex> <len-hex>
```

Annotates every `mov.l/mov.w <addr>,rN` with the loaded value, its section, one extra deref
for `.data`/`.rdata`, and `IAT dll!name-or-#ordinal` for import slots. This is usually
faster than a Ghidra round-trip for reading one function.

## Symbol recovery

```bash
python3 -I tools/sh4/rtti_map.py       # MSVC RTTI -> vtables/methods/bases
python3 -I tools/sh4/msvc_vtables.py   # recovers the vtable-only classes Ghidra misses
python3 -I tools/sh4/rtti_map.py <MiconMsgLib.dll> > micon_rtti.json
python3 -I tools/micon/micon_msg_ids.py <MiconMsgLib.dll> micon_rtti.json [substring]
```

Two things that make symbol recovery unusually productive here:

- `GraphicsLib.dll` imports are **by name**, not ordinal
- **Assert call sites carry the source file path and line number**, which maps whole code
  regions back to their original `.cpp` files

## Regenerating the bulk dumps

Several large extracts are deliberately not committed (see `.gitignore`): RTTI class JSON,
string dumps, caller traces. They are regenerable from the tools above in seconds to
minutes. Prefer regenerating to trusting a stale artifact from a different build.
