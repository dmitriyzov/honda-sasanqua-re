#!/usr/bin/env python3
# Backup-camera EXIT-delay patch for the CarPlay HU (HMIManager.exe, SH4 LE WinCE).
#
# WHAT IT CHANGES
#   UIDisplay_SwitchStateRearDeleyHONDA::onEntry() (VA 0x00178a18, vtable slot 1) lazily builds
#   its UIDisplay_StateTimer (timer id 6) and starts it.  The hold time is the UI_Timer ctor's
#   interval argument, built inline as:
#        0x00178a40  e54b   mov   #75,r5
#        0x00178a48  4508   shll2 r5        ; r5 = 75 << 2 = 300 ms   <-- stock exit delay
#        0x00178a4a  430b   jsr   @r3       ; UI_Timer::UI_Timer(this, ms, 0)  [UICommonLib #168]
#   When that timer fires, the state's expiry handler (slot 27, 0x00178b48) leaves the rear
#   state and switches the display back (next state id 9).  So this interval IS the time the
#   backup-camera picture stays up after reverse ends.
#
#   The patch keeps the same two instructions and only re-scales the immediate:
#        mov #imm,r5 ; shll8 r5      ->  delay = imm * 256 ms
#   e.g. imm=20 -> 5120 ms (~5.1 s), imm=24 -> 6144 ms (~6.1 s), imm=27 -> 6912 ms (~6.9 s).
#   Two bytes change in total (one in each instruction).  No code moves, no pool edits.
#
# USAGE
#   python3 -I camera_exitdelay_patch.py <SwUpdate.mef|HMIManager.exe> --verify
#   python3 -I camera_exitdelay_patch.py <file> --ms 5120 --fix-stale-timer --out <patched-copy>
#   python3 -I camera_exitdelay_patch.py <file> --restore --out <copy>     # back to 300 ms + stock onExit
#   --fix-stale-timer: one more 4-byte change (RearDeley onExit -> timer stop); required for any
#   delay long enough that R -> D -> R can happen inside it.
#
#   For SwUpdate.mef: patch a COPY, then run  mef_repack.py <copy> <final.mef>  to fix the
#   NAVI section checksum, the header checksum and the size field (the exe lives in NAVI,
#   flag 1 -> internal SD/NOR; no sub-CPU image is touched).
#   Back up the internal SD card first.  Keep an auto-dismiss: do not set an absurd delay.
import sys, struct, argparse

# 96 bytes from the start of UIDisplay_SwitchStateRearDeleyHONDA::onEntry (VA 0x00178a18).
# Used as an anchor so the patch does not depend on file layout (works on the exe and the MEF).
ANCHOR = bytes.fromhex(
    "e62f862f962f224ff36efc7ee47f4369935338232 78b26d3 0b4330e4036303683 22e8828 0f89"
    .replace(" ", "")
)
IMM_OFF   = 0x28          # offset of  mov #imm,r5   from the anchor start
SHIFT_OFF = 0x30          # offset of  shll2/shll8 r5
MOV_R5    = 0xe5          # high byte of  mov #imm,r5
SHLL2_R5  = 0x4508
SHLL8_R5  = 0x4518

# STALE-TIMER FIX (docs/notes/Camera-ExitDelay-Note.txt section E).
# RearDeleyHONDA's vtable (.rdata 0x7397a4) is preceded by its RTTI locator; slot 2 (onExit) is
# the bare rts 0x11014, so leaving the state never stops its timer. The fix points slot 2 at
# 0x1772ec, an existing helper "r4 = this->+0x0c; if (r4) { r4->+0x2c = 0; timer stop }" that
# SwitchStatePowerControl(HONDA) already use as their onExit.
VT_ANCHOR = struct.pack("<III", 0x00b83124, 0x001647b0, 0x00178a18)   # COL, slot0, slot1 (onEntry)
VT_SLOT2_OFF = len(VT_ANCHOR)
ONEXIT_STOCK = 0x00011014
ONEXIT_FIXED = 0x001772ec
HELPER_CODE = bytes.fromhex("43544824058900e33b1403d332632b4309000b0009000900")  # code at 0x1772ec

def find_unique(b, pat, what):
    hits = []
    start = 0
    while True:
        i = b.find(pat, start)
        if i < 0:
            break
        hits.append(i)
        start = i + 1
    if len(hits) != 1:
        raise SystemExit(f"{what} found {len(hits)} times - wrong file or unexpected build")
    return hits[0]

def find_anchor(b):
    return find_unique(b, ANCHOR, "onEntry anchor")

def read_onexit(b):
    find_unique(b, HELPER_CODE, "timer-stop helper (0x1772ec)")   # the target must be the code we expect
    v = find_unique(b, VT_ANCHOR, "RearDeleyHONDA vtable")
    slot = struct.unpack_from("<I", b, v + VT_SLOT2_OFF)[0]
    if slot not in (ONEXIT_STOCK, ONEXIT_FIXED):
        raise SystemExit(f"unexpected onExit {slot:#x} at {v + VT_SLOT2_OFF:#x}")
    return v + VT_SLOT2_OFF, slot

def read_state(b, a):
    mov   = struct.unpack_from("<H", b, a + IMM_OFF)[0]
    shift = struct.unpack_from("<H", b, a + SHIFT_OFF)[0]
    if (mov >> 8) != MOV_R5:
        raise SystemExit(f"unexpected insn at anchor+{IMM_OFF:#x}: {mov:#06x} (expected mov #imm,r5)")
    imm = mov & 0xff
    if imm >= 0x80:
        raise SystemExit(f"immediate {imm:#x} is negative when sign-extended - refusing")
    if shift == SHLL2_R5:
        return imm, 4, imm * 4
    if shift == SHLL8_R5:
        return imm, 256, imm * 256
    raise SystemExit(f"unexpected insn at anchor+{SHIFT_OFF:#x}: {shift:#06x} (expected shll2/shll8 r5)")

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("target")
    ap.add_argument("--ms", type=int, help="new exit delay in ms (multiple of 256, 256..32512)")
    ap.add_argument("--out")
    ap.add_argument("--verify", action="store_true")
    ap.add_argument("--restore", action="store_true", help="restore the stock 300 ms and onExit")
    ap.add_argument("--fix-stale-timer", action="store_true",
                    help="also point RearDeley's onExit at the timer-stop helper (needed for long delays)")
    a = ap.parse_args()

    b = bytearray(open(a.target, "rb").read())
    anchor = find_anchor(b)
    imm, scale, ms = read_state(b, anchor)
    slot_off, onexit = read_onexit(b)
    print(f"{a.target}: anchor @ {anchor:#x}  "
          f"mov #{imm},r5 @ {anchor+IMM_OFF:#x} ; shift x{scale} @ {anchor+SHIFT_OFF:#x}  "
          f"=> exit delay {ms} ms")
    print(f"  RearDeley onExit @ {slot_off:#x} = {onexit:#x} "
          f"({'stale-timer FIX applied' if onexit == ONEXIT_FIXED else 'stock: bare rts, stale timer'})")
    if a.verify or (a.ms is None and not a.restore and not a.fix_stale_timer):
        return 0
    if not a.out:
        raise SystemExit("--out is required when patching (never patch in place)")

    if a.restore:
        struct.pack_into("<I", b, slot_off, ONEXIT_STOCK)
    elif a.fix_stale_timer:
        struct.pack_into("<I", b, slot_off, ONEXIT_FIXED)
    elif a.ms is not None and a.ms > 1000 and onexit != ONEXIT_FIXED:
        print("WARNING: delay > 1 s without --fix-stale-timer: R->D->R inside the hold drops the "
              "camera while still in reverse")

    if a.ms is None and not a.restore:
        new_imm, new_shift, new_ms = imm, (SHLL8_R5 if scale == 256 else SHLL2_R5), ms
    elif a.restore:
        new_imm, new_shift, new_ms = 75, SHLL2_R5, 300
    else:
        if a.ms % 256 or not (256 <= a.ms <= 32512):
            raise SystemExit("--ms must be a multiple of 256 between 256 and 32512 "
                             "(encoding is  mov #imm,r5 ; shll8 r5)")
        new_imm, new_shift, new_ms = a.ms // 256, SHLL8_R5, a.ms
    struct.pack_into("<H", b, anchor + IMM_OFF, (MOV_R5 << 8) | new_imm)
    struct.pack_into("<H", b, anchor + SHIFT_OFF, new_shift)
    open(a.out, "wb").write(b)
    print(f"wrote {a.out}: mov #{new_imm},r5 ; {'shll8' if new_shift==SHLL8_R5 else 'shll2'} r5"
          f"  => exit delay {new_ms} ms ({new_ms/1000:.1f} s)")
    if a.target.lower().endswith(".mef"):
        print("next: python3 -I mef_repack.py <this file> <final.mef>   (fixes NAVI + header checksums)")
    return 0

sys.exit(main())
