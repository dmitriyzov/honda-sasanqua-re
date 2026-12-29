# Start here

Organised by what you are trying to do.

## "I want to change something in the head-unit software"

1. [02-mef-format.md](02-mef-format.md) — what an update package is made of
2. [03-update-process.md](03-update-process.md) — how it gets applied, what gates it
   (the `Diag.exe` prompt refuses a same-or-older version, see
   [14-update-detection.md](14-update-detection.md); the installer itself has no version
   check), and how to build a package that writes **only** what you need it to
3. [11-safety-and-recovery.md](11-safety-and-recovery.md) — read before flashing anything.
   **Dump the internal SD card before any flash**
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

1. [05-subcpu-v850.md](05-subcpu-v850.md) — image layout, base address, registers, the RTOS
   task/message model, routing tables, serial links, GPIO
2. [notes/SubCPU-RTOS-Dispatch-Map.txt](notes/SubCPU-RTOS-Dispatch-Map.txt) — every task
   identified so far, and how the display path reaches the iMID
3. [06-micon-protocol.md](06-micon-protocol.md) — the serial protocol between the CPUs
   and the message wire IDs
4. [../reference/](../reference/) — the tables in CSV
5. [../tools/ghidra/README.md](../tools/ghidra/README.md) — rebuild the annotated Ghidra
   project with one command, and query the pre-decompiled text dump with `rg`

## "I'm working on the display / camera"

1. [08-camera.md](08-camera.md) — the display-switch state machine, the exit-delay
   mechanism, and the **camera power vs. view-mode-select** distinction that is easy to
   get wrong
2. [07-resona-extdisp.md](07-resona-extdisp.md) — the external-display protocol to the iMID

## "I want Now Playing on the old (2012–14) iMID"

That work now lives in the sibling repo
**[honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re)** — the DUET
protocol (decoded), the iMID internals, the stock radio, the bridge plan, and the decoder
tool. What stays *here* is the head-unit side: how now-playing leaves this HU (over GA-Net,
[07-resona-extdisp.md](07-resona-extdisp.md)) and the CarPlay→"iPod" masquerade
([notes/DESIGN-Output-CarPlay-As-iPod.txt](notes/DESIGN-Output-CarPlay-As-iPod.txt)).

## "I'm working on CarPlay itself"

- [notes/CarPlay-Buttons-and-Pause.txt](notes/CarPlay-Buttons-and-Pause.txt) — what the HU
  can send the phone, why Power-on doesn't resume, a pause key
- [notes/CarPlay-Location-and-Clock.txt](notes/CarPlay-Location-and-Clock.txt) — why the GPS
  antenna upsets CarPlay maps, and the clock sources
- [notes/CarPlay-Video-and-Audio-Glitches.txt](notes/CarPlay-Video-and-Audio-Glitches.txt) —
  blotchy backgrounds, and audio skips on big map redraws (50 ms buffer, patch candidate)
- [notes/Wireless-CarPlay-Feasibility.txt](notes/Wireless-CarPlay-Feasibility.txt) — the
  Wi-Fi stack is there, wireless CarPlay is not

## "I want debug output from the unit"

[notes/Debug-Output-KITL-and-Serial.txt](notes/Debug-Output-KITL-and-Serial.txt) — KITL is
switched on in software but its USB chip is probably on a developer board; the kernel always
logs to a serial port whose pin is not yet found. Look for it on the bench before the first
flash.

## "I want to change how the screen looks"

[notes/HMI-Themes-and-Home-Icons.txt](notes/HMI-Themes-and-Home-Icons.txt) — where the UI
images are in the MEF (and `tools/mef/extract_iarc.py`), how the BLUE / AMBER / RED / PURPLE
themes work, the hidden silver theme used during voice control, and why the home-screen
Camera icon only appears with a front, corner or multi-view camera.

## "I want a setting in the menu instead of a reflash"

[13-ui-settings.md](13-ui-settings.md) — what the UI is made of, where settings are stored,
and an honest cost estimate per approach. A rear-camera settings screen already exists,
which changes the shape of the problem.

## "I want to know what is NOT known"

See the open items at the end of each document. The honest summary:

- The sub-CPU code keeps camera power on after reverse ends (off only at power-down or
  after a 5-minute timer), but which port pin is `CAMERA_VCC` is inferred, not metered; a
  meter on `CAMERA_VCC` while shifting out of R confirms it. See [08-camera.md](08-camera.md).
- GA-Net is captured and decoded (2026-12-17, honda-imid-duet-re `reference/ga-net.md`):
  UTF-16BE text, `B8` title / `B9` album / `BA` artist, sent by the iMID side `0x132` to the
  stock radio `0x100`. This display-audio HU sent no text to the old iMID, because it does
  not announce a display ID. Still open: what a display device must say to get text; see
  [notes/SubCPU-DisplayTask-0x1d-which-wire.txt](notes/SubCPU-DisplayTask-0x1d-which-wire.txt).
- Whether this unit's update path recovers from a failed flash. Evan Horsley reports MEF
  updates can leave a unit stuck "updating", with an SD dump the only way out; see
  [11-safety-and-recovery.md](11-safety-and-recovery.md).
- Whether `disc_write_image` skips a section whose content already matches was not
  exhaustively decompiled. Assume every listed section is rewritten.
- `loading_kflg` / `loading_kflg_update` are not fully traced.
- Whether the authoritative checksum over the SD's OS image lives in the image or in
  NOR's boot metadata.
- DUET and the old-iMID bridge have moved to
  [honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re); the DUET
  now-playing protocol is decoded there. The open items for this HU are above.

## A note on how to read these documents

Findings are marked by how strongly they are held:

- **Verified** — checked in the binary, with the address and the instruction sequence given
- **Inferred** — follows from something verified, with the reasoning shown
- **Open / unproven** — stated as such, deliberately, so nobody builds on sand

If something is wrong, it is most likely something marked *inferred*. Documents state the
current conclusion only; superseded reasoning lives in git history. Mistakes that are easy
to repeat are written down as pitfalls, in the present tense.
