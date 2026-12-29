# Honda CR-V CarPlay HU Reverse-Engineering

Reverse-engineering notes for the Mitsubishi/Melco **"Sasanqua"** Honda head unit —
SH4 Windows CE main CPU plus an NEC/Renesas V850 sub-CPU — as shipped in the 2016 CR-V
CarPlay build (`HW=Sasanqua_iUS`, `VER=014E`, `VER_STR=1.E201.58`).

**No firmware images are distributed here.** See [LEGAL.md](LEGAL.md). You bring your own
update package; everything in this repo operates on it without modifying it in place.

---

## Start here

**[docs/00-start-here.md](docs/00-start-here.md)** — an index organised by what you are
trying to do, not by what we happened to look at.

## What is actually settled

| Area | State |
|---|---|
| `SwUpdate.mef` package format | **Solved.** Header, both tables of contents, all four checksums |
| Update process / version gating | **Solved.** Two gates — the `Diag.exe` prompt rejects a same-version package (`AppVersion SameError`), so bump `VER` to deploy (`tools/mef/mef_bump_version.py`); the `LoadingApp.exe` installer has no version check. [docs/14-update-detection.md](docs/14-update-detection.md) |
| Dropping sections from a package | **Verified.** Absent keys are zeroed, not errors |
| Backup-camera exit delay | **Built and audited; not yet flashed.** The 300 ms is a code literal (2-byte patch); the stale-timer fix is one 4-byte change. Test package `SwUpdate-cam5120-stalefix-v0150.mef` (5.12 s + stale-timer fix) and rollback `SwUpdate-STOCK-rollback-v0151.mef` pass `tools/mef/mef_audit.py`; older packages have a stale NAVI checksum and must not be flashed. Camera power stays on after reverse ends (sub-CPU code). **No flash before an SD dump** ([docs/11-safety-and-recovery.md](docs/11-safety-and-recovery.md)) — [docs/08-camera.md](docs/08-camera.md), [patches/camera-exit-delay/](patches/camera-exit-delay/) |
| Silver colour theme | **Built and audited; not yet flashed.** The HU hides a fifth, silver colour set (used only during voice control); a data-only edit of `initDB.dat` shows it in place of purple. Test package `SwUpdate-silver-v0152.mef`, rollback `SwUpdate-STOCK-rollback-v0153.mef` — [patches/silver-theme/](patches/silver-theme/) |
| Micon (main↔sub-CPU) message IDs | **Mapped.** Wire IDs, the Request/Info/Result numbering and the sub-CPU's routing table (141 routes, 25 groups) — [docs/06-micon-protocol.md](docs/06-micon-protocol.md) |
| V850 sub-CPU image | **Mapped and reproducible.** RTOS tasks, dispatch and state tables, `callt` glue fixed; one-command Ghidra rebuild — [docs/05-subcpu-v850.md](docs/05-subcpu-v850.md) |
| Now-playing output to an iMID | **Read from firmware and captured on the car (2026-12-17).** The sub-CPU sends track text over **GA-Net** through its on-chip IEBus controller. On the stock radio the text is UTF-16BE, class `0x60`, fields `B8` title / `B9` album / `BA` artist; this display-audio HU sent none to the old iMID, which does not announce a display ID. B_CAN carries no track text (measured) — [docs/07-resona-extdisp.md](docs/07-resona-extdisp.md), capture details in honda-imid-duet-re `reference/ga-net.md` |
| CarPlay now-playing | CarPlay hands the sub-CPU no track text, and the sub-CPU sends GA-Net text only to devices announcing a display ID (the old iMID side does not). **For the owner's car this is solved without touching the head unit:** the bridge reads now-playing from the iPhone over Bluetooth (honda-imid-duet-re `bridge/`, 2026-12-17). The CarPlay-as-iPod patch (one patch, two parts: report the source as iPod; feed CarPlay's text into the iPod path) is **parked**, nothing flashed — [docs/notes/DESIGN-Output-CarPlay-As-iPod.txt](docs/notes/DESIGN-Output-CarPlay-As-iPod.txt) |
| HU clock → cluster | **Decoded.** B-CAN `0x16F97D54` from sub-CPU task `0x04` — [tools/can/hu_time_16f97d54.py](tools/can/hu_time_16f97d54.py) |
| DUET / 2012–14 iMID / stock-radio work | **Moved to the sibling repo** [honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re) — the DUET now-playing protocol is decoded there. This HU has zero DUET support of its own |

## Hardware

- Main CPU: Renesas **SH-4A** (R8A77780 per Evan Horsley's Civic teardown), little-endian, Windows CE
- Sub-CPU ("Syscon"): **NEC/Renesas V850**, CA850 compiler
- Storage: ~8 MiB NOR flash (updater + boot metadata) and an internal, CMD42
  password-locked SD card (the OS image and data)
- Update delivery: USB stick carrying `SwUpdate.mef`

## Layout

```
docs/        the findings, written to be read
reference/   machine-readable tables (CSV) extracted from the findings
tools/       original scripts: MEF surgery, SH4 disassembly, symbol recovery
patches/     worked examples, as tool + recipe + expected diff. Never as an image
baselines/   SHA-256 of the stock files, so you can prove your copy matches
```

## Licence

Dual-licensed: **CC BY 4.0** for the prose and data (`docs/`, `reference/`,
`baselines/`), **MIT** for the code (`tools/`, `patches/`). Neither covers Honda's or
Mitsubishi's firmware, none of which is here. See [LICENSE](LICENSE) and
[LEGAL.md](LEGAL.md).

## Credit

The SD-card side of this platform was opened up by **Evan Horsley (@evy0311)** —
[honda-sd-card-tools](https://github.com/evy0311/honda-sd-card-tools) and
[the flash-dump write-up](https://evanhorsley.com/blog/2026/10/26/dumping-the-civic-headunits-internal-flash/).
This repo covers the update-package and firmware-internals side and tries not to duplicate that work.

## Related

- **[honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re)** — the DUET
  link, the 2012–14 iMID (JCI SH7761 / QNX), the stock 39100-T0A radio, and the CarPlay→iMID
  bridge. The bridge reads now-playing from the iPhone over Bluetooth LE, not from this HU,
  so the two projects are independent; they share only the GA-Net findings.
