# Safety and recovery

Read before flashing anything.

**Rule: dump the internal SD card before any flash.** Evan Horsley (who has bricked and
recovered a unit of this family) warns that MEF updates "can be somewhat flaky", and that a
failed update can leave the unit stuck "updating", which is "impossible really" to get out of
without an SD dump (relayed by the owner, 2026-12-18). His bricks were cross-model installs
that replaced the updater, which our packages do not do (same model, `LDA_INF` and `SYS_INF`
dropped). So his failure mode does not apply directly, but recovery from a failed write on this
unit is untested. Background: [notes/SD-Backup-Reality-Check.txt](notes/SD-Backup-Reality-Check.txt).

## What can actually go wrong

The patch is rarely the risk. The **write** is.

| Operation | Risk | Recoverable? |
|---|---|---|
| NAVI / SSI / DATA → internal SD | Software fault in a user-space app | Yes — updater is untouched in NOR |
| LDA → NOR | The updater replacing **itself** | Has `Failsafe()` + A/B, but this is the scary one |
| SYS → V850 over serial | Sub-CPU left with a partial image | Hardest. Its bootloader is not in these files |
| Power loss mid-write | Anything above, truncated | Depends which section was in flight |

Dropping `SYS_INF` and `LDA_INF` from the package removes rows 2 and 3 entirely. See
[03-update-process.md](03-update-process.md).

## The rollback that actually works

**The stock payload, re-flashed over USB with a higher version number.** The updater
(`LoadingApp.exe`) has no version check, but the prompt in `Diag.exe` refuses a package whose
version is the same as or older than the installed one, with no dialog
([14-update-detection.md](14-update-detection.md)). So once a test package is installed,
the unmodified stock `SwUpdate.mef` (`014E`) is refused; the rollback must carry a strictly
higher version than the test package. Current pair: `SwUpdate-cam5120-stalefix-v0150.mef`
and `SwUpdate-STOCK-rollback-v0151.mef` (stock payload, SYS and LDA dropped); for the silver
theme, `SwUpdate-silver-v0152.mef` and `SwUpdate-STOCK-rollback-v0153.mef`. Re-bump the
rollback whenever a test package reaches its version. Put it on a second USB stick *before*
flashing anything, not after. Keep the original stock file too, verified against
`baselines/SHA256.txt`, as the source for any re-bump. Check any package with
`tools/mef/mef_audit.py` before copying it to a stick.

This works because `LoadingApp.exe` lives in NOR and runs pre-OS. If your package never
writes NOR, the recovery mechanism cannot be damaged by the thing you are doing.

**The one case this does not cover:** a NAVI image that installs but does not boot. The USB
prompt that starts a rollback lives in `Diag.exe`, inside NAVI. Whether the NOR boot loader
falls back to the updater when the OS fails is not in our files (`LoadingApp` takes its
`loading_kflg` hand-off from a service it does not contain). So keep NAVI changes minimal
and make every integrity value right: NAVI's internal image checksum (`~` sum of 32-bit
words at NAVI+4) is the one a boot loader would check. `mef_repack.py` sets it and
`mef_audit.py` verifies it.

## The SD dump: required, but not a rollback by itself

**A dump of the internal SD card** is the last-resort recovery. Evan recovered his bricked unit
from an SD capture plus a patched updater that cleared the update-mode records in NOR, and he
reports that a full image written to a different card boots (the unit checks the card's
contents, not its ID). It is not a one-step rollback, because the published tooling
([honda-sd-card-tools](https://github.com/evy0311/honda-sd-card-tools)) has dump, CID,
block-count, CRC32, unlock, set-password and clear-password commands — and **no
write-image-back command**. Restore is not documented. Worse:

- Read failures are **silently zero-filled** to preserve alignment, so a dump can look
  complete and not be.
- `CMD42` password operations "can permanently lock SD cards if misused". The backup can
  brick the thing you were backing up.

When you dump, use **unlock and raw-read only**. Never the set/clear password commands.

*(There is a genuine swap-a-spare-card deployment route — patch an image, write it to a
separate card, keep the factory card as the rollback. It gives the best rollback of all,
but requires pulling and opening the head unit. It is a different trade, not a backup.)*

## Before you flash

1. **Dump the internal SD card** (unlock + raw-read only) and verify the image
2. If possible, find the debug serial port first and watch the update on it
   ([notes/Debug-Output-KITL-and-Serial.txt](notes/Debug-Output-KITL-and-Serial.txt))
3. Verify your stock package against `baselines/SHA256.txt`
4. Put the **rollback** package on a separate USB stick, labelled
5. Confirm stable power for the whole write — ~197 MiB for a SYS+LDA-dropped package
6. Know what you will look for afterwards, and write it down before you start

## Failure modes seen in the wild

From [Evan Horsley's write-up](https://evanhorsley.com/blog/2026/10/26/dumping-the-civic-headunits-internal-flash/)
on a very similar unit: boot loops, broken touch interaction, and "an updater that
eventually complains about reading a CD-ROM". That last one is worth recognising — the
updater's state machine is literally `disc_*` and supports both CD and USB sources, so a
USB-source failure plausibly degrades into a CD-ROM complaint.

## A word about the camera specifically

This is a **reversing aid**. A longer exit delay is not free: it changes what the driver
sees at a moment when they are relying on it. Keep an auto-dismiss, never set an absurd
delay, and test deliberately and stationary before trusting it in traffic.
