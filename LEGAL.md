# Legal and scope

## What this repository contains

Observations about how a head unit works: memory addresses, file-format fields, protocol
tables, state-machine behaviour, and original tools that operate on files **you already
own**. All of it is our own description of behaviour, written for interoperability,
repair and research on our own vehicles.

## What it will never contain

- **No firmware images.** Not `SwUpdate.mef`, not `NK.bin`, not extracted filesystems,
  not individual `.exe`/`.dll` files from the unit. These are copyrighted works of Honda
  and Mitsubishi Electric / Melco and are not ours to redistribute.
- **No patched or flashable packages.** A modified package is both a derivative work and
  a loaded gun: it lets a stranger flash a safety-related system with something they have
  not read. We ship the *tool* and a *hash*, so anyone reproducing the work starts from
  their own legally obtained firmware and can prove they did.
- **No bulk decompiler output.** Short excerpts appear where they are the subject of the
  commentary. Wholesale dumps of decompiled code do not.

Please do not open issues or pull requests asking for an image, and do not attach one.
They will be closed.

## Obtaining the firmware

You need your own copy of the update package for your own unit. The tools take its path
as an argument and never modify it in place. `baselines/SHA256.txt` lets you confirm your
copy matches the one these notes were written against.

## Safety

This work touches a **reversing camera** and the software that boots the unit. A mistake
can leave a vehicle with a non-functional head unit, or - worse - a reversing aid that
behaves differently from how the driver expects. Nothing here is tested to any automotive
standard. If you act on it, you are doing so on your own vehicle, at your own risk, and
you are responsible for verifying the result yourself before relying on it.

No warranty, express or implied. Not affiliated with or endorsed by Honda or Mitsubishi
Electric.
