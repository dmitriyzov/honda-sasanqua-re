# Resona / external display (iMID)

Source notes: [notes/Resona-Protocol-Phase1.txt](notes/Resona-Protocol-Phase1.txt),
[notes/Resona-ExtDisp-Phase2.txt](notes/Resona-ExtDisp-Phase2.txt),
[notes/Resona-Parts-and-Routing.txt](notes/Resona-Parts-and-Routing.txt),
[notes/DESIGN-CarPlay-to-iMID.txt](notes/DESIGN-CarPlay-to-iMID.txt)

"Resona" is the protocol carrying external-display content to the iMID. Transport, parts
and routing are in Phase 1; per-source payload field layouts in Phase 2.

Goal of this strand: make CarPlay metadata (title / artist / album / time / artwork flag)
appear on the iMID the way the iPod source does.

- Part `0x3d` carries the Now Playing payload.
- Candidate hosts: `CarPlay.exe` sending part `0x3d` directly (it already holds the
  metadata and `RNCommLib`), or an IPC into `Player` so `Player` emits it (more faithful).
- Field mapping: title/artist/album/genre/composer → the five `f5` text blobs; time → the
  u32 group; HasArtwork → the bool; ReleaseDate → the date field.
- **Text-slot order is unproven.** Settle it with a test build using a distinct marker per
  slot, or a B-CAN capture.

Supporting tables: `reference/AV-AudioSource-ID-Table.txt`,
`reference/SubCPU-AVSource-to-Kind-Table.txt`,
`reference/SubCPU-GADISP-EventStateMatrix.txt`.

## Known dead ends

- The 2015–16 iMID has **no usable video input** — depopulated board variant, not a
  firmware-disabled feature. Do not pursue.
- The head unit has **zero DUET support**. An external ESP32 B-CAN → DUET converter is the
  "have both" path for the 2012–14 iMID; that bridge and the decoded DUET protocol are in the
  sibling repo [honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re).

## Risks noted

A non-`Player` sender of part `0x3d` may race with `Player` on the bus — send only while
CarPlay is active and `Player`'s iPod source is idle.
