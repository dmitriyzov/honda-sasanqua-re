# Resona / external display (iMID)

Source notes: [notes/Resona-Protocol-Phase1.txt](notes/Resona-Protocol-Phase1.txt),
[notes/Resona-ExtDisp-Phase2.txt](notes/Resona-ExtDisp-Phase2.txt),
[notes/Resona-Parts-and-Routing.txt](notes/Resona-Parts-and-Routing.txt),
[notes/DESIGN-Output-CarPlay-As-iPod.txt](notes/DESIGN-Output-CarPlay-As-iPod.txt)

"Resona" is the protocol carrying external-display content from the WinCE processes to the
sub-CPU. Transport, parts and routing are in Phase 1; per-source payload field layouts in
Phase 2.

Goal of this strand: make CarPlay metadata (title / artist / album / time / artwork flag)
appear on the iMID the way the iPod source does — by having the head unit output CarPlay
*as* an iPod source. The full design is
[notes/DESIGN-Output-CarPlay-As-iPod.txt](notes/DESIGN-Output-CarPlay-As-iPod.txt).

- Part `0x3d` (`RN_ExtDisp_iPod`, hosted in `Player`) carries the iPod now-playing payload;
  `f5` sends one text field per message.
- The hub part `0x34` (`AV.exe`) `f0` tells the sub-CPU the active source. CarPlay reports
  `0xf3`, which the sub-CPU maps to its "Apps" screen; iPod is `0x75`.
- Field mapping: title/artist/album/genre/composer → the five `f5` text blobs; time → the
  u32 group; HasArtwork → the bool; ReleaseDate → the date field.
- **Text-slot order is unproven.** Settle it with a test build using a distinct marker per
  slot, or a GA-Net capture.

## Which wire reaches the iMID

The WinCE side is **bus-agnostic**: every source stops at `RN_GADISP` (part `0x36`) on the
**sub-CPU**, which alone drives the wire to the iMID. On the sub-CPU, GADISP (task `0x0b`)
hands display requests to the GA-Net link task (`0x1d`), which sends them through the V850's
**on-chip IEBus controller** (`0xFFFFF360`): master `0x100`, slave `0x100+n` or broadcast
`0x1FF`, a Honda header (class, page, logical device, flags, opcode) and an 8-bit checksum.
Track text goes as class-`0x60` messages, 16 bytes of a field per message, page = source
(`0x22` iPod). B-CAN was measured to carry no track text
([notes/BCAN-RESULT-no-text-on-bcan.txt](notes/BCAN-RESULT-no-text-on-bcan.txt)).
GA-Net was captured on the car on 2026-12-17 (honda-imid-duet-re `reference/ga-net.md`). On
the stock radio the text is UTF-16BE, fields `B8` title / `B9` album / `BA` artist, from the
iMID side `0x132` to the radio `0x100`. With this display-audio HU no class-`0x60` text was
sent, because the old iMID side declares logical device `0x32` and the sub-CPU sends text
only to display IDs (`0x01`..`0x61`).
See [notes/SubCPU-DisplayTask-0x1d-which-wire.txt](notes/SubCPU-DisplayTask-0x1d-which-wire.txt).

The main CPU also has a separate GA-Net slave-network interface (`MiconMsg_GaNet*`, group
`0x2f`: keys, slave enumeration, status, a generic data pipe) — not the text path. See
[notes/GaNet-MiconMsgLib-and-BusAgnostic.txt](notes/GaNet-MiconMsgLib-and-BusAgnostic.txt).

Supporting tables: `reference/AV-AudioSource-ID-Table.txt`,
`reference/SubCPU-AVSource-to-Kind-Table.txt`,
`reference/SubCPU-GADISP-EventStateMatrix.txt`.

## Known dead ends

- The 2015–16 iMID **probably** has no usable video input (likely a depopulated board
  variant; Inferred, see [01-hardware.md](01-hardware.md)). Not pursued: the owner keeps the
  2012–14 iMID.
- The head unit does not drive DUET: its DUET-format serial port (UARTA1) is never used by
  this build, and its iMID connector variant has no DUET pins. For the 2012–14 iMID an external
  ESP32 bridge writes DUET, taking now-playing from the iPhone over Bluetooth LE rather than
  from this HU; the bridge and the decoded DUET protocol are in the sibling repo
  [honda-imid-duet-re](https://github.com/dmitriyzov/honda-imid-duet-re).
- There is no native CarPlay instrument-cluster feature in this build
  ([notes/CarPlay_Metadata_Findings.txt](notes/CarPlay_Metadata_Findings.txt)).

## Risks noted

A second sender of part `0x3d` may race with `Player` on the bus — send only while CarPlay is
active and `Player`'s iPod source is idle.
