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

- The 2015–16 iMID (e.g. `78260-TR7-A150`) **probably** has no usable video input — but this
  is **Inferred, not verified.** The 32P connector *does* carry the camera pins; the one bench
  test fed video in without first triggering the iMID's video-input mode, so it was
  inconclusive. The likeliest explanation is a **unit-level depopulation** of the video decoder
  (connector present, decoder not fitted), not a firmware-disabled feature. Either way the user
  keeps the 2012–14 iMID, whose video input works and hosts the front camera.
- **iMID internals (Reported for 9th-gen Accord; Inferred for CR-V):** the iMID is a **Johnson
  Controls** unit — a Renesas **SH7761 (SH-4, 400 MHz)** on **QNX**, ETFS filesystem, Adobe
  Flash + XML GUI (not WinCE, not a tiny MCU). Its firmware is obtainable via the Honda **HFL
  updater** (local cache `C:\JohnsonControlsIncBRT\UpdatePackages`). Details and caveats:
  [12-duet-imid-bridge.md](12-duet-imid-bridge.md), [notes/iMID-JCI-QNX-Findings.txt](notes/iMID-JCI-QNX-Findings.txt).
- The head unit has **zero DUET support** (Verified: no DUET strings in any WinCE binary or the
  V850 image). It emits B_CAN for the cluster. See [12-duet-imid-bridge.md](12-duet-imid-bridge.md).
- Stock screenless radio 39100-T0A: Panasonic `MN103SH40` host + **NEC/Renesas `V850ES/SJ3`**
  sub-micon (the DUET/GA-Net controller, 1 MB flash) — the DUET dump target. See
  [notes/StockRadio-Hardware-IDs.txt](notes/StockRadio-Hardware-IDs.txt).

## Buses to the old (2012–14) iMID — DUET vs GA-Net

Two **separate** buses on the iMID 32P connector (Verified from the SM pinout), easy to
conflate:

| Bus | Pins | What it is |
|---|---|---|
| **DUET** | `DUET_RX`/`DUET_TX` + `DUET_CONT` | 3-wire single-ended audio-unit↔iMID link; the **now-playing** carrier. Not a firmware protocol name (zero strings). |
| **GA-Net** | `GA_BUS+` / `GA_BUS−` (differential) | Honda IEBus, the inter-unit **command** bus (`MiconMsg_GaNet*`). |

`DUET_CONT` is a wake/enable (tie to ACC to enable). Full pinout and the bridge plan:
[12-duet-imid-bridge.md](12-duet-imid-bridge.md), [../reference/duet-pinout.csv](../reference/duet-pinout.csv).
