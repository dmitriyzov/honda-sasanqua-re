# 14 — Update detection: why the USB prompt does or doesn't appear

Two independent gates decide whether a `SwUpdate.mef` on a USB stick gets installed.
They live in different binaries and were conflated in earlier notes.

## Gate 1 — the prompt (Diag.exe, running OS)

`Diag.exe` is the only module in the running OS that references `SwUpdate.mef`
(`HMIManager.exe` has only `'\\USB\\'`). The detector is
`UILoading_NaviAutoLoadingDetectorHONDA` on thread `NaviAutoLoadingThread`;
the conductor is `UILoading_MainLoadingConductorHONDA`
(src path at file offset 0x1c20c8).

Validation is `UILoading_AbilityConfigFileProgramHONDA`, with four checks whose
failure strings sit at 0x1c31c8–0x1c35e0:

| check | failure string |
|---|---|
| `CheckMarker`     | `Marker Error`  (header magic `HdNaApUp`) |
| `CheckMapYear`    | `MapYear Error` |
| `CheckAppVersion` | **`AppVersion SameError`** / `AppVersion OldError` |
| `CheckModel`      | `CarModel Error` |

**`AppVersion SameError` is the key finding: a package whose version equals the
installed version is rejected, and no prompt is shown.** Reflashing the same
version over itself is therefore NOT possible via the USB prompt path.

The header keys `Diag.exe` parses are at file offset 0x1ea1cc:
`HW`, `VER`, `VER_STR`, `MAP_VER`, `MAP`, `DST`, then the `*_INF` section names.
These match the ASCII key block in the MEF header at 0x08b5–0x0915 exactly.

`ForceUpdateFlag` (present in the MEF header at 0x064c) occurs **zero** times in
`Diag.exe`, in either encoding — it is not a prompt-side bypass.

`VER` exists in the header only as ASCII text; there is no LE/BE 16- or 32-bit
`0x014E` anywhere in the 4 KiB header. The constants at 0x234/0x238
(`efcdab89` / `67452301`) are signature magic, not version fields.

## Gate 2 — the installer (LoadingApp.exe, inside NK.bin / LDA)

Separately verified earlier: `LoadingApp.exe` has **no** version comparison
(zero `cmp/hi`, zero `cmp/gt` in both gate functions; no installed-version value
and no version-mismatch string). That finding stands, but it says nothing about
Gate 1 — `LoadingApp.exe` only runs *after* the user accepts the prompt.

`LoadingApp.exe` lives in `NK_extracted/fs/Windows/`, i.e. inside `NK.bin`,
which is the gzipped payload of the **LDA** section. Dropping `LDA_INF` from the
TOC therefore leaves the updater itself unwritten.

## Filesystem: exFAT is NOT excluded

An earlier hypothesis — that `USBHDProfile` in `MEF_extracted/Registry/default.hv`
binds only FAT32 and so an exFAT stick never mounts — is **wrong**. The hive
shows (UTF-16LE strings, offsets in `default.hv`):

```
0x61872  DefaultFileSystem = FATFS        (StorageManager default)
0x618c0  Detectors\                        0x618f0 FATFS
0x61912    ExportFSD = DetectVolume        0x6195a Dll = exfat.dll
0x62030  Profiles\SDMemory_Slot0           0x62104 FATFS   0x62126 EnableCache
0x62160  Profiles\USBHDProfile             0x62208 FATFS   0x6222a EnableCacheWarm
0x62408  EXFAT   0x62626 Dll = exfat.dll   0x6265a FriendlyName = exFAT FileSystem
0x626b4  FATFS   0x6289e Dll = exfat.dll   0x628d2 FriendlyName = FAT FileSystem
```

`FATFS` and `EXFAT` both load **the same `exfat.dll`** — the combined Windows CE
FAT/exFAT driver. The `FATFS` node under a profile is a per-FSD settings subkey
(`EnableCache`, etc.), not a whitelist. The sole registered detector is
`Detectors\FATFS` → `exfat.dll!DetectVolume`.

Also: **`USB20FD` appears in no firmware binary in either encoding.** The volume
label requirement in the widely-circulated gist is folklore (it is the stock
label on generic USB 2.0 sticks).

## Consequence for patch deployment

To install a patched package of the same base version, bump the header version so
it reads as newer. Use `tools/mef/mef_bump_version.py` (it locates all three fields, enforces
length preservation, and refuses a version that is not strictly higher), then
`mef_repack.py`:

| offset | stock | bumped |
|---|---|---|
| 0x02c4 | `1.E201.58` | `1.E201.59` | (binary-header display copy) |
| 0x08c6 | `VER=014E` | `VER=014F` |
| 0x08d0 | `VER_STR=1.E201.58` | `VER_STR=1.E201.59` |

The header checksum shifts by exactly 3 (`0xfffeb9c2` → `0xfffeb9bf`): three
characters each +1, which is a useful sanity check on the one's-complement model.

Each later test flash needs a strictly higher `VER` (`0150`, `0151`, …), since the
HU will by then report the previous one. Side benefit:
`Settings → System → Version` becomes positive confirmation the flash landed.
