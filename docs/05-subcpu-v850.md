# The V850 sub-CPU ("Syscon")

Source notes: [notes/SubCPU-Phase3.txt](notes/SubCPU-Phase3.txt),
[notes/Camera-SubCPU-Trace.txt](notes/Camera-SubCPU-Trace.txt),
[notes/LoadingApp-Syscon-Download-Decomp.txt](notes/LoadingApp-Syscon-Download-Decomp.txt)

NEC/Renesas V850, CA850 compiler. Ships as the `SYS_INF` section (flag 2), downloaded over
serial by `NDataUpdateSyscon`.

**Import:** Raw Binary, `V850:LE:32:default`, **VA = file offset + `0x14d00`**.

## Read this first: `callt` hides function starts

Ghidra reports **zero cross-references** to functions that are obviously called — including
`FUN_ram_00088ca6` (the GPIO driver) and the RX table base pointer at `0x5ecf0`. The CA850
`callt` calling convention is why. `MakeFuncBefore.java` is the workaround. The decompiler
also turns `callt` prologues into `do { } while(true)`, so switch tables must be read from
the jump table, not from decompiled output.

This single issue is what currently blocks the `BACK_LT` → `CAMERA_VCC` trace.

## Message routing

**RX routing table** — VA `0x18880`–`0x18AB4`, 141 records `{id_hi, id_lo, index, group}`.
Base pointer word at `0x5ecf0`. Group `0x11` is camera:

| idx | handler | idx | handler |
|---|---|---|---|
| 0x04 | 0x5380 | 0x15 | 0x53c7 |
| 0x05 | 0x53c0 | 0x16 | 0x53c8 |
| 0x06 | 0x5381 | 0x17 | 0x5389 |
| **0x07** | **0x53c1** | 0x18 | 0x538a |
| 0x12 | 0x5383 | 0x19 | 0x53ca |
| 0x13 | 0x53c5 | 0x1b | 0x530b |
| 0x14 | 0x53c6 | 0x22 | 0x6807 |

**TX table** — ~VA `0x18400`–`0x18880`, records `{internal_id, hi, lo, 0, builder32}`:
int `0x47` → wire `0x5301`, int `0x48` → `0x3127`, int `0x49` → `0x5303`.
Builders `0x05de78` / `0x05ddf4` are generic serializers.

Post helper: `FUN_000d284c(task, group, msg_id, buf, …, len)`.

## GPIO

`FUN_ram_00088ca6` = `setPin(logical_id, value)`, 94 port writes.
Values: `0` low · `1` high · `2` release to input · `4` toggle.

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

## Next step for the camera trace

Find the call sites that post internal message `0x47` (→ wire `0x5301`
`CameraPowerViewModeInfo`) — its payload is the sub-CPU's own view of camera power plus
view mode. In parallel, run `MakeFuncBefore.java` over the regions referencing
`FUN_ram_00088ca6` and re-read its switch table to recover pin IDs.
