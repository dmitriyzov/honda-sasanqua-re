# honda-sasanqua-re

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
| Backup-camera exit delay | **Located.** 300 ms literal, patched and verified; on-car behaviour confirmed |
| Micon (main↔sub-CPU) message IDs | **Mapped.** 21 camera messages by wire ID |
| V850 sub-CPU image layout | **Partly mapped.** RX/TX tables found; `callt` prologues still obstruct xrefs |
| `BACK_LT` → `CAMERA_VCC` trace | **Open.** Both ends located, wire between them not traced |
| CarPlay now-playing → this HU's B_CAN output | The HU already emits now-playing on B_CAN; CarPlay is made to appear there as "iPod" via a 2-byte sub-CPU patch — [docs/07-resona-extdisp.md](docs/07-resona-extdisp.md) |
| DUET / 2012–14 iMID / stock-radio work | **Moved to the sibling repo** [honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re) — the DUET now-playing protocol is decoded there. This HU has zero DUET support of its own |

## Hardware

- Main CPU: Renesas R-Car, **SH4 little-endian**, Windows CE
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
  link, the 2012–14 iMID (JCI SH7761 / QNX), and the stock 39100-T0A radio. The
  CarPlay→iMID bridge forwards this HU's B_CAN now-playing onto DUET; the two repos meet
  at that one seam.
