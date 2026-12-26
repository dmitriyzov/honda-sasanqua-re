# The V850 sub-CPU ("Syscon")

Source notes: [notes/SubCPU-RTOS-Dispatch-Map.txt](notes/SubCPU-RTOS-Dispatch-Map.txt),
[notes/SubCPU-DisplayTask-0x1d-which-wire.txt](notes/SubCPU-DisplayTask-0x1d-which-wire.txt),
[notes/SubCPU-Phase3.txt](notes/SubCPU-Phase3.txt),
[notes/Camera-SubCPU-Trace.txt](notes/Camera-SubCPU-Trace.txt),
`LoadingApp-Syscon-Download-Decomp.txt` (raw decompile, kept offline: not published, see LEGAL.md)

NEC/Renesas V850, CA850 compiler. Ships as the `SYS_INF` section (flag 2), downloaded over
serial by `NDataUpdateSyscon`.

**Import:** Raw Binary, `V850:LE:32:default`, **VA = file offset + `0x14d00`**. Then run
[`tools/ghidra/rebuild-crv-bcan.sh`](../tools/ghidra/rebuild-crv-bcan.sh), which does the
import and every fix below in one go. Every function is also pre-decompiled to
`firmware/analysis/decomp/crv-bcan/SYS_INF_subcpu.bin.c` — search that with `rg` first.

## Registers and the decompiler fixes

`__start` @`0x2aff0` sets **tp = 0, gp = `0x03FF810C`**, sp = `0x03FFEC70`, ep = `0x03FF0000`,
CTBP = `0x2AE10`. A gp-relative global is at `0x03FF810C + disp`.

Out of the box Ghidra decompiles this image badly. Three things fix it:

- **gp/tp register context** (`SetGpTp.java`) — globals become real addresses with xrefs.
- **CA850 `callt` glue** (`FixCA850Glue.java`) — `callt 0x00–0x1d` are prologues
  (`prepare … ; ctret`), `0x1e–0x3b` epilogues (`dispose … [lp]`). A function is laid out
  as body, then `E = body-2: br S`, `S: callt <prologue> ; br body`. Ghidra splits that into
  three functions, loses the parameters and prints `(*(code*)(unaff_CTBP+…))()`. The script
  merges them and models the glue. **Never run full auto-analysis afterwards** — it re-splits
  them.
- **Table-only code** (`DefineTableFuncs.java`, `StateTables.java`) — task handlers and state
  machine actions are reached only through data tables, so Ghidra never finds them.

## RTOS and messages

Tasks exchange 16-byte messages `{dest, src, code, sub, ptr, len, extra}` posted with
`rtos_post` @`0xcced4`. `rtos_dispatch` (`0xcd666`) calls the handler for `dest` from the
73-entry table at `0x223dc`; each handler is a state × event machine. Task roles found so far
(clock, B-CAN service, MiconMsg receive, GADISP display, display transport, radio tuner, …)
are listed in [notes/SubCPU-RTOS-Dispatch-Map.txt](notes/SubCPU-RTOS-Dispatch-Map.txt).
`rtos_post_fields` @`0xd284e` = post(dest, src, code, sub, ptr, len, extra).

## Message routing

**RX table** (messages from the main CPU) — VA `0x18880`–`0x18AB4`, 141 records
`{group, subid, code, dest task}`. The first two bytes are the MiconMsg wire ID (see
[06-micon-protocol.md](06-micon-protocol.md)); the message is posted to `dest task` with
`code`. Task `0x11` handles camera messages:

| wire ID | code | wire ID | code |
|---|---|---|---|
| 0x5380 | 0x04 | 0x53c7 | 0x15 |
| 0x53c0 | 0x05 | 0x53c8 | 0x16 |
| 0x5381 | 0x06 | 0x5389 | 0x17 |
| **0x53c1** | **0x07** | 0x538a | 0x18 |
| 0x5383 | 0x12 | 0x53ca | 0x19 |
| 0x53c5 | 0x13 | 0x530b | 0x1b |
| 0x53c6 | 0x14 | 0x6807 | 0x22 |

Groups not in this table (for example `0x27` USB/artwork, `0x2f` GA-Net) are not routed by
it. Group `0x27` artwork is the head unit *pulling* art from a USB unit, and no head-unit
module uses the `0x2f` GA-Net classes, so neither is needed on this car
([notes/USB-Artwork-to-iMID-MiconMsg.txt](notes/USB-Artwork-to-iMID-MiconMsg.txt)).

**TX table** — ~VA `0x18400`–`0x18880`, records `{internal_id, hi, lo, 0, builder32}`:
int `0x47` → wire `0x5301`, int `0x48` → `0x3127`, int `0x49` → `0x5303`.
Builders `0x05de78` / `0x05ddf4` are generic serializers.

## Serial links

`serial_hal` @`0x8c344` dispatches on channel through the table at `0x1b154`:
ch1 / ch2 / ch3 = clocked serial (CSIB) at `0xFFFFFD90` / `FDA0` / `FDB0`, ch6–9 = UARTA0–3.
ch2 and ch3 are the two device links of task 0x35's module (ch2 the radio-tuner link);
UARTA1 (the DUET-format port) is never used by this build. **GA-Net is not on serial_hal**:
the display link (task 0x1d) drives the V850's on-chip IEBus controller at `0xFFFFF360`.
Frame layout and register use in the which-wire note.

## GPIO

`gpio_set_pin` (`0x88ca6`) = `setPin(logical_id, value)`, 94 port writes.
Values: `0` low · `1` high · `2` release to input · `4` toggle.
With `2` it also **reads**: it returns the port data bit (e.g. pin `0x52` = `0xFFFFF008`
bit 2, direction `0xFFFFF028`). Task `0x29`'s debounced input sampler
(`FUN_000a3948` / `FUN_000a40b8`) reads every switch input this way, e.g. pin `0x52` = reverse
(INFERRED G7 `BACK LT`), `0x6e`/`0x71`/`0x6f` = rear-camera type. See
[notes/Front-Camera-and-Reverse-Trace.txt](notes/Front-Camera-and-Reverse-Trace.txt).

MMIO address = `0x10000 + disp` for `st.b` / `set1` / `clr1` / `tst1 rX,-0xNNN[r0]`.
Port block at `0xFFFFF400`: data `+0x400+n`, direction (PM) `+0x420+n`, PFC `+0x440+n`.

## Flashing it

`NDataUpdateSyscon` sends the image in blocks (SendFileList / Ready / Trans); the sub-CPU
ACKs each block (`'r' 0x06 …`); completion is the fixed command `71 44 44 12 00`.
**No checksum is transmitted** — the sub-CPU validates its own received image, almost
certainly via the internal `~sum` at image `+4`.

Its bootloader is **not** in these files, so a check beyond that internal sum cannot be
ruled out statically. A bad sub-CPU flash is the hardest thing here to recover from. Unless
you are specifically working on the sub-CPU, **drop `SYS_INF` from your package** — see
[03-update-process.md](03-update-process.md).

## Camera power

Task `0x11` owns the rear-camera supply (logical pin `0x72`): on at power-up, off at
power-down or when its 5-minute timer expires; an HU power-0 request (`0x53c1`) only starts
that timer. Nothing reads the reverse input on these paths. Full trace:
[notes/Camera-SubCPU-Trace.txt](notes/Camera-SubCPU-Trace.txt).
