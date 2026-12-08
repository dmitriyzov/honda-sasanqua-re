# Phase 1 / E1 patch — report CarPlay as iPod (AV.exe source byte)

Status 2026-12-08: **authored + assembler-verified stub bytes; one mechanical step (trampoline
literal placement) open.** NOT yet flashed. Build/flash only with the recovery protocol below.
All bytes verified with Ghidra's SH4 assembler (tools/ghidra/AsmSH4.java); hex shown
little-endian as stored in the image, same as DisasmBytes output.

## Objective
When CarPlay is the active source, make the HU report the source id to the sub-CPU as **iPod
(0x75)** instead of **CarPlay (0xf3)**, so the sub-CPU selects a text-bearing display state.
See DESIGN-Output-CarPlay-As-iPod.txt (E1): the source descriptor is the triple
(1,2,source-id); source-id is the 3rd byte = `record[2]`.

## Hook site (MEASURED, AV.exe, crv-wince)
FUN_00060038 = the RN_ExtDisp part-0x34 source-record sender. Prologue + arg moves:
```
00060038 862f mov.l r8,@-r15      00060040 224f sts.l PR,@-r15
0006003a 962f mov.l r9,@-r15      00060042 e47f add #-0x1c,r15
0006003c a62f mov.l r10,@-r15     00060044 636a mov r6,r10     <-- TRAMPOLINE HERE
0006003e b62f mov.l r11,@-r15     00060046 5369 mov r5,r9      (r5 = param_2 = the record ptr)
                                  00060048 436b mov r4,r11
0006004a 1cd3 mov.l 0x600bc,r3    ... (pc-relative; must NOT be displaced)
```
The 3 moves at 0x60044-0x60049 (`636a 5369 436b`, 6 bytes) are NON-pc-relative => a safe
trampoline window. At this point r5 = param_2 = pointer to the source record.

## Design: in-place flip of record[2] (simplest safe option)
The cave stub flips `record[2]` (`@(2,r5)`) 0xf3->0x75 in place, then runs the 3 displaced
moves, then returns. In-place (vs a copy) needs no writable scratch (the cave is read-only
flash). It modifies the DISPLAY source record only (part-0x34/ExtDisp), not AV's internal
audio-source state (a separate variable), so audio routing is expected intact. Marked
INFERRED-safe; the first flash + SER_MSG.LOG / listen test confirms, SD-swap recovers.
(If a copy is ever required, it needs a free RAM scratch addr — a separate find.)

## Trampoline-literal problem and the SOLVED mechanism (pool-steal)
The AV cave (0xad048) is too far for a short branch from 0x60044, so the trampoline must load
the cave address from a 4-byte literal within ~1 KB forward of the hook. VERIFIED there is NO
free slot: FUN_00060038's pool (0x600bc..0x600d4) is full (7 used Ordinal/const pointers),
0x600b8 is the rts delay-slot (code), 0x600d8 is the next function (zero padding between), and a
scan of 0x5e800..0x61800 found NO >=16-byte code cave in branch range. SOLUTION: steal pool
slot 0x600c0 (holds the part-0x34 constant 0x34000000, loaded at 0x6004c into r4 for the
Ordinal_121 open-call) to hold the cave address; the cave RECONSTRUCTS the displaced
instructions (incl. rebuilding r4=0x34000000 from a cave-local literal) and returns PAST them
to 0x6004e. Clean and self-contained.

## FINAL PATCH — all bytes ASSEMBLER-VERIFIED (Ghidra SH4 assembler)
Little-endian as stored. Three edits inside the NAVI/AV.exe image:

(a) TRAMPOLINE @0x60044 (6 bytes). WAS `636a 5369 436b` (mov r6,r10 / r5,r9 / r4,r11):
```
00060044 1ed0 mov.l 0x600c0,r0    ; r0 = *(0x600c0) = 0x000ad048 (stolen slot, see (c))
00060046 2b40 jmp @r0
00060048 0900 nop
```
   new bytes @0x60044: `1e d0 2b 40 09 00`

(b) STOLEN POOL SLOT @0x600c0 (4 bytes). WAS `00 00 00 34` (=0x34000000):
   new bytes @0x600c0: `48 d0 0a 00`   (= 0x000ad048, the cave entry)

(c) CAVE STUB @0xad048 (in the 0xad047/4025 B cave; 0xad048 is even + zero-filled):
```
0ad048 5284 mov.b @(0x2,r5),r0    ; r0 = record[2] (source id)   [r5 = param_2]
0ad04a f3e1 mov #-0xd,r1          ; r1 = 0xf3
0ad04c 1c61 extu.b r1,r1
0ad04e 1030 cmp/eq r1,r0
0ad050 018b bf 0xad056            ; not CarPlay -> skip the flip
0ad052 75e0 mov #0x75,r0          ; iPod id
0ad054 5280 mov.b r0,@(0x2,r5)    ; record[2] = 0x75   (in-place, display record only)
0ad056 636a mov r6,r10            ; -- displaced 0x60044 originals (verified == source) --
0ad058 5369 mov r5,r9
0ad05a 436b mov r4,r11
0ad05c 03d3 mov.l 0xad06c,r3      ; reconstruct r3 = 0x000ea4c0 (= orig *0x600bc, Ordinal_121 ptr)
0ad05e 04d4 mov.l 0xad070,r4      ; reconstruct r4 = 0x34000000 (the stolen part-0x34 const)
0ad060 04d0 mov.l 0xad074,r0      ; return address
0ad062 2b40 jmp @r0
0ad064 0900 nop
0ad066 0900 ; pad (2)             ; pad 0xad066..0xad06b to 4-align the literals
0ad068 0900 ; pad (2)
0ad06a 0900 ; pad (2)
0ad06c 00 00 00 00 -> .long 0x000ea4c0   (bytes: c0 a4 0e 00)
0ad070 .long 0x34000000                  (bytes: 00 00 00 34)
0ad074 .long 0x0006004e                  (bytes: 4e 00 06 00)   return to AV.exe 0x6004e
```
   code bytes @0xad048: `5284 f3e1 1c61 1030 018b 75e0 5280 636a 5369 436b 03d3 04d4 04d0 2b40 0900`
   + pad `0900 0900 0900` @0xad066, + literals `c0a40e00 00000034 4e000600` @0xad06c.
Return to 0x6004e is correct: it runs `mov.l @r3,r3` (deref Ordinal_121 ptr) then the open jsr
with r4=0x34000000 already set by the cave -> original behavior preserved, source byte flipped.

## E1 status: byte-authored & verified. Remaining = mechanical application:
  - Map each VA to its file offset in AV.exe within the NAVI image and write the bytes.
  - mef_repack.py --drop SYS_INF,LDA_INF + bump VER/VER_STR; flash per protocol below.

## Integration + flash protocol
1. Apply the cave-stub bytes at file offset for VA 0xad048 and the trampoline at 0x60044 inside
   the NAVI (WinCE) image; add the two literals. (AV.exe lives in the NAVI section.)
2. Rebuild: `mef_repack.py --drop SYS_INF,LDA_INF` (WinCE-only, no sub-CPU write) + bump
   VER/VER_STR (same length) per crv-mef-update-gate.
3. First flash: read SER_MSG.LOG to confirm acceptance; keep the factory SD card for rollback
   (crv-sd-swap-deployment). Verify CarPlay audio still works and the cluster shows an iPod
   context (then layer E2 for the actual text).

## Note
E1 alone makes the cluster expect iPod now-playing but sends no text yet; pair with E2.
Patch BOTH senders (also the Ordinal_879 path in FUN_00059b0a) if the single in-place flip
on the shared record does not drive the display (the record is shared, so one flip likely
suffices — confirm on first test).
