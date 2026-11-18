# DUET and the old (2012–14) iMID — the bridge

**Goal.** Get CarPlay "Now Playing" text onto the user's *installed* 2012–14 iMID. That
iMID is kept because it hosts the front-camera video input (used for tight-space parking);
the newer B_CAN iMID can't take that video. The 2015–16 CarPlay head unit speaks **B_CAN**;
the old iMID receives now-playing over **GA-Net** (Honda IEBus — see the correction below),
*not* DUET — so a translator may sit between them.

Source notes: [notes/DUET-Bridge-Option.txt](notes/DUET-Bridge-Option.txt),
[notes/DUET-Capture-Analysis.txt](notes/DUET-Capture-Analysis.txt),
[notes/DUET-Bench-Bringup-Checklist.txt](notes/DUET-Bench-Bringup-Checklist.txt),
[notes/StockRadio-Hardware-IDs.txt](notes/StockRadio-Hardware-IDs.txt).
Pinout table: [../reference/duet-pinout.csv](../reference/duet-pinout.csv).

Confidence markers follow the repo convention (**Verified** / **Inferred** / **Open**).

> **CORRECTION HISTORY (2026-11-18).** This bounced around, so here is the settled truth from a
> **physical ablation** on the working stock-HU + iMID: unplugging **GA-Net** and **both B_CAN**
> wires leaves titles working and updating; unplugging **DUET_RX** blanks the title on the next
> track change (re-plug → it returns). **Now-playing is on `DUET_RX` — Verified.** DUET is a
> **~350 kbit/s PWM** link (HIGH-pulse width encodes the bit), *not* UART and *not* a mere
> handshake — the earlier "handshake only" and "GA-Net by elimination" reads were both wrong (I
> checked DUET only in a short capture that missed the data). A clean DUET_RX capture during
> track changes is still needed to decode the now-playing frame. The DUET-vs-GA-Net **pinout**
> facts below stay valid; **ignore any "GA-Net carries now-playing" wording** in the body.
> Details: [notes/DUET-CAN-FirstCapture.txt](notes/DUET-CAN-FirstCapture.txt).

## Two separate buses: DUET vs GA-Net — **Verified**

An earlier working theory held that "DUET" was just another name for GA-Net/IEBus. **The
service-manual pinout refutes that.** On the iMID 32P connector, `DUET_RX` (A13),
`DUET_TX` (A29) and `DUET_CONT` (A30) are *distinct pins* from `GA_BUS−` (A11) / `GA_BUS+`
(A27). They are two different buses on the same connector:

- **DUET** — a 3-wire, UART-like, single-ended link (`RX` + `TX` + a separate `CONT`
  control/wake line). **CORRECTED (Verified by capture):** it is a **power-on handshake, not
  the now-playing carrier** — in a 4-channel in-car capture DUET bursts only at key-on (~4 s)
  then stays silent through playback and every track change. The earlier "DUET = song info"
  read (a third-party write-up) is disproven. Note: "DUET" appears in **zero** firmware
  strings — a harness/signal name, not a protocol the code uses.
- **GA-Net** — Honda's IEBus (the differential `GA_BUS±` pair, ~17–50 kbit/s). **This is the
  now-playing carrier** (Inferred by elimination, pending a GA_BUS capture): with DUET and
  B_CAN both ruled out by capture, GA-Net is the only remaining HU↔iMID data path. The HU
  firmware's `MiconMsg_GaNet*` classes (data / status / key-cmd / slave) are this bus.

**The text target is GA-Net, not DUET.** The two-bus split and pin assignments are Verified
from the official Honda SM pinout. GA-Net = IEBus is documented and has existing decoders —
more tractable than the proprietary DUET we'd feared. GA-Net framing is **Open** (capture pending).

## DUET physical model — **Inferred** (pending capture)

Three wires, bidirectional: audio unit and iMID each transmit, and `DUET_CONT` is a
control/wake line. The one capture we have (a third-party forum `.logicdata`, see
[notes/DUET-Capture-Analysis.txt](notes/DUET-Capture-Analysis.txt)) shows a ~350 kbit/s
PWM burst that its author describes as a head-unit **handshake** — i.e. the audio-unit→iMID
line, *not* song data. `DUET_CONT` is confirmed a wake/enable: the Metra HDCC (below) only
set the iMID clock once `DUET_CONT` was tied to ACC.

Which of `RX`/`TX` carries radio→iMID is **ambiguous** from the net names (both connectors
label them identically), so capture both and let the active line decide.

## Pinout — **Verified** ([reference/duet-pinout.csv](../reference/duet-pinout.csv))

- **iMID side:** 32P Connector A, *"without navigation"* variant. Only the no-nav config
  carries DUET **and** the camera pins; nav-equipped cars leave `DUET_*` and the camera pins
  **Not Used** and feed the iMID over GA-Net/B_CAN while routing camera to the nav/main
  screen. This confirms DUET is specifically the **base/no-screen-radio** audio-display link.
- **Radio side:** Audio Unit Connector B (20P) on the 39100-T0A screenless radio
  (`B4 DUET_RX`, `B5 DUET_TX`, `B14 DUET_CONT`, `B15 SH_DUET`). Main power is on Audio Unit
  Connector A: `A3 +B_AUDIO` (constant 12 V), `A24 ACC` (switched 12 V), `A1 GND`.

## Bridge architecture — **Inferred**

`B_CAN` (from the CarPlay HU) → **ESP32** (or similar) → `DUET` (to the old iMID). The
B_CAN side is well understood and decodable statically: the HU already emits now-playing on
B_CAN for iPod/USB/BT/CD with **no firmware change**, and CarPlay is made to appear on B_CAN
as "iPod" via the 2-byte sub-CPU patch (see [07-resona-extdisp.md](07-resona-extdisp.md) and
[notes/DESIGN-CarPlay-to-iMID.txt](notes/DESIGN-CarPlay-to-iMID.txt)). The **DUET side is the
real unknown.** The camera path is untouched (separate analog video into the iMID); the
bridge only *adds* now-playing, and is fully reversible (unplug it).

## Masquerade as CD, not iPod — **Inferred**

The old iMID **hosts iPod/USB itself** (it generates that now-playing internally), so it
likely has **no DUET receive-path** for externally-fed iPod/USB info. The sources it
*displays from DUET* are the **HU-fed** ones: CD, Radio, and probably BT. So the bridge must
masquerade as a HU-fed source.

Ranking: **CD-Text is the top target** — it shows title/artist/album (exactly the fields we
need) and is trivially bench-capturable with a CD-Text disc. XM is richer (adds genre) but
needs a live signal (an in-car capture). BT is a fallback. (Display-mode inventory from an
owner video: CD = track#/title/artist/album/time; XM = + genre; iPod/USB are iMID-owned and
show artwork/progress the bus cannot drive.)

## Artwork is out of reach — **Verified reasoning**

The cover-art JPEG never leaves the HU on any bus (B_CAN carries only a `HasArtwork` flag),
and the iMID's artwork + progress-bar screen is local to its own iPod hosting. The best the
bridge can achieve is **rich text**. The only route to artwork would be emulating an iPod on
the iMID's USB/iAP port *and* extracting the art from the HU — a much larger, separate
project (kept as a stretch "Path 2" in the notes).

## The Metra HDCC / AXHN-1 — a working CAN→DUET reference (the key enabler)

The user's prior aftermarket install used a Metra **HDCC** (now **AXHN-1**): an STM32-based
module that already does CAN→DUET and makes the iMID's factory clock settable. In the current
car it is the **sole DUET source** to the iMID (the CarPlay HU has no DUET), so it is a
**known-good, triggerable DUET transmitter the iMID obeys** — the same architecture we are
building.

- **Board:** STM32 (64-pin LQFP) brain; TI `TPA3111D1` class-D amp + Omron `G6S-2` relay
  (chime injection); micro-USB (Metra updater); `J2`/`J3` 4-pin headers (likely SWD).
- **Why it matters:** it's *analyzable* (ARM, unlike the Honda V850/Panasonic) and it
  **routes around the Honda radio**, which is security/B_CAN enable-locked and won't play on
  the bench.
- **Plan:** (1) **sniff** `DUET_TX/RX/CONT` while setting the clock via steering-wheel
  controls — known content → cracks framing/handshake/checksum; (2) **dump** the STM32 over
  SWD (if read-out protection is off) for the frame-builder/handshake code, portable into the
  ESP32.
- **Caveat — Inferred:** the HDCC does clock + chimes + SWC retention, **not media
  metadata**. It gives the *protocol foundation* (framing/handshake/checksum/addressing +
  control/clock messages) — the genuinely hard part — but not the now-playing title/artist/
  album frames. Those still need an in-car capture of a real Honda radio.

## The iMID firmware — a receiver-side decode route — **Reported (Accord), Inferred for CR-V**

A 9th-gen Accord teardown thread (see [notes/iMID-JCI-QNX-Findings.txt](notes/iMID-JCI-QNX-Findings.txt))
reports the iMID is a **Johnson Controls** unit running a **Renesas SH7761 (SH-4, 400 MHz)** on
**QNX** with an **ETFS** filesystem and an **Adobe Flash + XML** GUI — *not* a small MCU, and
*not* Windows CE. Crucially, its **firmware is obtainable**: the Honda **HFL updater** tool
caches every iMID update locally (`C:\JohnsonControlsIncBRT\UpdatePackages`) as gzip packages
(`up.0`…`up.17`, the `up.2+` being gzipped ETFS chunks).

Why this is a strong lead: the iMID firmware holds the **DUET receiver/parser**, so static
analysis could decode the DUET framing **and** reveal exactly which source messages/fields the
iMID accepts — the masquerade answer — without a clean hardware capture. SH-4 means our tooling
(Ghidra SuperH4, `tools/sh4/sh4dis_cap.py`) applies; QNX binaries are ELF.

**Caveats:** this is the *Accord* iMID; the CR-V 2012–14 iMID being the same JCI/SH7761/QNX unit
is likely but **unconfirmed** (verify by part number / HFL-updater coverage / teardown). The HFL
updater/server may no longer be reachable, and the forum poster was stuck mounting the ETFS
chunks — "we can read it" is not proven.

## Bench status — **Open**

The stock 39100-T0A radio powers up on the bench (B+/ACC/GND on Audio Unit Connector A) with
the mechanism alive (CD insert/eject/spin), but **will not enter play mode** (CD spins ~1 s
then stops; source buttons inert). Most likely a **security/B_CAN enable-lock**
(`SCTY_RADIO_SW` / missing MICU handshake), possibly compounded by a supply **brown-out** on
CD spin-up. So capturing real now-playing frames *on the bench* may not be possible. The
viable routes are the **HDCC** (for the protocol) and an **in-car back-probe capture** (for
the now-playing payload). See [notes/DUET-Bench-Bringup-Checklist.txt](notes/DUET-Bench-Bringup-Checklist.txt).

## Open items

- DUET framing / bit encoding / checksum: **not decoded** — needs a capture.
- Which DUET line carries radio→iMID: **not pinned** — capture both.
- Whether the HU's `RN_GADISP` has a **GA-Net output path** that could drive an old iMID more
  directly (would shrink or remove the bridge): **not investigated** — high-value lead.
- Whether **BT is HU-fed over DUET** (affects the masquerade choice): **unconfirmed**.
- Getting the stock radio to actually **play on the bench** past the security lock: **unsolved**.
