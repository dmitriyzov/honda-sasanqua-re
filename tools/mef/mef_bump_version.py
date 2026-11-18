"""Bump the declared version in a SwUpdate.mef header.

WHY THIS IS NEEDED: Diag.exe refuses to show the update prompt for a package whose
version equals the installed one -- UILoading_AbilityConfigFileProgramHONDA::
CheckAppVersion emits "AppVersion SameError" (and "OldError" for older). So a
patched package of the same base version is silently ignored: no dialog, nothing.
See docs/14-update-detection.md.

Three ASCII fields in the 4 KiB header carry the version:
  0x02c4  <VER_STR>            fixed-width copy in the binary header area
  0x08c6  VER=<4 hex digits>   what CheckAppVersion compares
  0x08d0  VER_STR=<VER_STR>
All edits are LENGTH-PRESERVING; the tool refuses anything else, because a shift
would desync every section offset in the file.

Run mef_repack.py afterwards to fix the header checksum (it will move by exactly
the sum of the per-character deltas -- a handy sanity check).

Usage:
  python3 -I mef_bump_version.py in.mef --show
  python3 -I mef_bump_version.py in.mef out.mef --ver 014F --ver-str 1.E201.59
"""
import sys, re

HDR = 0x1000
RE_VER  = re.compile(rb'(?<=\n)VER=([0-9A-Fa-f]{4})\r')
RE_VSTR = re.compile(rb'(?<=\n)VER_STR=([\x20-\x7e]+?)\r')


def find_fields(b):
    """Locate the three version fields. Returns (ver, ver_str, disp_off)."""
    hdr = bytes(b[:HDR])
    mv, ms = RE_VER.search(hdr), RE_VSTR.search(hdr)
    if not mv:
        sys.exit("error: no 'VER=xxxx' line in header")
    if not ms:
        sys.exit("error: no 'VER_STR=' line in header")
    cur_vstr = ms.group(1)
    # the binary-header copy: same string, earlier in the header, not inside the
    # ASCII key block. Located by search so it survives header layout changes.
    disp = hdr.find(cur_vstr, 0, ms.start())
    return mv, ms, (disp if disp != -1 else None)


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__)
        return 1
    src = args[0]
    b = bytearray(open(src, 'rb').read())
    size_before = len(b)
    mv, ms, disp = find_fields(b)

    if '--show' in args or len(args) == 1:
        print(f"{src}")
        print(f"  VER=            {mv.group(1).decode()}   @ {mv.start(1):#06x}")
        print(f"  VER_STR=        {ms.group(1).decode()}   @ {ms.start(1):#06x}")
        print(f"  binary-hdr copy {'@ %#06x' % disp if disp is not None else 'NOT FOUND'}")
        return 0

    dst = args[1]
    if dst == src:
        sys.exit("refusing to patch in place; give a different output path")
    try:
        ver = args[args.index('--ver') + 1].encode()
        vstr = args[args.index('--ver-str') + 1].encode()
    except (ValueError, IndexError):
        sys.exit("need --ver <4 hex digits> and --ver-str <string>")

    old_ver, old_vstr = mv.group(1), ms.group(1)
    if len(ver) != len(old_ver):
        sys.exit(f"--ver must stay {len(old_ver)} chars (got {len(ver)})")
    if len(vstr) != len(old_vstr):
        sys.exit(f"--ver-str must stay {len(old_vstr)} chars "
                 f"('{old_vstr.decode()}'); got {len(vstr)}")
    if int(ver, 16) <= int(old_ver, 16):
        sys.exit(f"--ver {ver.decode()} is not greater than {old_ver.decode()} -- "
                 f"the HU would reject it as Same/OldError")

    edits = [(mv.start(1), old_ver, ver), (ms.start(1), old_vstr, vstr)]
    if disp is not None:
        edits.append((disp, old_vstr, vstr))
    for off, old, new in sorted(edits):
        assert bytes(b[off:off + len(old)]) == old
        b[off:off + len(new)] = new
        print(f"  {off:#06x}  {old.decode()} -> {new.decode()}")

    if len(b) != size_before:
        sys.exit("internal error: file size changed; refusing to write")
    open(dst, 'wb').write(b)
    print(f"wrote {dst} ({len(b)} bytes)")
    print("NEXT: python3 -I mef_repack.py "
          f"{dst} <final.mef>   # fixes header checksum")
    return 0


if __name__ == '__main__':
    sys.exit(main())
