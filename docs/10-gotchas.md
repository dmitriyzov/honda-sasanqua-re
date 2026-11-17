# Gotchas

Every entry here cost real time. Read before your first session.

## Firmware structure

**The LDA section is gzipped.** It starts `1f 8b 08 08` with the embedded filename
`NK.bin`, and decompresses to exactly the `NK.bin` that `extract-wince-rom` unpacks.
`LoadingApp.exe` lives inside it, which is why it is *not* in the extracted `MEF_extracted/`
tree — that tree is the NAVI section. A byte patch to anything in LDA needs a **re-gzip**,
not a byte poke. NAVI is stored raw, so NAVI patches are direct.

**The header carries the section list twice.** ASCII text from ~`0x704`, and 0x20-byte
binary records from `0x404`. `LoadingApp` reads the **ASCII** one (substring search per
key). The binary table appears to be packaging-tool output — no `.text` code was found
loading its base — but keep them consistent anyway; it costs nothing. Binary record layout:

```
+0x00 u64 offset | +0x08 u64 size | +0x10 u32 cksum
+0x14 u32 loadaddr | +0x18 u32 reserved | +0x1c u32 flag
```

**`ForceUpdateFlag`, `ModuleCount`, `MaxSize`, `IsMap` are dead text.** They appear in the
header among Shift-JIS Japanese comments, and occur **nowhere** in `LoadingApp.exe` in
either ASCII or UTF-16. They are metadata for Mitsubishi's PC-side packaging tool. Do not
try to flip `ForceUpdateFlag` to influence the unit.

**`"incompatible version"` in `LoadingApp.exe` is zlib's error table.** It sits next to
`"buffer error"`, `"insufficient memory"`, `"need dictionary"`. It has nothing to do with
firmware version checking, and chasing it wastes an hour. There is no version gate at all.

**Tool ordering: `mef_repack` → `mef_sync_bintoc` → `mef_repack`.** Repack fixes the ASCII
checksum; sync carries it into the binary record; the second repack fixes the header
checksum that sync just invalidated. Syncing *first* silently copies the stale value and
everything still "verifies".

## Sub-CPU (V850)

**Image base: VA = file offset + `0x14d00`.** Import as Raw Binary, `V850:LE:32:default`.

**`callt`-based prologues hide function starts.** Ghidra reports **zero** cross-references
to functions that are obviously called — including the GPIO pin-driving function and the
RX routing table's base pointer. This is not a bug in your analysis. `MakeFuncBefore.java`
is the workaround. The decompiler also mangles `callt` prologues into `do { } while(true)`,
so switch tables must be read from the jump table rather than from decompiled output.

**V850 MMIO address = `0x10000 + disp`** for `st.b`/`set1`/`clr1`/`tst1 rX,-0xNNN[r0]`.
The port block is at `0xFFFFF400`: data `+0x400+n`, direction (PM) `+0x420+n`, PFC `+0x440+n`.

## SH4

**`mov.b R0,@(disp,Rn)` is `0x80nd`.** Test `(w & 0xff00) == 0x8000 and (w & 0xf) == 4`.
Testing `(w & 0xf0ff) == 0x8004` silently matches nothing and you get an empty table.

Useful encodings: `mov #imm,Rn` = `0xEnii` · `shll2 Rn` = `0x4n08` · `shll8 Rn` = `0x4n18` ·
`add #imm,Rn` = `0x7nii` · `mov.l @(disp,PC),Rn` = `0xDnii` (target = `((PC+4) & ~3) + ii*4`).
Args in r4–r7, return in r0. Watch delay slots — the instruction *after* a branch executes first.

**`0x3nmC` is `add Rm,Rn`, not `cmp/str`.** `cmp/str` is `0x2nmC`. Mixing these up turns an
opcode census into nonsense.

## Tooling

**Ghidra project lock files survive a killed job.** Delete `*.lock` and `*.lock~` before
reopening, or the project silently refuses.

**`timeout` is not on macOS by default.** Drop it from Ghidra invocations.

**Do not byte-compare a 210 MB file in a Python loop.** It exceeds the tool time limit. Use
`cmp -l`, or compare in chunks.

**Quote your globs in zsh.** `grep --include=*.txt` fails with `no matches found`;
`--include="*.txt"` works.

**An `awk` range pattern runs to EOF** when the end address sorts before the start address —
producing a 64 MB "excerpt". Use `grep -n` to find the line, then `sed -n "$L,$((L+50))p"`.

## Method

**Separate "camera powered" from "camera view-mode selected".** The connector has
`CAMERA_VCC` (8 V supply) *and* `CAMERA_BIT0`/`BIT1` (0–7 V mode select). A message field
that never carries an "off" value may be the mode select, not the power rail. Confirming
which is which needed an independent call site in `Diag.exe` writing only ordinal 9934
with 1/3/15. **This exact conflation produced a confidently wrong conclusion that had to be
retracted.**

**"Mute" in the display state names is audio.** It is the `RN_AudioModeManager`, not video
blanking. Do not read it as "the screen goes dark".
