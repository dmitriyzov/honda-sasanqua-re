# Tools

All of these take file paths as arguments and **never modify a file in place**. Run them
with `python3 -I` so the firmware directory cannot inject a module.

## `mef/` — package surgery

| Tool | Does |
|---|---|
| `mef_repack.py in.mef out.mef` | Recompute header + per-section checksums and the size field. `--verify` to report only |
| `mef_drop_sections.py in.mef out.mef SYS_INF LDA_INF` | Remove TOC entries without moving any bytes. `--list` to show the TOC |
| `mef_sync_bintoc.py in.mef out.mef` | Make the binary TOC agree with the ASCII one. `--verify` to report only |
| `cksum_id.py`, `ck2.py` | The search harness that originally identified the checksum algorithm. Kept for re-deriving it on another build |
| `extract_iarc.py SwUpdate.mef outdir` | Extract the 7,172 UI images (GIF/PNG) from `windows\image.iarc` in DATA_INF #1, plus `index.tsv`. Offsets are for the VER 014E CarPlay MEF; see [docs/notes/HMI-Themes-and-Home-Icons.txt](../docs/notes/HMI-Themes-and-Home-Icons.txt). The output is firmware content: keep it outside the repo |

**Order matters: `mef_repack` → `mef_sync_bintoc` → `mef_repack`.** Repack fixes the ASCII
checksum, sync carries it into the binary record, the second repack fixes the header
checksum that sync invalidated. Syncing first silently copies the stale value.

## `sh4/` — SH4 / PE analysis

| Tool | Does |
|---|---|
| `sh4dis_cap.py <pe> <startVA> <len>` | Capstone SH4 disassembler with literal-pool and IAT annotation |
| `pe.py` | Minimal PE reader: sections, VA↔offset, `u32`, `cstr`. Imported by the others |
| `rtti_map.py` | MSVC RTTI → vtables, methods, bases |
| `msvc_vtables.py` | Recovers vtable-only classes Ghidra misses |
| `sh4_funcstart.py`, `sh4_starts_range.py` | Function-start heuristics |
| `exports.py`, `strs.py` | Export tables; string extraction |
| `poolchain.py <pe> <decompile.c>` | Follows every `_LAB_`/`_DAT_`/`PTR_` token of a decompile through up to 3 pointers and prints what it ends at |
| `poolusers.py <pe> <hexPoolVA>...` | The instructions that load a literal-pool word (to find the code behind a pool reference) |
| `poolres.py <pe> <hexVA>...` | Names SH4 literal-pool words (the `_LAB_`/`_DAT_` globals in decompiles): import, UTF-16 or ASCII string |

`sh4dis_cap.py` needs capstone ≥ 5 (for `CS_ARCH_SH`), vendored next to the tools:

```bash
python3 -m pip install --target tools/pylibs capstone
```

## `micon/` — sub-CPU messaging

| Tool | Does |
|---|---|
| `micon_msg_ids.py <MiconMsgLib.dll> <rtti.json> [substring]` | `MiconMsg` class → 2-byte wire ID, by decoding each ctor. `<rtti.json>` comes from `rtti_map.py`. Default filter `Camera` |
| `micon_ord_class.py <MiconMsgLib.dll> <rtti.json> <ord>...` | Export ordinal → message class (ctor by the vtable it loads, or vtable slot). Shared getters print `-` |
| `rnparts.py`, `routes.py` | Resona parts and routing tables |

## A note on `-I`

The firmware and extracted trees are untrusted data. Python adds the script's directory and
the current directory to `sys.path`, so a stray `json.py` sitting next to a dump would be
imported by `import json`. `-I` turns that off. Keep tools and firmware in separate
directories — as this layout does — and pass paths as arguments.
