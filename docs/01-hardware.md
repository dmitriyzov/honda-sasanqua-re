# Hardware

This document covers the 2015–16 CarPlay **head unit**. The stock 39100-T0A radio, the
2012–14 iMID internals, and the DUET bus live in the sibling repo
[honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re).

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
- The head unit has **zero DUET support** (Verified: no DUET strings in any WinCE binary or
  the V850 image). It emits **B_CAN** for the cluster. The 2012–14 iMID the user keeps takes
  now-playing over DUET, so a bridge sits between — that side is the sibling repo's subject.

**The iMID itself, the stock 39100-T0A radio, and the DUET/GA-Net buses** are documented in
[honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re) (iMID = JCI SH7761 /
QNX; stock radio = Panasonic MN103SH40 + V850ES/SJ3; DUET decoded). They are not head-unit
hardware, so they no longer live here.
