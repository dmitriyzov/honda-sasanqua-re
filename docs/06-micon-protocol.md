# Micon protocol (main CPU ↔ sub-CPU)

Serial message protocol. Each `MiconMsg` class carries a 2-byte wire ID stored by its
constructor at `this+4` / `this+5`, which is how the mapping below was recovered:

```bash
python3 -I tools/micon/micon_msg_ids.py [name-substring]    # default "Camera"
```

`tools/ghidra/CtorClass.java` does the same inside Ghidra for all 643 `MiconMsgLib` classes.

## Conventions and groups

The wire ID is `{group, subid}`. Across every group: `Request*` = `0x80 | n` (the head unit
asks), `*Info` = `n` (the answer), `*Result` = `0x40 | n`. The sub-CPU's receive table is
described in [05-subcpu-v850.md](05-subcpu-v850.md).

| group | contents |
|---|---|
| `0x12` | vehicle info into the HU: `ShiftInfo`, `ILLInfo`, `CarTimeInfo` (`0x06`, poll `0x86`) |
| `0x21` | audio mode / status / ANC / premium amp |
| `0x22` | radio display data, `RadioTimeInfo` |
| `0x27` | USB: status, key commands, artwork (`0x10`/`0x11`/`0x12`, polls `0x90`/`0x91`/`0x92`; the HU asks, so art flows *into* the HU — not an iMID path) |
| `0x2f` | GA-Net slave network: slave/system info, status, key commands, generic data |
| `0x51` | system/vehicle: car speed, inside temperature, system time (`0x0b`, change `0xcb`), B-CAN send (`0x07`) / receive |

The cluster clock is **not** a MiconMsg to the iMID: the sub-CPU broadcasts it on B-CAN
(`0x16F97D54`, [notes/CLOCK-to-iMID-path.txt](notes/CLOCK-to-iMID-path.txt)).

## Camera messages

| Wire ID | Class |
|---|---|
| `0x3124` | `RearCameraCtrlInfo` |
| `0x3125` | `RearCameraStatusInfo` |
| `0x3126` | `RearCameraCtrlChgInfo` |
| `0x3127` | `RearCameraCtrlStatusInfo` |
| `0x31a5` | `RequestRearCameraStatus` |
| `0x31a7` | `RequestRearCameraCtrlStatus` |
| `0x3a3a` | `DGBoxCameraDispStatusInfo` |
| `0x3a80` | `RequestDGBoxCameraDispStatus` |
| `0x5301` | `CameraPowerViewModeInfo` |
| `0x5302` | `CameraConnectConfigChangeInfo` |
| `0x5303` | `CameraMVCStatusInfo` |
| `0x5304` | `CameraLWCSWOperationInfo` |
| `0x5353` | `CameraConnectInfo` |
| `0x5381` | `RequestCameraPowerViewMode` |
| `0x5383` | `RequestCameraMVCStatusInfo` |
| `0x53c1` | `CameraPowerViewModeCtrlInfo` |
| `0x6003` | `CheckRearCameraCtrlInfo` |
| `0x6807` | `LETDiagCameraDispStatusInfo` |
| `0x6888` | `LETDiagRequestCameraDispStatus` |
| `0x6889` | `LETDiagRequestCameraChangeDisp` |

## Direction matters

`RearCameraCtrlInfo` (`0x3124`, `MiconMsgLib` ord 903) is imported by **no module** in the
image. The head unit only *reads* `RearCameraCtrlChgInfo` / `StatusInfo` (ord 902/904) and
queries ord 1136. Rear-camera supply and enable therefore live in the **sub-CPU**; the head
unit is a consumer.

The only outbound camera command from the head unit is `CameraPowerViewModeCtrlInfo`
(`0x53C1`, ord 614). See [08-camera.md](08-camera.md) for what its fields do and do not
prove.

`0x5353 CameraConnectInfo` appears **nowhere** in the sub-CPU image and its constructor is
imported by no head-unit module, so `CAMERA_ADPT` is not carried by that message in this
build.
