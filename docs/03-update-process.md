# The update process

Source notes: [notes/LoadingApp-VersionGate.txt](notes/LoadingApp-VersionGate.txt),
[notes/SD-Backup-Reality-Check.txt](notes/SD-Backup-Reality-Check.txt),
`LoadingApp-Syscon-Download-Decomp.txt` (raw decompile, kept offline: not published, see LEGAL.md)

Delivery is a **USB stick** carrying `SwUpdate.mef`. `LoadingApp.exe` runs pre-OS from NOR.

## State machine

`NDiscLoading::disc_func`, dispatcher at VA `0x1bb40`:

```
0 disc_init_dev → 1 disc_select_info → 2 disc_find_file → 3 disc_data_check
  → 4 disc_write_image → 5 disc_end          (6 disc_error_end on failure)
```

Writes are verified after the fact: `WriteNorFlash`→`WriteNorFlashCheck`,
`WriteSdCard`→`WriteSdCheck`, each re-reading and comparing the one's-complement sum.
`NDataUpdateLoadingApp` has a `Failsafe()` path and an A/B `active_loadinginfo` scheme —
the riskiest step, the updater replacing itself, is the one with built-in redundancy.

## The updater has no version gate — verified

This is the **updater** only. The prompt that comes before it (`Diag.exe`, running OS)
does refuse a same-version or older package — see
[14-update-detection.md](14-update-detection.md) — so every package you install needs a
strictly higher `VER`.

The compatibility check is `NDiscLoading::AnalyzeAbilityCheck()` (`0x18960`–`0x18db0`).
Its entire decision is **five `cmp/eq`** at `0x18b2a`/`0x18b30`/`0x18b3e`/`0x18b44`/`0x18b4e`.

An opcode census over that function and `up_Check_MefFile`:

```
AnalyzeAbilityCheck  cmp/eq x10, cmp/ge x6, NO cmp/hi, NO cmp/gt
up_Check_MefFile     cmp/eq x3,              NO cmp/hi, NO cmp/gt
```

All six `cmp/ge` are loop bounds (each pairs with an increment). **Nothing can express
"older than installed."** The updater also has no installed version to compare against —
`ReadLoadingAppInfo` / `up_Check_SrvToBoot` carry only addresses, sizes, checksums and
flags. And no string in the binary mentions a version mismatch.

Equality-only means a **same-version reflash is the best case, not the worst**.

## Sections can be omitted — verified

Entries are located by **substring search** on the ASCII block (`FUN_176dc` →
`COREDLL #1072`). Every one of the nine section keys uses the identical idiom:

```
mov  #N,r7
jsr  FUN_176dc
tst  r0,r0
bf   <found>              ; non-zero = found
<8x mov.l #0 → ZERO that entry's 0x20-byte record>
<found>:
```

`FUN_176dc` returns 0 on not-found (epilogue `0x18310`). **A missing key is not an error** —
the record is zeroed and parsing continues. Verified at NAVI `0x1a712`, SYS `0x1a76c`,
LDA `0x1a78c`, DATA `0x1a97a`.

Only **`HW=`** is hard-required (`0x1a4ba`, miss → `bra 0x1a6a8`).

**The stock package already proves this**: of the nine supported kinds it omits `FONT_INF`,
`TLP_INF`, `MODELA_INF` and `MODELD_INF`, and flashes fine. `AnalyzeAbilityCheck` itself
asks for `MODELA_INF` (key 13) and takes its not-found path into the normal tail.

`disc_end` (`0x1bb9a`) does **no section census** — it calls two draw/monitor functions and
returns 1. `LoadingAppInfo` is managed inside each section's own `RunUpdate`.

## Why you would drop sections

Dropping `SYS_INF` removes the V850 serial download; dropping `LDA_INF` stops the updater
replacing itself. Those are the two operations that are hardest to recover from. What
remains writes to the SD, while the updater that performs any recovery stays untouched in
NOR — a different physical device from everything being modified.

```
tools/mef/mef_drop_sections.py in.mef out.mef SYS_INF LDA_INF
```

It blanks the ASCII line with same-length spaces (CRLF preserved), zeroes the matching
binary record, refuses to drop `NAVI_INF`, and aborts if the file size would change.

## Still open

- Whether `disc_write_image` skips a section whose content already matches. No
  skip-if-unchanged logic was found, but it was not exhaustively decompiled. **Assume every
  listed section is rewritten.**
- `loading_kflg` / `loading_kflg_update` are not fully traced.
