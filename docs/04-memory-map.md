# Memory map

Every address identified so far, with **how it was found**, so it can be re-derived on a
different build rather than trusted blindly. Verify before use: these are for
`HW=Sasanqua_iUS`, `VER=014E`, `VER_STR=1.E201.58`.

## Images and bases

| Image | Where it lives | Load / base | Notes |
|---|---|---|---|
| `HMIManager.exe` | NAVI section → internal SD | PE, SH4 LE | 12,972,032 B. Display/camera HMI |
| `LoadingApp.exe` | LDA section (**gzipped**) → NOR | PE base `0x10000` | 933,888 B. The updater |
| `Diag.exe` | NAVI section | PE, SH4 LE | 2,408,448 B |
| Sub-CPU image | SYS section → V850 over serial | **VA = file offset + `0x14d00`** | Raw Binary, `V850:LE:32:default` |

`LoadingApp.exe` sections: `.text` `0x11000`+`0x16000` · `.rdata` `0x27000`+`0xc9000` ·
`.data` `0xf0000` · `.pdata` `0xf2000` · `.cerom` `0xf3000`.

## MEF package (file offsets)

| Offset | Field |
|---|---|
| `0x0000` | header checksum = `~sum(0x04..0x0FFF)` |
| `0x0004` | magic `HdNaApUpv` |
| `0x0014` | total file size |
| `0x0404` | binary TOC, stride `0x20` (layout in [10-gotchas.md](10-gotchas.md)) |
| `0x05a0` | Shift-JIS packaging-tool commentary (not read by the unit) |
| `0x0704` | `[MODULE_0]` + the ASCII TOC — **this is what the unit reads** |
| `0x323ac18` | `RearDeleyHONDA::onEntry` anchor inside NAVI |

## LoadingApp.exe — the updater

| VA | What | How found |
|---|---|---|
| `0x176dc` | Header key parser `(buf, buf2, end, key_index, …)` | Literal-pool refs to the key strings at `0x1794c`–`0x17988` |
| `0x17730` | `braf` jump table 1 → selects key string | Table at `0x2e3c0`, base `0x1773c` |
| `0x1780c` | `braf` jump table 2 → per-key value parse | Table at `0x2e3e0`, base `0x17810`, index = key−1 |
| `0x182f4` | Parser success epilogue (returns `r12`, non-zero) | — |
| `0x18310` | Parser **failure** epilogue (`mov #0,r2`; returns 0) | — |
| `0x18960`–`0x18db0` | `AnalyzeAbilityCheck` | String xref `0x2e628` ← `0x18db0` |
| `0x18b2a`–`0x18b4e` | The gate: five `cmp/eq`. **No ordering compare anywhere** | Opcode census |
| `0x18dc0`–`0x18f60` | `up_Check_MefFile` | String xref `0x2eb30` ← `0x18f50` |
| `0x1a400`–`0x1a9e0` | Section-entry parse loop | Calls `0x176dc` with key 7,8,9,10,11,12,14,15,13 |
| `0x1a4ba` | `HW=` miss → `bra 0x1a6a8`. **The only hard-required key** | — |
| `0x1a706`/`0x1a748`/`0x1a78c`/`0x1a946` | NAVI/SYS/LDA/DATA calls; each zeroes its record on miss | — |
| `0x19054` | `disc_data_check` | Dispatcher `0x1bb50` |
| `0x19478` | `disc_write_image` | Dispatcher `0x1bb80` |
| `0x19554`–`0x19584` | Write loop: `entry = base + (i+16)*0x20`, index `-1` ends it | — |
| `0x1bb9a` | `disc_end` — inline, **no section census** | Dispatcher |
| `0x19d64` | `disc_error_end` | Dispatcher `0x1bbe4` |
| `0x12ac0`–`0x12b3c` | `NDataUpdateNaviApp::RunUpdate` tail (Clear/WriteLoadingAppInfo) | String xrefs `0x29020`/`0x29108` |
| `0x127a0` | `NaviApp::CheckParamWriteDevice` — accepts flag 0/1, rejects 2 | String xref `0x28f00` |

Key index → name: 0 `[MODULE_` · 1 `HW=` · 2 `VER=` · 3 `VER_STR=` · 4 `MAP=` · 5 `DST=` ·
6 `MODEL=` · 7 `NAVI_INF=` · 8 `SYS_INF=` · 9 `LDA_INF=` · 10 `SSI_INF=` · 11 `FONT_INF=` ·
12 `TLP_INF=` · 13 `MODELA_INF=` · 14 `MODELD_INF=` · 15 `DATA_INF=`

## HMIManager.exe — camera / display

| VA | What |
|---|---|
| `0x178a18` | `UIDisplay_SwitchStateRearDeleyHONDA::onEntry` (vtable slot 1) |
| `0x178a40` | `mov #75,r5` — **the exit-delay literal** |
| `0x178a48` | `shll2 r5` → 75×4 = 300 ms |
| `0x178b48` | slot 27, timer expiry (`id == 6`) |
| `0x178978` | slot 31, exit guard: timer stopped **and** `this->+0x10 == 9` |
| `0x178940` | slot 30, the exit: `ctx->vt10(prev,1)`; `changeState(14, force=1)` |
| `0x178ae8` | slot 20, AMM mode-ack handler |
| `0x11014` | bare `rts` — **`RearDeley`'s `onExit`**, i.e. nothing cancels the timer |
| `0x7397ac` | `.rdata` vtable slot 2 holding `0x11014` — the patch point for the fix |
| `0x177294` | `UIDisplay_StateTimer::onTimeout` — dispatches without a current-state check |
| `0x1772a8` | timer stop helper |
| `0x17c64c` | `UIDisplay_Switch::vt16` — the same-state early-out that `force=1` bypasses |
| `0x15682c` | `UICamera_Utility::vt11` — builds `CameraPowerViewModeCtrlInfo` (ord 614) |
| `0x17efac` / `0x170fe8` | `UICamera_Detector::vt14`, base / HONDA override |
| `0x157a28` | `UICamera_Utility::vt47` — HONDA gate, `AppSettingLib #126 == 1` |
| `0x180c50` | `UICamera_ShiftPosition` — reverse state change, **no debounce** |
| `0x179d68`/`0x179e84`/`0x179fcc` | PDC vt17/vt16/vt18 → `NVideoSurface` Show/Show(x,y,w,h)/Hide |

`Diag.exe` `0x000dc3f4` — independent `ord 614` call site writing **only** ordinal 9934 with
1/3/15. This is what proves 9934 is the `CAMERA_BIT0/BIT1` view-mode select and not the power rail.

## Sub-CPU (V850)

| VA | What |
|---|---|
| `0x18880`–`0x18AB4` | RX routing table, 141 records `{id_hi, id_lo, index, group}`; group `0x11` = camera |
| `0x18400`–`0x18880` | TX table `{internal_id, hi, lo, 0, builder32}`; int `0x47`→`0x5301`, `0x48`→`0x3127` |
| `0x5ecf0` | base pointer word for the RX table |
| `0x05de78` / `0x05ddf4` | generic serializers |
| `FUN_ram_00088ca6` | `setPin(logical_id, value)`; 94 port writes; 0=low 1=high 2=release 4=toggle |
| `FUN_000d284c` | post helper `(task, group, msg_id, buf, …, len)` |

**Zero xrefs are reported** to `FUN_ram_00088ca6` and to `0x5ecf0` — see the `callt` note in
[10-gotchas.md](10-gotchas.md).
