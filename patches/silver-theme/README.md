# Patch: silver theme in place of purple

The HU has five colour sets but offers four. The fifth (table columns `Gray` / `GrayImagePath`,
image suffix `_05`) is only shown during Siri / voice control. This patch makes the menu's
"Violet" row show it, and relabels the row **Silver** (English and French) / **Plata** (Spanish).

**Data only: no code changes.** `silver_theme_patch.py` parses `initDB.dat` the way `EBLib.dll`
does and copies column 4 over column 3 in the five tables the theme switch uses:

| Table | Cells changed |
|---|---|
| `Parts__CaptionPictureImageDBAnime` | 848 |
| `Parts__ColorVariationDBAnime` | 291 |
| `Parts__ButtonImageDBAnime` | 57 |
| `IndexColorDB` (text / line colours) | 37 |
| `Parts__ButtonBackgroundColor` | 0 (all columns equal in stock) |

## Known effects

- `P24_BG_METALIC` (preview thumbnail on the clock-type screen) has no silver image, so it stays
  purple. Copying the empty cell would have blanked it.
- Purple is no longer available, and the voice-control look no longer differs from the theme.
- "Violet" is one shared string; two other labels for the same colour read "Silver" too.
- The voice-command word lists were not touched: saying the colour by voice still means "violet".
- The saved setting is unchanged (3 = this row), so a unit already on Violet turns silver.

## Build

```bash
python3 -I silver_theme_patch.py SwUpdate.mef --out w1.mef
python3 -I ../../tools/mef/mef_drop_sections.py w1.mef w2.mef SYS_INF LDA_INF
python3 -I ../../tools/mef/mef_bump_version.py  w2.mef w3.mef --ver 0152 --ver-str 1.E201.62
python3 -I ../../tools/mef/mef_repack.py        w3.mef w4.mef
python3 -I ../../tools/mef/mef_sync_bintoc.py   w4.mef w5.mef
python3 -I ../../tools/mef/mef_repack.py        w5.mef SwUpdate-silver-v0152.mef
python3 -I ../../tools/mef/mef_audit.py SwUpdate.mef SwUpdate-silver-v0152.mef
```

Rollback: `SwUpdate-STOCK-rollback-v0153.mef` (stock payload, SYS and LDA dropped, higher version).

## Status: built and audited 2026-12-28, NOT flashed

Checked statically: every changed cell equals its silver neighbour, no byte outside those cells
and the two labels differs, no image that existed before is now missing, all checksums pass, and
the sub-CPU and updater sections are not in the package. `EBLib.dll`'s loader checks only a format
version, not a checksum. Not checked: how it looks on the unit.

Each package replaces the whole NAVI image, so this one does **not** include the camera exit-delay
patch, and installing it over 0150 would undo that patch. The two edits do not overlap, so one
package can carry both.

Read [../../docs/11-safety-and-recovery.md](../../docs/11-safety-and-recovery.md) first: no flash
without an SD dump.
