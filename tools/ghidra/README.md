# Ghidra headless scripts — HU firmware RE (V850 sub-CPU + WinCE SH4)

**No firmware bytes live here** — images, Ghidra projects and decompile dumps stay outside the
repo under `~/Documents/CR-V Radio/firmware/`. What lives here is everything needed to
*recreate* the analysis: scripts, types, curated names, and the rebuild recipe.

## Setup

- Ghidra 12.1.3 (`~/Downloads/ghidra_12.1.3_PUBLIC`) + Temurin JDK 25.
- Projects in `~/Documents/CR-V Radio/firmware/GhidraProjects/`:
  `crv-bcan` (V850 `SYS_INF_subcpu.bin`, raw, `V850:LE:32:default`, VA = file offset + `0x14d00`),
  `crv-wince` (SH4 PEs: AV, Player, CarPlay, NEventWatcher, Communication, LoadingApp,
  MiconMsgLib, CANMsgLib, RNCommLib), `crv-hmi` (SH4 `HMIManager.exe`), `crv-dipo`
  (`DiPOClient.dll`, `DiPOAdapter.dll`: CarPlay audio/session), `crv-video`
  (`DecoderFilterH264.dll`, `DTDVideoRenderer.dll`, `DTD.dll`), `crv-kitl` (`nk.exe`, `kitl.dll`:
  kernel/OAL debug output). The SH4 projects are plain imports with auto-analysis; functions
  Ghidra missed were added with `ForceFunc`.
- Decompile dumps: `~/Documents/CR-V Radio/firmware/analysis/decomp/<project>/`.

## Fastest path: grep the decompile dump, don't run Ghidra

Every function of every program is pre-decompiled into one text file per program
(`DumpDecomp.java`), each function headed by `// ==== name @addr size=n callers(k): ...`:

```sh
D="$HOME/Documents/CR-V Radio/firmware/analysis/decomp"
rg -n "rtos_post\(" "$D/crv-bcan/SYS_INF_subcpu.bin.c"            # who posts messages
rg -n -A40 "^// ==== clock_send_bcan " "$D/crv-bcan/SYS_INF_subcpu.bin.c"   # read one function
```

Re-dump after changing names/types (a few minutes for crv-bcan, longer for HMIManager).

## Rebuild crv-bcan from scratch (fully annotated)

```sh
tools/ghidra/rebuild-crv-bcan.sh [projectDir] [projectName]    # default: firmware/GhidraProjects crv-bcan
```

Import → `DisasmAllV850` → `AddMemRefs` (xRAM 0x03FE4000, CAN 0x03FEC000) → `SetGpTp` (gp=0x03FF810C, tp=0, iRAM block, re-analyse) →
`DefineTableFuncs` ×2 (RTOS dest→handler table + dispatcher cases) → `StateTables` (per-task
state×event action routines) → `FixCA850Glue` ×2 → `ApplyTypes types/v850_subcpu.h` →
`ApplyNames names/crv-bcan.names.csv`. Verified 2026-12-09 on a fresh import.
**`-overwrite` replaces the program — back the project up first.**

## Running scripts headless — two traps

```sh
export JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home
cd tools/ghidra        # (1) MUST run from the script dir: headless resolves a script NAME
                        #     relative to the cwd first; a same-named copy elsewhere would run.
~/Downloads/ghidra_12.1.3_PUBLIC/support/analyzeHeadless \
  "$HOME/Documents/CR-V Radio/firmware/GhidraProjects" crv-bcan -process SYS_INF_subcpu.bin \
  -noanalysis -readOnly -scriptPath "$PWD" -postScript DecompAtList.java 0xeb114
```

(2) **Never run full auto-analysis (`AnalyzeAll`) after `FixCA850Glue`** — Ghidra's tail-call
analyzer re-splits the merged functions and cleared ~2400 epilogue instructions when tried.
Re-run `FixCA850Glue` instead if functions change. Also: `println` output goes to the log;
scripts taking `<outfile>` write there. `timeout` does not exist on macOS.

## Names and types (the knowledge base)

- `types/v850_subcpu.h` — `RtosMsg` (16 B), `GanetDesc` (0x18), `MiconRoute`, `ClockSlot`, `ClockTime`.
- `names/crv-bcan.names.csv` — `kind,address,name,type_or_signature,comment`; kinds
  `fn` (names the function *containing* the address), `sig`, `data`, `lbl`. Add a row whenever
  a function's role is established, with the evidence in `docs/notes`. Signatures use Ghidra
  type names (`ushort`, not `unsigned short`). Applying `rtos_post(RtosMsg*)` propagates the
  struct into all ~170 posters automatically.

## What FixCA850Glue fixes (why decompiles used to be garbage)

CA850 lays a function out as `B: body … callt <epilogue>` then `E=B-2: br S`,
`S: callt <prologue> | prepare ; br B`. `callt 0x00-0x1d` → `prepare {regs},N ; ctret`,
`0x1e-0x3b` → `dispose N,{regs},[lp]`. Ghidra split E/S/B into three functions, lost the frame
(params as `in_stack_…`), and showed `(*(code*)(unaff_CTBP+…))()` everywhere. The fix: inline
prologue glue via call-override refs, RETURN flow override on epilogues, merge E+S+B with an
explicit body (so the thunk heuristic can't re-split), and give data-only entries (callbacks,
table targets) a function first.

## Scripts (selected)

| Script | Args | What it does |
|---|---|---|
| `DumpDecomp` | `outdir [timeout]` | Decompile every function to `<prog>.c` + `<prog>.index.tsv`. |
| `SetGpTp` | `gp tp ramStart ramLen [reanalyze]` | Create iRAM block, set gp/tp register context. |
| `AddMemRefs` | `[name start len volatile]...` | Add memory blocks, then create references with only the constant-propagation analyzer (safe after the glue fix). |
| `DefineTableFuncs` | `table count prefix [nullPtr]` | Create+name functions at every code pointer in a table. |
| `StateTables` | `out` | Find each `task_h*` state×event jump table, define + name its action routines. |
| `FixCA850Glue` | `CTBP [dry]` | The callt/stub fix above (idempotent; run twice). |
| `ApplyTypes` / `ApplyNames` | `header.h` / `names.csv` | Load the knowledge base into a program. |
| `PosterMap` | `out postThunk` | Every RTOS post site with decoded dest/src/code/sub. |
| `CallersDecomp` | `out addr…` | Callers incl. calls **through thunks of** the target (the bug that faked the "RTOS wall"). |
| `CallSiteCtx` | `out target N` | N instructions before every call to target. |
| `ScanWords` | `out val…` | Every 32-bit word / pcode constant equal to a value (hidden fn pointers). |
| `FindAnyToken` / `FindFuncsWithConstants` | `out tok…` | Decompile-text search (slow: prefer the dump + `rg`). |
| `RefsTo`, `ListingState`, `DisasmFresh`, `DumpFnTable`, `MemProbe`, `ThunkInfo` | | Small inspectors. |
| `CtorClass`, `VtWalk`, `MsgGroup`, `SymGroup` | | WinCE MSVC-RTTI by memory scan (MiconMsg ctor → class/group/subid). |
| `DecompAt(List)`, `DisasmRange`, `DisasmBytes`, `AsmSH4` | | Decompile / disassemble / assemble+verify SH4 patch bytes. |
| `ScanStoreDisp`, `GlobalWriters` | | gp-relative xrefs by displacement — **obsolete on crv-bcan** since `SetGpTp`. |
| `CalltSolve`, `FindCalltBase`, `FindCTBP` | | Historical: proved callt is prologue/epilogue glue. |
| `StringRefsDecomp` / `AddrRefsDecomp` | `out str…` / `out addr…` | Decompile every function that references a matching string / address. |
| `CallChainUp` | `out depth addr` | Callers upward, breadth-first, to a given depth. |
| `GrepInsns` | `out regex N` | Every instruction matching a regex, with N instructions of context. |
| `MakeFuncBefore`, `ScanBackDecomp` | | Create a function where Ghidra has none (after the previous function / back to the SH4 prologue). |
| `CreateDecompSafe` | `out addr…` | Create a function at each exact address (e.g. RTTI vtable slots), decompile it, one try/catch per address. Pass addresses as separate arguments (zsh does not word-split `$VAR`). Name the `_LAB_` pool words afterwards with `tools/sh4/poolres.py`. |
| `SetAnalysisOpts` | | Set analysis options before a headless import. |
| `ListExternalSymbols`, `MapExternalReferences`, `TraceExternalCallers`, `TraceExternalRefs`, `SearchFunctionNames` | | Imports/exports and name search. |
| `CreateDecomp`, `DumpPtrs`, `FindValue`, `TraceAddressRefs`, `TraceDispatchTable`, `TraceGlobals`, `TraceRTTIMetadata`, `TraceSelectedStrings`, `TraceSwitch` | | Early one-off helpers, several with addresses hard-coded for the question they answered. Kept for reproducibility; read before reusing. |

## Key findings

See `docs/notes/SubCPU-RTOS-Dispatch-Map.txt` (task/message system, routing table, GA-Net
posters), `CLOCK-to-iMID-path.txt` (B-CAN clock 0x16F97D54), and
`SubCPU-DisplayTask-0x1d-which-wire.txt` (peripheral map; its "RTOS wall" is retracted).
