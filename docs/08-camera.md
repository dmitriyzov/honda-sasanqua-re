# Camera and display

Source notes: [notes/Camera-ExitDelay-Note.txt](notes/Camera-ExitDelay-Note.txt),
[notes/Camera-SubCPU-Trace.txt](notes/Camera-SubCPU-Trace.txt),
`Diag-Camera-Config-Decomp.txt` (raw decompile, kept offline: not published, see LEGAL.md)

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

**Fix (verified statically; built into the test package `SwUpdate-cam5120-stalefix-v0150.mef`, not flashed):** a single 4-byte change. Repoint
vtable slot 2 — the `.rdata` dword at `0x7397ac` (`HMIManager.exe` file offset `0x7297ac`,
`SwUpdate.mef` offset `0x37FB9AC`) — from `0x11014` to `0x1772ec`, an existing helper that
stops the state's timer at `+0x0c`. Two sibling states (`SwitchStatePowerControl` and
`…PowerControlHONDA`) already use it as their `onExit`. Bytes `14 10 01 00` → `ec 72 17 00`.
The timer library drops an expiry that was already queued when the timer is stopped, so
no race remains. Evidence for each assumption:
[notes/Camera-ExitDelay-Note.txt](notes/Camera-ExitDelay-Note.txt), section E.

`UICamera_ShiftPosition` (`0x180c50`) has **no debounce** — both constants at `0x73dd70`
and `0x73dd74` are zero.

**Where "in reverse" comes from:** the sub-CPU sends wire `0x1200`. Its value is 1 only when
input pin `0x52` is active, with a 20-sample debounce in the sub-CPU. The pin is G7 `BACK LT`
(INFERRED). Otherwise the value comes from a B-CAN field, which can only be 0 or 2. So the car's
CAN data cannot put the unit into camera mode, and 12 V on G7 should. Detail, plus how the unit
detects front, corner and multi-view cameras:
[notes/Front-Camera-and-Reverse-Trace.txt](notes/Front-Camera-and-Reverse-Trace.txt).

## Camera power vs. view mode

The unit's only outbound camera command is `CameraPowerViewModeCtrlInfo` (`MiconMsgLib`
ord 614, wire ID `0x53C1`), built in `UICamera_Utility::vt11` (`0x15682c`) with six setters.
`Diag.exe` at `0x000dc3f4` is an independent call site that writes **only ordinal 9934**,
with values 1/3/15 — which proves **9934 is the `CAMERA_BIT0`/`BIT1` view-mode select**.

**Leaving reverse does not cut camera power** (sub-CPU code MEASURED; which port pin is
`CAMERA_VCC` INFERRED). The rear-camera supply pin (logical pin `0x72`) is switched only by
the sub-CPU's camera task `0x11`. It goes off only at HU power-down, or when a 5-minute timer
(300000 ms) expires. That timer starts at power-up and whenever the HU requests power state
0; a power-0 request does not switch the pin off by itself. Nothing on these paths reads
`BACK_LT`. So a longer exit hold shows a live picture. Detail:
[notes/Camera-SubCPU-Trace.txt](notes/Camera-SubCPU-Trace.txt).

**Confirmed on the car:** the picture stays live for the whole stock 300 ms hold and does
not blank before the display leaves camera mode.

Nothing in the 13→12→14 path blanks the video surface: `NVideoSurface::Show`/`Hide` are
reachable only from `UIDisplay_PanelDrawControl` vt16/17/18, which that path never calls.
"Mute" in the state names is the **audio** mode manager.

## Open

That pin `0x72` is `CAMERA_VCC` is inferred from the code (it is reported alongside the rear
view mode, whose pins `0x69`/`0x6a` match `CAMERA_BIT0`/`BIT1`). A meter on `CAMERA_VCC`
while shifting out of R confirms it without flashing: it should stay at about 8 V. The 5 s
test package (`patches/camera-exit-delay/`) shows the same thing on screen.
