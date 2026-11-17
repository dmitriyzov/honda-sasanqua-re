# Adding a user-facing setting

Can the camera exit delay be made adjustable from a menu, instead of baked into a flash?

**Short answer:** a simple on/off toggle is genuinely cheap. A numeric entry has one
promising lead. A brand-new menu row is weeks of work. Status of everything below:
**inferred from RTTI and export tables** — none of it has been traced through code yet.

## What the UI is made of

One generated C++ class per screen, 150–190 virtuals each. Class names carry the authoring
path, with `_2f` encoding `/` and a `_cs` / `_tc` suffix (screen / transition):

```
Screen/Camera/RearCameraSetting_cs       vt=0x83dc1c  188 methods
Screen/Camera/RearCameraSettingFill_cs   vt=0x83df14  150 methods
Screen/Camera/CameraSetting_cs           vt=0x85f0d4  177 methods
Screen/Camera/CTASetting_cs              vt=0x85eba4  180 methods
ScreenTransition/CameraSetting_tc        vt=0x7baa54  135 methods
UICamera_Setting                         vt=0x73bcd4    4 methods
UICamera_SettingHONDA                    vt=0x73be34    6 methods
```

**A rear-camera settings screen already exists.** That is the single most important fact
here — this is not a build-from-nothing problem.

Most list screens have a `*Fill_cs` companion with ~40 fewer methods, which looks like a
separate row-population step. If row population turns out to be data-driven, adding a row
is much cheaper than it otherwise would be. Unverified.

## Where settings are stored

`AppSettingLib.dll` — **988 exports, all by ordinal, zero named**. Already known to carry
camera configuration: `UICamera_Utility::vt47` (`0x157a28`) gates the HONDA camera path on
`AppSettingLib #126 == 1`.

Unknown: whether there is a generic get/set by ID or only per-ordinal accessors, and where
values actually persist (NOR? the registry hives in `Registry/*.hv`?).

## Where UI strings are NOT

**`.clp` files are not string resources.** They start `HEAD` / `DCELP` / `WB` / `data` and
are CELP-coded audio — voice prompts, with `E_` / `F_` / `S_` being English / French /
Spanish. Adding a menu label means finding the real string store, which has not been
located.

## The tiers

### Tier 0 — toggle, no new UI. Easy.

Hijack an existing persisted camera setting you do not use. Patch `onEntry` to read it via
its `AppSettingLib` ordinal and select 300 ms vs the long value.

- **Cost:** ~40–60 bytes of thunk in `.text` padding, plus one library call
- **No** new screen, string, resource or layout work
- **Downside:** the on-screen label lies. Toggling "Guidelines" would mean "long camera delay"
- Same patching technique already needed for the stale-timer fix in
  [08-camera.md](08-camera.md), so it rides along with work that has to happen anyway

### Tier 0.5 — the diagnostic menu. The interesting lead.

There is a whole `Screen/Diag/*` family, and one entry stands out:

```
Screen/Diag/TenKeyForCornerCameraViewNumber_cs   vt=0x82564c  189 methods
```

**A numeric ten-key entry screen that already exists for a camera value.** If it can be
repointed at a delay value, that gives arbitrary numeric entry — the "fancy" option — with
no new UI, no new strings, and a screen already reachable through the diagnostic menu.

Worth a few hours to find out what it reads and writes. If viable it is dramatically
cheaper than Tier 1.

Other diag screens in the same family, for orientation:
`GuidelineSettingMenu_cs`, `GuidelineCameraMenu_cs`, `CameraStatusCheck_cs`,
`CameraScreenCheck_cs`, `CornerCameraViewAdjustmentMenu_cs`.

### Tier 1 — a real new row on a settings screen. Hard, weeks.

Needs all of: the `*Fill_cs` row-population mechanism, the string store (unlocated), touch
and selection event routing, and layout geometry — across classes with ~190 virtuals and no
symbols beyond RTTI.

### Tier 2 — a whole new screen. Don't.

## Recommended order

1. Prove the delay itself on the car first. Everything here is pointless if the sub-CPU
   cuts `CAMERA_VCC` on its own timer.
2. Tier 0 toggle, bundled with the stale-timer `onExit` fix.
3. Investigate `TenKeyForCornerCameraViewNumber_cs` — timeboxed. If it is repointable, take
   the numeric route; if not, stop at the toggle.

## Open questions

- Where UI strings live (not `.clp`)
- Whether `AppSettingLib` has a generic setter or only per-ordinal accessors
- Where settings persist across power cycles
- Whether the ten-key screen is reachable on a trim with no corner camera
- Whether `*Fill_cs` row population is data-driven or hand-coded per screen
