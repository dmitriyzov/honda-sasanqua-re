# Hardware

This document covers the 2015–16 CarPlay **head unit**. The stock 39100-T0A radio, the
2012–14 iMID internals, and the DUET bus live in the sibling repo
[honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re).

## The head unit

| Part | Detail |
|---|---|
| Main CPU | Renesas **SH-4A** (R8A77780 per Evan Horsley's Civic teardown; not checked on this board), little-endian, Windows CE |
| Wi-Fi / Bluetooth | CSR6031 UniFi Wi-Fi (SDIO) + CSR8311 Bluetooth, from the drivers; module fitted on this board not checked — [notes/Wireless-CarPlay-Feasibility.txt](notes/Wireless-CarPlay-Feasibility.txt) |
| Debug serial | the kernel prints its debug log to SCIF `0xFFE42000` on every boot; where its pin is on the board is OPEN — [notes/Debug-Output-KITL-and-Serial.txt](notes/Debug-Output-KITL-and-Serial.txt) |
| Sub-CPU ("Syscon") | **NEC/Renesas V850**, CA850 compiler (`callt`-based prologues) |
| NOR flash | ~8 MiB — `LoadingApp.exe` + SD boot metadata |
| Internal SD | CMD42 password-locked — the WinCE OS image and data |
| Update input | USB stick, file `SwUpdate.mef` |

The ~8 MiB NOR figure comes from a 2014 Civic unit described as "very similar". It is
indicative, not proven for this unit — but the **arithmetic** is what matters: NAVI is
74.8 MiB, so it cannot live in NOR at any plausible NOR size. That places the OS image
(and `HMIManager.exe`) on the SD, and the 2.3 MiB LDA/updater in NOR.

## Bench power-up: the pins that matter

From the 2015 CR-V service manual ("Audio Unit Connector for Inputs and Outputs"); cavity
numbers are as seen from the wire side of the harness plug. Running the unit on a desk needs
only connector A; the rest are for testing specific features.

| Pin | Name | Bench use |
|---|---|---|
| `A1` | GND (BLK) | supply ground |
| `A3` | +B BACK UP (RED) | constant 12 V (keeps memory, incl. the anti-theft unlock) |
| `A24` | ACC (PUR) | switched 12 V = "key on"; put it on a switch |
| `G7` | BACK LT | 12 V on a second switch = "in reverse" (camera tests) |
| `G15` / `G3` | CAMERA V / CAMERA GND | composite video in from any camera |
| `G16` / `G4` | CAMERA VCC / RC GND | the unit's camera supply (8 V class, see below) |
| `G19` | CAMERA ADPT | camera presence; the camera pulls it low |
| `C3` / `C13` | B-CAN_L / B-CAN_H | only if the unit needs car CAN traffic (replay with the CAN rig, terminated) |
| `F1`–`F4` | USB1 GND / VBUS / D+ / D- | USB port A, for SwUpdate.mef and the SER_MSG.LOG export |

Not yet MEASURED on a bench: the supply current at boot, whether the unit stays up with no
B-CAN traffic, and whether `CAMERA ADPT` must be pulled low for a non-Honda camera.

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
telling the camera which view to use. Power is `CAMERA_VCC`. Conflating the two is an easy
mistake; see [10-gotchas.md](10-gotchas.md).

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
  the V850 image). It sends the clock to the cluster on **B_CAN** and track text on **GA-Net**. The 2012–14 iMID the user keeps takes
  now-playing over DUET, so a bridge sits between — that side is the sibling repo's subject.

**The iMID itself, the stock 39100-T0A radio, and the DUET/GA-Net buses** are documented in
[honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re) (iMID = JCI SH7761 /
QNX; stock radio = Panasonic MN103SH40 + V850ES/SJ3; DUET decoded). They are not head-unit
hardware, so they no longer live here.
