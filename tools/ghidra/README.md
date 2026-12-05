# Ghidra headless scripts — sub-CPU (V850) RE

Analysis scripts used to reverse-engineer the HU sub-CPU image for the GA-Net /
now-playing work. **No firmware bytes live here** — the image stays outside the repo
(`~/Documents/CR-V Radio/firmware/analysis/MEF_sections/SYS_INF_subcpu.bin`).

## Setup

- Image: `SYS_INF_subcpu.bin`, loaded as `V850:LE:32:default`, VA = file offset + `0x14d00`.
- Ghidra 12.1.3 (`~/Downloads/ghidra_12.1.3_PUBLIC`) + Temurin JDK 25.
- Project: `~/Documents/CR-V Radio/firmware/GhidraProjects/crv-bcan`, program `SYS_INF_subcpu.bin`.

## Invoke (headless)

```sh
export JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home
FW="$HOME/Documents/CR-V Radio/firmware"
~/Downloads/ghidra_12.1.3_PUBLIC/support/analyzeHeadless \
  "$FW/GhidraProjects" crv-bcan -process SYS_INF_subcpu.bin -noanalysis \
  -scriptPath "$FW/GhidraScripts" -postScript <Script>.java <outfile> [args]
```

Use `-noanalysis` (auto-analysis is already saved). Put the scripts on the
`-scriptPath` (e.g. copy this dir to `$FW/GhidraScripts`).

## Scripts

| Script | Args | What it does |
|---|---|---|
| `DecompAt` | `out addr...` | Decompile each function (C pseudocode). |
| `DisasmRange` | `out start end` | Raw disassembly of an address range. |
| `Callers` | `out addr...` | All references **to** each address (callers / data refs). |
| `SfrScan` | `out` | Off-image (SFR) references, grouped by block. |
| `SfrByFunc` | `out` | Per-function → SFR-block map (finds peripheral drivers). |
| `ChannelScan` | `out halEntryAddr` | For each call site to a HAL entry, resolve the channel arg (r6) from the preceding immediate; group sites by channel. |
| `CalltSolve` | `out` | Collect every `callt` index used, brute-force CTBP, dump the table. (Proved callt = compiler prolog/epilog glue, not dispatch.) |
| `FindCalltBase` | `out` | Earlier CTBP brute-forcer (superseded by `CalltSolve`). |
| `FindCTBP` | `out` | Scan for an `ldsr …,CTBP` (Ghidra's V850 model doesn't surface it). |
| `Chain` / `Chain2` | `out start [max]` | Forward reachability (calls, and calls+jumps) flagging serial/CAN SFR pages. |
| `FindImm` | `out token...` | Find instructions whose text contains an immediate token. |
| `Probe` | `out addr...` | Memory blocks + decomp + calls/datarefs for an address. |

## Key findings (see `docs/notes/SubCPU-DisplayTask-0x1d-which-wire.txt`)

- `callt` is pure CA850 prologue/epilogue glue (paired save/restore index histogram),
  **not** service dispatch.
- UART HAL `FUN_0008c346(channel, op, _, byte)`: 4 async UARTs (A0 8N1, A1 8E1/8N1,
  A2 8E1-fast, A3 8N1) + 2 CSIB links. **UARTA1 (8E1 / DUET-format) is dead code in
  this build** (`ChannelScan` finds no channel-7 caller).
- Now-playing shaped as 3-byte `{code, data, group}` commands (`FUN_0003a03c`).
- GA-Net (IEBus) is a non-UART path; tracing it to its task is blocked by the RTOS
  dispatch layer — see the note and `docs/notes` GA-Net handoff in the iMID repo.
