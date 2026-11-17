# Start here

Organised by what you are trying to do.

## "I want to change something in the head-unit software"

1. [02-mef-format.md](02-mef-format.md) — what an update package is made of
2. [03-update-process.md](03-update-process.md) — how it gets applied, what gates it
   (nothing version-related), and how to build a package that writes **only** what you
   need it to
3. [11-safety-and-recovery.md](11-safety-and-recovery.md) — read before flashing anything
4. [../patches/camera-exit-delay/](../patches/camera-exit-delay/) — a complete worked
   example, end to end

## "I need to find code in a binary"

1. [09-workbench.md](09-workbench.md) — exact Ghidra import parameters, base addresses,
   capstone setup
2. [04-memory-map.md](04-memory-map.md) — every address already identified, and **how it
   was found**, so it can be re-derived on a different build
3. [10-gotchas.md](10-gotchas.md) — **read this before your first session.** Every entry
   cost someone hours

## "I'm working on the sub-CPU"

1. [05-subcpu-v850.md](05-subcpu-v850.md) — image layout, base address, RX/TX routing
   tables, GPIO layer, and the `callt` problem that hides function starts
2. [06-micon-protocol.md](06-micon-protocol.md) — the serial protocol between the CPUs
   and the message wire IDs
3. [../reference/](../reference/) — the tables in CSV

## "I'm working on the display / camera"

1. [08-camera.md](08-camera.md) — the display-switch state machine, the exit-delay
   mechanism, and the **camera power vs. view-mode-select** distinction that is easy to
   get wrong
2. [07-resona-extdisp.md](07-resona-extdisp.md) — the external-display protocol to the iMID

## "I want to know what is NOT known"

See the open items at the end of each document. The honest summary:

- `BACK_LT` → `CAMERA_VCC` on the V850 is **not traced**. Both ends are located; the wire
  between them is not. Blocked on `callt` prologues hiding function starts.
- Whether `disc_write_image` skips a section whose content already matches was not
  exhaustively decompiled. Assume every listed section is rewritten.
- `loading_kflg` / `loading_kflg_update` are not fully traced.
- Whether the authoritative checksum over the SD's OS image lives in the image or in
  NOR's boot metadata.

## A note on how to read these documents

Findings are marked by how strongly they are held:

- **Verified** — checked in the binary, with the address and the instruction sequence given
- **Inferred** — follows from something verified, with the reasoning shown
- **Open / unproven** — stated as such, deliberately, so nobody builds on sand

If something is wrong, it is most likely something marked *inferred*. Several claims in
this repo's history were asserted too strongly, corrected, and the corrections kept.
