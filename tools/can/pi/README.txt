Pi-side B_CAN capture: bench checks, install, in-car routine
============================================================
Capture host: Raspberry Pi 3 Model B v1.2, Raspberry Pi OS Lite 64-bit,
kernel 6.18.65+rpt-rpi-v8, can-utils installed, gs_usb driver present.
Dongle: CANable derivative ("Jhoinrch RH-02"), candleLight firmware.
Full rig rationale and the CD-crib method: docs/notes/BCAN-Rig-and-Method.txt


PART 1 -- BENCH CHECKS WITH NO BUS ATTACHED
-------------------------------------------
Do all of these at the desk. They validate everything except the car itself, and
check 4 answers the one question that carries real risk.

1. Did the dongle enumerate?
     lsusb
   Expect a line like "1d50:606f OpenMoko, Inc. Geschwister Schneider CAN adapter".
   The VID:PID may differ on clones; any new device appearing is the signal.

2. Did the driver bind?
     dmesg | grep -iE 'gs_usb|can0' | tail
     ip -br link show can0
   can0 should exist, state DOWN. If can0 is missing but lsusb shows the device,
   the firmware is not candleLight/gs_usb -- stop and say so.

3. What does the hardware look like?
     ip -d link show can0
   Note the clock frequency and the bittiming constants (tseg1/tseg2/sjw/brp).
   CAVEAT: the flags in angle brackets after "can" are the CURRENTLY ENABLED
   ctrlmodes, not the supported ones -- on a DOWN interface that list is empty and
   tells you NOTHING about listen-only support. iproute2 does not print the
   supported set. The only way to find out is step 4: try it.

4. THE IMPORTANT ONE -- does the exact command we will use in the car work?
     sudo ip link set can0 up type can bitrate 125000 listen-only on
     ip -br link show can0
     ip -d link show can0
   (Do NOT use /sys/class/net/can0/can_bittiming/bitrate -- that path is not
   exposed by this driver/kernel. `ip -d link show` is authoritative.)
   Required: state UP, "<LISTEN-ONLY>" now present in the brackets, and
   "bitrate 125000". This proves at the desk that the one real hazard (wrong
   bitrate / listen-only unsupported) will not bite in the car. If listen-only is
   rejected here, do NOT improvise in the car -- sort it out first.

   VERIFIED GOOD 2026-12-05 on the Jhoinrch RH-02 (usb id 1d50:606f):
     can <LISTEN-ONLY> state ERROR-ACTIVE restart-ms 0
       bitrate 125000 sample-point 0.875
       tq 500 prop-seg 6 phase-seg1 7 phase-seg2 2 sjw 1 brp 24
   The dongle's 48 MHz CAN clock divides 125000 exactly (384 tq, zero remainder),
   so Honda's bit rate lands with 0.000% error at a textbook 87.5% sample point.
   ERROR-ACTIVE is the healthy state (not error-passive, not bus-off).

5. Is the receive path silent when it should be?
     candump can0        (Ctrl-C to stop)
   RUN THIS ONLY AFTER STEP 4 HAS BROUGHT THE INTERFACE UP. "read: Network is
   down" means can0 is still DOWN, not that anything is broken.
   With nothing wired to CANH/CANL, expect NOTHING. Frames appearing here would
   mean the pins are picking up noise.

6. Loopback self-test -- DO NOT TRUST IT, and it is not worth doing.
   The obvious test (bring can0 up with `loopback on`, candump in one shell,
   cansend in another) CANNOT distinguish hardware loopback from SocketCAN's own
   local echo: a CAN_RAW socket receives frames sent by OTHER sockets on the same
   interface regardless of the hardware. Note the ECHO flag in can0's link flags.
   So a frame appearing in candump proves nothing about the receive path.
   There is no way to prove RX at the desk without a live bus. The first genuine
   proof is the car, which is fine -- it is a 30-second check once there (see
   PART 3) and costs nothing to fold into the trip.

7. Error counters should be clean:
     ip -s -d link show can0

A bench head unit would let you see real frames, but it is NOT needed for any of
the above -- and a lone HU is useless for decoding anyway (no peer to ACK it, so
it just retransmits one frame; see the rig note).


PART 2 -- INSTALL THE AUTO-CAPTURE
----------------------------------
    sudo cp bcan-capture.sh /usr/local/sbin/
    sudo chmod +x /usr/local/sbin/bcan-capture.sh
    sudo cp bcan-capture.service /etc/systemd/system/
    sudo systemctl daemon-reload

Test it once at the desk, while still on the network:
    sudo systemctl start bcan-capture
    sleep 10; systemctl status bcan-capture --no-pager
    sudo systemctl stop bcan-capture
    ls -l /var/lib/bcan-captures/
A log file should exist. It will be empty of frames (no bus) but must exist, and
the journal must show "up at 125000 bit/s, listen-only".

Arm it for the car:
    sudo systemctl enable bcan-capture
Disarm afterwards:
    sudo systemctl disable bcan-capture

VERIFIED END TO END 2026-12-05 (installed, armed, and left running):
  * Manual start/stop: clean. Journal shows "can0 up at 125000 bit/s,
    listen-only", a log file is created, and SIGINT teardown flushes and exits
    rc=0 with no leftover processes.
  * BOOT START: tested with a real reboot. Service came up on its own 0.14 s
    after being started by systemd and had can0 configured immediately -- the
    dongle was already enumerated by the kernel, so the script's 30 s wait loop
    was not exercised (it remains insurance for a slow cold boot).
  * ROLLOVER: tested with BCAN_MAX_SECONDS forced to 20 s. Produced 3 files in
    55 s, spaced 25 s apart (= 20 s cap + RestartSec 5 s), service stayed active
    throughout, each file handed off cleanly. This is why capture does not stop
    N seconds after boot: BCAN_MAX_SECONDS caps each FILE and systemd starts the
    next one, so recording lasts as long as the Pi has power.
  * rc=124 in the journal is the NORMAL rollover path (`timeout` doing its job),
    not a fault. The script now says so in words.

WHY ROLLOVER MATTERS (a trap worth not falling into): the first version used a
flat 900 s cap from boot. In the car you power the Pi, then wire up, meter
CAN_H/CAN_L and find the disc -- easily longer than the window. The capture would
have ended silently before the CD routine started and you would come home with an
empty log and no clue why.


PART 3 -- IN-CAR ROUTINE
------------------------
TAP IN PARALLEL, WITH THE HU STILL ON THE CAR'S BUS. This is mandatory, not a
compromise. The HU connector's CAN_H/CAN_L ARE the car's CAN_H/CAN_L -- the same
two wires -- so there is no separate "HU bus" to tap instead. And an HU taken off
the car cannot be sniffed at all: with no peer to ACK its frames it retransmits
one message forever and goes error-passive (that is exactly how capture attempt 1
failed). So: do NOT cut or interpose anything. Add a short spur alongside the
existing wires.
  Why that is electrically invisible: the transceiver's receiver is high-impedance,
  R120 left open adds no third terminator, and listen-only transmits neither ACKs
  nor error frames.
  Stub length is a non-issue at this speed: one bit is 8 us and a metre of wire
  costs about 5 ns, ~3 orders of magnitude of margin.
  The real physical risk is not the tap but SLIPPING WITH A PROBE and shorting
  CAN_H to CAN_L, ground or 12 V. Make every connection with the ignition OFF,
  then power up.

Wiring: CANH -> HU CAN_H, CANL -> HU CAN_L, GND -> chassis.
LEAVE THE R120 PIN UNCONNECTED (it enables termination; the car's bus is already
terminated at both ends). Leave BOOT alone. Power the Pi from a USB battery pack:
portable, and it keeps the chassis wire as the only ground reference.

Before capturing, meter CAN_H and CAN_L to chassis with the car at ACC: both
should idle near 2.5 V. If either reads ~0 V or ~12 V, fix that first -- two
earlier wrong inference chains in this project both bottomed out at a ground
fault.

FIRST, prove the receive path (the one thing the bench cannot test). With the
dongle wired and the car at ACC:
    sudo ip link set can0 up type can bitrate 125000 listen-only on
    candump can0
Frames should pour in immediately. If NOTHING arrives, stop -- do not run the CD
routine. Check the tap and the ground before anything else. If frames arrive, you
have proven dongle + driver + bitrate + wiring end to end.

Then, with the service armed, power the Pi and run the routine. WRITE DOWN the
offsets from power-on; the change timeline is what identifies the carrying frame.

CAPTURE BOTH SOURCES IN ONE TRIP -- CD *and* iPod. It costs an extra minute and
roughly doubles what the capture can tell us:
  * CD text comes from the disc's CD-TEXT.
  * iPod text comes from the iPhone over iAP2, and is the source the planned
    firmware patch would most likely target (CarPlay_Metadata_Findings.txt already
    names iPod as the leading adaptation candidate).
  * If BOTH appear on the same ID, the B_CAN text path is source-agnostic, which is
    exactly what the patch needs to be true. If only one appears, that asymmetry is
    itself a major finding.
  !! Select the iPod/USB source EXPLICITLY. Plugging in an iPhone may jump straight
     to CarPlay, and CarPlay emits no track text anywhere (established separately) --
     capturing CarPlay would waste the slot. If the HU offers only CarPlay for the
     phone and no iPod mode, note that and move on; it is a finding too.

    ~0:10   CD playing, let it idle (steady-state baseline)
    ~0:25   NEXT TRACK        <- text must change here
    ~0:40   NEXT TRACK        <- and here
    ~0:55   EJECT             <- text must clear here
    ~1:10   RE-INSERT, let it load   <- and repopulate here
    ~1:40   switch source to iPod/USB (NOT CarPlay), start a known track
    ~2:00   NEXT TRACK        <- text must change here
    ~2:15   NEXT TRACK
    ~2:30   PAUSE, then PLAY  <- does status share the text frame?
Write down the EXACT title, artist and album for every track used, both sources,
including capitalisation -- those strings are the cribs. Three independent strings
per track means a hit on any one of them confirms the carrying frame.

Wait ~10 s after the last action, then pull the power (the script syncs every 5 s,
so at most a few seconds are at risk).


PART 4 -- DECODE
----------------
Copy the log off the Pi, then run the decoder on the Mac:
    scp piadmin@<pi>:/var/lib/bcan-captures/bcan-*.log .
    python3 -I tools/can/can_decode.py bcan-<stamp>.log \
        --crib "CD Track Title" --crib "CD Artist" \
        --crib "iPod Track Title" --crib "iPod Artist"
    python3 -I tools/can/can_decode.py bcan-<stamp>.log --changes --ascii

can_decode.py auto-detects candump logs, so no flags are needed to switch modes.
Check the error-frame count it prints first: a healthy listen-only capture has
ZERO. Then --changes gives both the raw per-ID timeline and the segmented-message
assembly, which reassembles multi-frame text so a track change shows as one line.
Note timestamps are RELATIVE to the first frame: the Pi has no real-time clock, so
absolute times from an in-car capture are meaningless while relative ones are exact.
