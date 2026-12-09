# Camera and display

Source notes: [notes/Camera-ExitDelay-Note.txt](notes/Camera-ExitDelay-Note.txt),
[notes/Camera-SubCPU-Trace.txt](notes/Camera-SubCPU-Trace.txt),
[notes/Diag-Camera-Config-Decomp.txt](notes/Diag-Camera-Config-Decomp.txt)

## The exit delay

When reverse ends, the camera picture is held for **300 ms** before the display switches
away. The value is a code constant, built inline in
`UIDisplay_SwitchStateRearDeleyHONDA::onEntry` (VA `0x178a18`):

```
0x178a40  e54b  mov   #75,r5
0x178a48  4508  shll2 r5        ; 75 << 2 = 300 ms
0x178a4a  430b  jsr   @r3       ; UI_Timer::UI_Timer(this, ms, 0)
```

Re-scaling to `shll8` gives `imm * 256 ms` in two bytes, with no code movement and no pool
edits. Tool: `patches/camera-exit-delay/camera_exitdelay_patch.py`.

## The exit is a rendezvous, not a timeout

Two conditions must both hold:

- the 300 ms timer expires → slot 27 (`0x178b48`), and
- the audio mode manager acks the mode → slot 20 (`0x178ae8`)

Both call the guard at slot 31 (`0x178978`): *timer stopped **and** `this->+0x10 == 9`*.
When it passes, slot 30 (`0x178940`) restores the display source and calls
`changeState(14, force=1)`.

## The stale-timer hazard — important before lengthening the delay

`RearDeley`'s `onExit` is vtable slot 2, which points at the **bare `rts` at `0x11014`**.
Nothing cancels a running timer when the state is left. `UIDisplay_StateTimer::onTimeout`
(`0x177294`) dispatches to the owner state without checking it is current, and `vt30` uses
`force=1`, which bypasses the same-state early-out in `UIDisplay_Switch::vt16` (`0x17c64c`).

**Consequence:** R → D → R inside the hold leaves a pending exit that fires anyway and drops
the camera *while still in reverse*. Invisible at 300 ms; routine at 5 s.

Proposed fix (designed, not yet built): repoint vtable slot 2 — the `.rdata` dword at
`0x7397ac` — at a ~20-byte thunk in `.text` padding doing
`r4 = this->+0x0c; if (r4) 0x1772a8(r4); rts`.

`UICamera_ShiftPosition` (`0x180c50`) has **no debounce** — both constants at `0x73dd70`
and `0x73dd74` are zero.

## Camera power vs. view mode

The unit's only outbound camera command is `CameraPowerViewModeCtrlInfo` (`MiconMsgLib`
ord 614, wire ID `0x53C1`), built in `UICamera_Utility::vt11` (`0x15682c`) with six setters.
`Diag.exe` at `0x000dc3f4` is an independent call site that writes **only ordinal 9934**,
with values 1/3/15 — which proves **9934 is the `CAMERA_BIT0`/`BIT1` view-mode select**.

Which setter (if any) carries `CAMERA_VCC` is **not established**, so whether the HU ever
cuts camera power is unknown. No field is ever written 0, but that does not show the supply
stays on — the field seen is the mode select, not the supply rail.

**Confirmed on the car:** the picture stays live for the whole 300 ms hold and does not
blank before the display leaves camera mode. That settles the display side empirically at
300 ms. It does **not** prove `CAMERA_VCC` survives a 5–7 s hold; the sub-CPU could hold
its own timer off `BACK_LT`.

Nothing in the 13→12→14 path blanks the video surface: `NVideoSurface::Show`/`Hide` are
reachable only from `UIDisplay_PanelDrawControl` vt16/17/18, which that path never calls.
"Mute" in the state names is the **audio** mode manager.

## Open

Whether the sub-CPU cuts `CAMERA_VCC` when `BACK_LT` drops. If it does, a longer hold shows
a dead picture after the first moments. The cheapest answer is the 2048 ms test package
(`patches/camera-exit-delay/`): if the picture stays live for ~2 s after leaving reverse,
power is not cut. A meter on `CAMERA_VCC` while shifting out of R answers it without
flashing. A static trace on the V850 is possible (the decompile is fixed; camera messages
are group `0x11` in the routing table, `gpio_set_pin` `0x88ca6` drives the pins —
[notes/Camera-SubCPU-Trace.txt](notes/Camera-SubCPU-Trace.txt)) but is not needed first.
