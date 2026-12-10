# Patch: backup-camera exit delay

**Problem.** Shifting D↔R while parking makes the screen flick in and out of camera mode.

**Finding.** The hold after reverse ends is **300 ms**, a code constant built inline in
`UIDisplay_SwitchStateRearDeleyHONDA::onEntry` (`HMIManager.exe` VA `0x178a18`):

```
0x178a40  e54b  mov   #75,r5
0x178a48  4508  shll2 r5        ; 75 << 2 = 300 ms
```

**Patch.** Keep both instructions, re-scale the immediate: `mov #imm,r5 ; shll8 r5`
→ `imm * 256 ms`. Two bytes. No code moves, no pool edits.

```bash
python3 -I camera_exitdelay_patch.py <SwUpdate.mef|HMIManager.exe> --verify
python3 -I camera_exitdelay_patch.py <file> --ms 2048 --out <copy>
python3 -I camera_exitdelay_patch.py <file> --restore --out <copy>   # back to 300 ms
```

It anchors on 96 bytes of `onEntry` rather than a file offset, so it works on both the
standalone exe and the full package.

## Building a package

```bash
python3 -I camera_exitdelay_patch.py SwUpdate.mef --ms 2048 --out w1.mef
python3 -I ../../tools/mef/mef_drop_sections.py w1.mef w2.mef SYS_INF LDA_INF
python3 -I ../../tools/mef/mef_repack.py        w2.mef w3.mef
python3 -I ../../tools/mef/mef_sync_bintoc.py   w3.mef w4.mef
python3 -I ../../tools/mef/mef_repack.py        w4.mef SwUpdate-cam2048.mef
```

Dropping `SYS_INF` and `LDA_INF` keeps the V850 sub-CPU and the updater itself out of the
write entirely. See [../../docs/03-update-process.md](../../docs/03-update-process.md).

Expected result — **139 bytes differ from stock, only two outside the 4 KiB header**:

```
0x0323ac40  4b -> 08    mov #75,r5  ->  mov #8,r5
0x0323ac48  08 -> 18    shll2 r5    ->  shll8 r5      = 2048 ms
```

Full build record, including every header byte that changes:
[BUILD-NOTES.txt](BUILD-NOTES.txt).

## The stale timer (fixed in the 0150 package)

Stock `RearDeley`'s `onExit` is the bare `rts` at `0x11014`, so nothing cancels a running
timer when the state is left, and `vt30` calls `changeState(14, force=1)`, which bypasses
the same-state early-out. R → D → R inside the hold therefore leaves a pending exit that
fires anyway and drops the camera **while still in reverse**. Invisible at 300 ms; routine
at 5 s.

The fix is one more 4-byte change: vtable slot 2 (`.rdata` dword at `0x7397ac`, MEF offset
`0x37FB9AC`) `14 10 01 00` → `ec 72 17 00`, pointing `onExit` at the existing timer-stop
helper `0x1772ec` (`camera_exitdelay_patch.py --fix-stale-timer`). Verified statically and
built into the 0150 package; not yet tested on the car, so test stationary first. See
[../../docs/08-camera.md](../../docs/08-camera.md).

## Test protocol

Stationary, somewhere safe:

1. **R → D, watch the whole hold.** The picture should stay live for the full ~5 s, then
   exit cleanly: the sub-CPU keeps camera power on for 5 minutes after reverse ends. A black
   picture part-way would mean the supply is switched somewhere the code does not show.
2. **R → D → back to R within ~1 s, then stay in R for 10 s.** The camera must stay up the
   whole time. If it drops up to ~5 s later while still in reverse, the stale-timer fix is
   not working: flash the rollback before driving.
3. **R → D, wait out the full hold.** The display should leave the camera after ~5 s, as in 1.

Test package: `SwUpdate-cam5120-stalefix-v0150.mef` — 5120 ms **and** the stale-timer fix,
eight payload bytes, passes `tools/mef/mef_audit.py`. Rollback: `SwUpdate-STOCK-rollback-v0151.mef`.
Build record: [BUILD-NOTES.txt](BUILD-NOTES.txt). Earlier packages (cam2048, cam5120-v014F)
have a stale NAVI image checksum and must not be flashed.

Read [../../docs/11-safety-and-recovery.md](../../docs/11-safety-and-recovery.md) first.
