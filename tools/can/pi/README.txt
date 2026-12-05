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
     cat /sys/class/net/can0/can_bittiming/bitrate
   The interface must come UP and the bitrate must read back exactly 125000.
   This proves, at the desk, that the one real hazard (wrong bitrate / listen-only
   unsupported) is not going to bite in the car. If listen-only is rejected here,
   do NOT improvise in the car -- sort it out first.

5. Is the receive path silent when it should be?
     candump can0        (Ctrl-C to stop)
   RUN THIS ONLY AFTER STEP 4 HAS BROUGHT THE INTERFACE UP. "read: Network is
   down" means can0 is still DOWN, not that anything is broken.
   With nothing wired to CANH/CANL, expect NOTHING. Frames appearing here would
   mean the pins are picking up noise.

6. Full loopback self-test -- proves the whole TX/RX path with no bus at all.
   Only if step 3 listed LOOPBACK as supported:
     sudo ip link set can0 down
     sudo ip link set can0 up type can bitrate 125000 loopback on
     candump can0 &
     cansend can0 12345678#DEADBEEF
   You should see the frame echoed back. Then:
     kill %1; sudo ip link set can0 down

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


PART 3 -- IN-CAR ROUTINE
------------------------
Wiring: CANH -> HU CAN_H, CANL -> HU CAN_L, GND -> chassis.
LEAVE THE R120 PIN UNCONNECTED (it enables termination; the car's bus is already
terminated at both ends). Leave BOOT alone. Power the Pi from a USB battery pack:
portable, and it keeps the chassis wire as the only ground reference.

Before capturing, meter CAN_H and CAN_L to chassis with the car at ACC: both
should idle near 2.5 V. If either reads ~0 V or ~12 V, fix that first -- two
earlier wrong inference chains in this project both bottomed out at a ground
fault.

Then, with the service armed, power the Pi and run the CD routine. WRITE DOWN the
offsets from power-on; the change timeline is what identifies the carrying frame:
    ~0:10   CD playing, let it idle (steady-state baseline)
    ~0:25   NEXT TRACK        <- text must change here
    ~0:40   NEXT TRACK        <- and here
    ~0:55   EJECT             <- text must clear here
    ~1:10   RE-INSERT, let it load   <- and repopulate here
Wait ~10 s after the last action, then pull the power (the script syncs every 5 s,
so at most a few seconds are at risk).


PART 4 -- DECODE
----------------
Copy the log off the Pi, then run the decoder on the Mac:
    scp piadmin@<pi>:/var/lib/bcan-captures/bcan-*.log .
    python3 -I tools/can/can_decode.py bcan-<stamp>.log --crib "Exact Track Title"
    python3 -I tools/can/can_decode.py bcan-<stamp>.log --changes --ascii

can_decode.py auto-detects candump logs, so no flags are needed to switch modes.
Check the error-frame count it prints first: a healthy listen-only capture has
ZERO. Then --changes gives both the raw per-ID timeline and the segmented-message
assembly, which reassembles multi-frame text so a track change shows as one line.
Note timestamps are RELATIVE to the first frame: the Pi has no real-time clock, so
absolute times from an in-car capture are meaningless while relative ones are exact.
