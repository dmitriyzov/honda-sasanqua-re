# Hardware

Source notes: [notes/StockRadio-Hardware-IDs.txt](notes/StockRadio-Hardware-IDs.txt),
[notes/DUET-Bridge-Option.txt](notes/DUET-Bridge-Option.txt)

## The head unit

| Part | Detail |
|---|---|
| Main CPU | Renesas R-Car, **SH4 little-endian**, Windows CE |
| Sub-CPU ("Syscon") | **NEC/Renesas V850**, CA850 compiler (`callt`-based prologues) |
| NOR flash | ~8 MiB — `LoadingApp.exe` + SD boot metadata |
| Internal SD | CMD42 password-locked — the WinCE OS image and data |
| Update input | USB stick, file `SwUpdate.mef` |

The ~8 MiB NOR figure comes from a 2014 Civic unit described as "very similar". It is
indicative, not proven for this unit — but the **arithmetic** is what matters: NAVI is
74.8 MiB, so it cannot live in NOR at any plausible NOR size. That places the OS image
(and `HMIManager.exe`) on the SD, and the 2.3 MiB LDA/updater in NOR.

## Audio unit connector G (24P) — camera pins

| Pin | Direction | Meaning |
|---|---|---|
| `BACK_LT` | in, 12 V | Reverse-gear detect |
| `CAMERA_VCC` | out, 8 V | **Camera power supply** |
| `RC_GND` | — | Ground for camera supply |
| `CAMERA_V` | in | Composite video |
| `CAMERA_GND` | — | Ground for video |
| `CAMERA_BIT0` | out, 0–7 V | **Mode select** — normal / wide / top-down |
| `CAMERA_BIT1` | out, 0–7 V | Mode select |
| `CAMERA_ADPT` | in | Connection detect; camera pulls low when ready |

**`BIT0`/`BIT1` carrying 7 V does not mean the camera is powered** — it means the unit is
telling the camera which view to use. Power is `CAMERA_VCC`. Conflating these two produced
a confidently wrong conclusion that had to be retracted; see
[10-gotchas.md](10-gotchas.md).

`CAMERA_VCC` is **not** hardwired to `BACK_LT` — different voltages (8 V vs 12 V) — and the
rear camera can be triggered from the diagnostic menu with no 12 V on `BACK_LT`, so reverse
is not a hard requirement for the camera path.

## Related units

- The 2015–16 iMID has **no usable video input** (bench-tested: pins exist but unlabelled,
  video in produces nothing). Almost certainly a depopulated board variant, not a disabled
  feature — it cannot be enabled in firmware.
- The head unit has **zero DUET support** (verified: no DUET strings in any WinCE binary or
  the V850 image).
- Stock screenless radio 39100-T0A: see the notes; `V850ES/SJ3` is the DUET dump target.
