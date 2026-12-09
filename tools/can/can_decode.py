#!/usr/bin/env python3
"""
Decode a Saleae digital CSV capture of a Honda CAN line (B_CAN = 125 kbit/s)
and hunt for Now-Playing text.

Written for the CR-V head-unit B_CAN investigation, which it answered: the 2015-16
CarPlay HU puts NO now-playing text on B_CAN (docs/notes/BCAN-RESULT-no-text-on-bcan.txt;
the text goes over GA-Net). Still the decoder for any B_CAN question, e.g. the HU's
clock message 0x16F97D54 (tools/can/hu_time_16f97d54.py).

PHYSICAL LAYER / WIRING
  B_CAN is 125 kbit/s => 8.0 us per bit. The decoder assumes a SINGLE-ENDED probe
  on CAN_L with the analyzer's own threshold: idle (recessive) reads HIGH, dominant
  reads LOW. That is how a cheap FX2/Saleae-Logic-1 clone sees CAN_L. Use --invert
  if you probed CAN_H (dominant swings up) or fed the line through an inverting
  buffer.

  !! A bare digital analyzer only reads CAN cleanly when the dominant level sits
     clearly below its fixed threshold. An unterminated node (HU on the bench with
     nothing else on the bus) over-swings and decodes fine -- but it is also
     DEGENERATE: with no peer to ACK, the node retransmits one frame forever and
     goes error-passive, so you capture a single repeating ID and no real traffic.
     On a properly TERMINATED in-car bus CAN_L only swings ~2.5V -> ~1.5V, and a
     fixed ~1.4-1.5V threshold clips it: you capture ~one 1-bit dominant sliver per
     frame and nothing decodes.
     The tell: "longest dominant run = 1 bit" in the PHY report below. Real frames
     always contain multi-bit dominant runs. That is the probe, NOT this tool.
     Fixes, cheapest first:
       (a) 3:1 RESISTIVE DIVIDER, free-ish and works with this analyzer:
           CAN_L --[10k]--+--[33k]-- GND(chassis) , probe the junction.
           Scales 2.5V/1.5V to 1.92V/1.15V, which straddles a 1.4-1.65V threshold
           with >=0.25V margin each side. Loads the bus with ~60 uA (harmless).
       (b) CHOSEN: SN65HVD230 transceiver breakout (~$3), probe its RXD. Use the
           SN65HVD230, NOT MCP2551/TJA1050 -- those are 5 V-logic parts whose RXD
           over-drives a 3.3 V analyzer input and an ESP32 GPIO. Tie D/TXD high
           through 1k-10k (a FLOATING D can glitch dominant and jam the car bus),
           Rs to GND, and desolder the board's 120 ohm termination (the car bus is
           already terminated). RXD needs no --invert.
       (c) USB-CAN dongle (CANable / candleLight) with SavvyCAN or can-utils.

METHOD
  1. Stream the CSV, keep only transitions of the chosen channel.
  2. Deglitch: drop any run shorter than 1/4 bit (the captures carry ~40 ns spikes
     that a naive decoder reads as bits).
  3. Reconstruct the bit stream by run-length: round(run_duration / bit_time) copies
     of the level. This measures each run independently, so it is immune to the
     phase drift that open-loop centre-sampling suffers over a 100+ bit frame.
     A parallel index lets every decoded frame carry a capture timestamp.
  4. At every recessive->dominant edge (SOF candidate) de-stuff (CAN inserts a
     complementary bit after 5 identical), parse SOF/ID/control/DLC/data/CRC, and
     verify CRC-15 (poly 0x4599). Accept only CRC-valid frames; advance past EOF.

FINDING THE TEXT (the point of the exercise)
  Play a CD whose track titles you know, capture across track changes, then:
    --crib "The Wheel"   search every ID's payload stream for known text, in ASCII
                         and UTF-16LE, including segmented variants that drop a
                         leading sequence/index byte from each frame.
    --ascii              per-ID printable-text hunt + per-byte-position analysis.
    --changes            timeline of which IDs' payloads changed and when. Correlate
                         these timestamps with the moment you pressed NEXT TRACK:
                         the carrying ID is the one that changes right then.
    --dump ID            print every frame of one ID with timestamps.

Usage:
  python3 -I can_decode.py <capture.csv> [options]
    --chan N        channel column index (1 = first data column). Default: busiest.
    --bit-us F      bit time in microseconds (8.0 = B_CAN 125k; 2.0 = F-CAN 500k).
    --invert        dominant is HIGH (probed CAN_H, or an inverting buffer).
    --loose         also keep frames whose CRC fails (rescues a marginal capture;
                    use only together with --crib, where a hit is still a hit).
    --ascii         hunt printable text per ID.
    --changes       per-ID payload-change timeline PLUS segmented-message
                    assembly (reassembles multi-frame text so a track change
                    shows as one line, not ten).
    --crib TEXT     search for known text (repeatable).
    --dump ID       hex-dump all frames of one ID (hex, e.g. 12f95954).
    --max-seconds F stop after F seconds of capture (quick looks at huge files).
"""
import sys, re
from collections import defaultdict, Counter

POLY = 0x4599


def load_transitions(path, chan, invert=False, max_t=None):
    """Stream the CSV, return transition times/levels for one channel column."""
    T, L, prev = [], [], None
    with open(path) as f:
        f.readline()  # header
        for line in f:
            parts = line.split(',', chan + 1)
            if len(parts) <= chan:
                continue
            try:
                lv = 1 if parts[chan].strip() == '1' else 0
                t = float(parts[0])
            except ValueError:
                continue
            if max_t is not None and t > max_t:
                break
            if invert:
                lv ^= 1
            if lv != prev:
                T.append(t); L.append(lv); prev = lv
    return T, L


def channel_names(path):
    with open(path) as f:
        return [h.strip() for h in f.readline().split(',')]


def busiest_channel(path, ncols=8):
    """Pick the channel column with the most transitions (likely the bus)."""
    prev = [None] * (ncols + 1)
    trans = [0] * (ncols + 1)
    with open(path) as f:
        f.readline()
        for line in f:
            p = line.rstrip('\n').split(',')
            for c in range(1, min(len(p), ncols + 1)):
                v = p[c].strip()
                if v != prev[c]:
                    if prev[c] is not None:
                        trans[c] += 1
                    prev[c] = v
    best = max(range(1, ncols + 1), key=lambda c: trans[c])
    return best, trans


def deglitch_to_bits(T, L, bit, minw):
    """Deglitch, expand to a bit stream, and return (bits, run_bitidx, run_time).

    run_bitidx[i] / run_time[i] let us map any bit index back to capture time.
    """
    runs = []
    for i in range(len(T)):
        en = T[i + 1] if i + 1 < len(T) else T[i] + bit
        runs.append([L[i], en - T[i], T[i]])
    clean = []
    for lv, d, t0 in runs:
        if d < minw and clean:
            clean[-1][1] += d
        elif clean and clean[-1][0] == lv:
            clean[-1][1] += d
        else:
            clean.append([lv, d, t0])
    merged = []
    for lv, d, t0 in clean:
        if merged and merged[-1][0] == lv:
            merged[-1][1] += d
        else:
            merged.append([lv, d, t0])
    bits = bytearray()
    run_bitidx, run_time = [], []
    for lv, d, t0 in merged:
        k = max(1, int(round(d / bit)))
        run_bitidx.append(len(bits)); run_time.append(t0)
        bits.extend(bytes([lv]) * k)
    return bits, run_bitidx, run_time, merged


def phy_report(bits, merged, bit):
    """Print the physical-layer sanity check that names the clipping failure."""
    n = len(bits)
    dom = sum(1 for x in bits if x == 0)
    dom_runs = [int(round(d / bit)) for lv, d, _ in merged if lv == 0]
    longest = max(dom_runs) if dom_runs else 0
    print(f"{n} bits ({n * bit:.1f}s), dominant {100 * dom / max(1, n):.3f}%, "
          f"{len(dom_runs)} dominant runs, longest dominant run = {longest} bit(s)")
    if longest <= 1:
        print("  !! PHY FAULT: longest dominant run is 1 bit. Real CAN frames always")
        print("     contain multi-bit dominant runs, so the probe threshold is clipping")
        print("     a terminated bus. Add the 3:1 divider (10k/33k) or a transceiver;")
        print("     see the header. Decoding below will be empty and that is expected.")
    return longest


def crc15(bits):
    c = 0
    for x in bits:
        inb = x ^ ((c >> 14) & 1)
        c = (c << 1) & 0x7fff
        if inb:
            c ^= POLY
    return c


def frame_at(bits, i):
    """De-stuff from SOF at index i and parse one CAN frame. Returns tuple or None."""
    N = len(bits)
    out, raw, run, last, j = [], [], 0, -1, i
    while j < N and len(out) < 140:
        v = bits[j]
        if run == 5:            # stuff bit: discard
            run = 1; last = v; j += 1; continue
        out.append(v); raw.append(j)
        if v == last:
            run += 1
        else:
            run = 1; last = v
        j += 1
    b = out
    if len(b) < 35 or b[0] != 0:
        return None
    p = 1
    base = 0
    for _ in range(11):
        base = (base << 1) | b[p]; p += 1
    p += 1                       # SRR / RTR (std)
    ide = b[p]; p += 1
    if ide == 1:
        ext = 0
        for _ in range(18):
            ext = (ext << 1) | b[p]; p += 1
        p += 3                   # RTR, r1, r0
        idf = (base << 18) | ext
    else:
        p += 1                   # r0
        idf = base
    dlc = 0
    for _ in range(4):
        dlc = (dlc << 1) | b[p]; p += 1
    n = min(dlc, 8)
    data = []
    for _ in range(n):
        by = 0
        for _ in range(8):
            if p >= len(b):
                return None
            by = (by << 1) | b[p]; p += 1
        data.append(by)
    if p + 15 > len(b):
        return None
    crc = 0
    for _ in range(15):
        crc = (crc << 1) | b[p]; p += 1
    ok = crc15(b[:p - 15]) == crc
    raw_end = raw[p - 1] + 1 if p - 1 < len(raw) else j
    return (idf, ide, dlc, data, ok, raw_end)


def bit_time(idx, run_bitidx, run_time, bit):
    """Map a bit index back to a capture timestamp."""
    import bisect
    k = bisect.bisect_right(run_bitidx, idx) - 1
    if k < 0:
        return run_time[0] if run_time else 0.0
    return run_time[k] + (idx - run_bitidx[k]) * bit


def decode(bits, run_bitidx, run_time, bit, loose=False):
    """Return [(t, id, ide, dlc, data)] for every CRC-valid frame.

    loose=True also accepts structurally-plausible frames whose CRC fails. Those
    are unreliable individually, but a --crib hit inside one is still a real hit,
    so loose mode rescues a marginal capture.
    """
    frames = []
    i, N = 1, len(bits)
    while i < N:
        if bits[i] == 0 and bits[i - 1] == 1:
            r = frame_at(bits, i)
            if r and (r[4] or (loose and r[2] > 0)):
                t = bit_time(i, run_bitidx, run_time, bit)
                frames.append((t, r[0], r[1], r[2], bytes(r[3])))
                i = r[5] + 9     # skip CRC delim + ACK + EOF
            else:
                i += 1
        else:
            i += 1
    return frames


def printable(b):
    return ''.join(chr(c) if 32 <= c < 127 else '.' for c in b)


def seg_variants(payloads):
    """Concatenations to search: whole frames, and with 1 or 2 leading bytes
    dropped (Honda multi-frame text usually leads with a sequence/index byte)."""
    return {
        'raw': b''.join(payloads),
        'drop1': b''.join(p[1:] for p in payloads),
        'drop2': b''.join(p[2:] for p in payloads),
    }


def crib_search(byid, cribs):
    print("\nCRIB SEARCH (known text -> which ID carries it):")
    hit = False
    for crib in cribs:
        # Non-Latin titles are real here (a Cyrillic track was used in the
        # 2026-12-05 capture), so UTF-8 and UTF-16BE must be searched too --
        # latin-1 would silently mangle them into '?' and never match.
        forms = []
        for name, enc in (('ascii', 'latin-1'), ('utf8', 'utf-8'),
                          ('utf16le', 'utf-16-le'), ('utf16be', 'utf-16-be')):
            try:
                forms.append((name, crib.encode(enc)))
            except UnicodeEncodeError:
                pass
        try:
            forms.append(('ascii-upper', crib.upper().encode('latin-1')))
        except UnicodeEncodeError:
            pass
        forms = [(n, b) for n, b in forms if len(b) >= 3]
        for idf, recs in sorted(byid.items(), key=lambda kv: -len(kv[1])):
            payloads = [d for _, d in recs]
            for vname, blob in seg_variants(payloads).items():
                for fname, needle in forms:
                    if len(needle) >= 3 and needle in blob:
                        off = blob.find(needle)
                        hit = True
                        print(f"  HIT  crib={crib!r} as {fname} in ID {idf:08x} "
                              f"({vname} stream) at byte {off}")
                        lo = max(0, off - 24)
                        print(f"       context: {printable(blob[lo:off + len(needle) + 24])}")
        # also search the whole-capture stream, in case the ID split is wrong
    if not hit:
        print("  no crib hit in any ID (any of raw/drop1/drop2, ascii/utf16le)")
    return hit


def ascii_hunt(byid):
    print("\nASCII hunt (per-ID payload concatenation + per-byte-position):")
    hit_any = False
    for idf, recs in sorted(byid.items(), key=lambda kv: -len(kv[1])):
        payloads = [d for _, d in recs]
        for vname, blob in seg_variants(payloads).items():
            if len(blob) < 24:
                continue
            pr = sum(1 for ch in blob if 32 <= ch < 127) / len(blob)
            if pr > 0.35:
                hit_any = True
                print(f"  {idf:08x} [{vname}] printable={pr:.2f}: {printable(blob[:160])}")
        # per-byte-position printable ratio reveals a text field inside a frame
        width = max(len(p) for p in payloads)
        cols = []
        for c in range(width):
            vals = [p[c] for p in payloads if len(p) > c]
            pr = sum(1 for v in vals if 32 <= v < 127) / max(1, len(vals))
            cols.append(pr)
        if any(p > 0.8 for p in cols):
            hit_any = True
            print(f"  {idf:08x} byte-position printable ratios: "
                  f"{[f'{p:.2f}' for p in cols]}")
    if not hit_any:
        print("  (no ASCII-dense payloads)")


def assemble_report(byid, limit=10):
    """Reassemble multi-frame text for IDs whose first byte is a sequence counter.

    This is the payoff view. A segmented-text ID changes payload on EVERY frame
    (the sequence byte differs), which drowns the raw change timeline. Grouping
    frames into cycles and dropping the counter recovers the actual message, so a
    track change shows up as ONE line instead of ten.
    """
    print("\nSEGMENTED-MESSAGE ASSEMBLY (IDs whose byte 0 looks like a sequence "
          "counter):")
    found = False
    for idf, recs in sorted(byid.items(), key=lambda kv: -len(kv[1])):
        recs = [(t, d) for t, d in recs if d]
        if len(recs) < 4:
            continue
        seqs = [d[0] for _, d in recs]
        if len(set(seqs)) < 3:
            continue
        # a counter must go back down at least once (it wraps per message)
        if not any(seqs[i] <= seqs[i - 1] for i in range(1, len(seqs))):
            continue
        msgs, cur, t0 = [], [], None
        for t, d in recs:
            if cur and d[0] <= cur[-1][0]:
                msgs.append((t0, b''.join(x[1:] for x in cur)))
                cur, t0 = [], None
            if t0 is None:
                t0 = t
            cur.append(d)
        if cur:
            msgs.append((t0, b''.join(x[1:] for x in cur)))
        if len(msgs) < 2:
            continue
        distinct = len({m for _, m in msgs})
        found = True
        print(f"  {idf:08x}: {len(msgs)} assembled messages, {distinct} distinct")
        prev, shown = None, 0
        for t, m in msgs:
            if m != prev:
                pr = sum(1 for c in m if 32 <= c < 127) / max(1, len(m))
                print(f"      t={t:8.3f}s  [{len(m):3d}B printable={pr:.2f}]  "
                      f"{printable(m)[:88]}")
                prev = m
                shown += 1
                if shown >= limit:
                    print(f"      ... ({distinct - shown} more distinct)")
                    break
    if not found:
        print("  (no ID has a sequence-counter-looking first byte)")


def changes_report(byid, limit=12):
    print("\nPAYLOAD-CHANGE TIMELINE (correlate with when you changed track):")
    rows = []
    for idf, recs in byid.items():
        ch = []
        prev = None
        for t, d in recs:
            if prev is not None and d != prev:
                ch.append((t, prev, d))
            prev = d
        rows.append((len(ch), idf, ch, len(recs)))
    rows.sort(reverse=True)
    for nch, idf, ch, n in rows:
        if nch == 0:
            continue
        print(f"  {idf:08x}  n={n} frames, {nch} changes")
        for t, a, b in ch[:limit]:
            print(f"      t={t:8.3f}s  {a.hex()} -> {b.hex()}   {printable(b)}")
        if nch > limit:
            print(f"      ... {nch - limit} more")
    if not any(r[0] for r in rows):
        print("  (no ID ever changed payload -- static bus, or degenerate capture)")


CAN_ERR_FLAG = 0x20000000
CAN_ID_MASK = 0x1FFFFFFF

# candump -L  :  (1764012345.678901) can0 12F95954#F000000000000000
RE_LOG = re.compile(
    r'^\((\d+(?:\.\d+)?)\)\s+(\S+)\s+([0-9A-Fa-f]+)#(.*?)\s*$')
# candump      :    can0  12F95954   [8]  F0 00 00 00 00 00 00 00
RE_PLAIN = re.compile(
    r'^\s*(?:\((\d+(?:\.\d+)?)\)\s+)?(\S+)\s+([0-9A-Fa-f]+)\s+'
    r'\[(\d+)\]\s*(.*?)\s*$')


def _parse_hashdata(d):
    """Parse the part after '#' in candump log format. Returns (data, kind)."""
    if d.startswith('#'):                 # CAN FD: ##<flags><hex>
        body = d[1:]
        return bytes.fromhex(body[1:]) if len(body) > 1 else b'', 'fd'
    if d[:1] in ('R', 'r'):               # remote request, no payload
        return b'', 'rtr'
    d = d.replace(' ', '')
    if len(d) % 2:
        d = d[:-1]
    try:
        return bytes.fromhex(d), 'data'
    except ValueError:
        return b'', 'bad'


def is_candump(path):
    """True if the file looks like candump output rather than a Saleae CSV."""
    with open(path, errors='replace') as f:
        for _ in range(40):
            line = f.readline()
            if not line:
                break
            if line.startswith('Time[') or line.lower().startswith('time'):
                return False
            if RE_LOG.match(line) or RE_PLAIN.match(line):
                return True
    return False


def load_candump(path, max_seconds=None):
    """Read candump output. Returns (frames, n_error_frames, absolute_t0).

    frames is [(t, id, ide, dlc, data)] with t RELATIVE to the first frame --
    the Pi has no real-time clock, so absolute timestamps from an in-car capture
    (no network at boot) are meaningless while relative ones are exact.
    """
    frames, nerr, t0 = [], 0, None
    seq = 0
    with open(path, errors='replace') as f:
        for line in f:
            m = RE_LOG.match(line)
            if m:
                ts, _iface, idhex, rest = m.groups()
                data, kind = _parse_hashdata(rest)
                dlc = len(data)
            else:
                m = RE_PLAIN.match(line)
                if not m:
                    continue
                ts, _iface, idhex, dlcs, rest = m.groups()
                data, kind = _parse_hashdata(rest.replace(' ', ''))
                dlc = int(dlcs)
            raw = int(idhex, 16)
            if len(idhex) >= 8 and (raw & CAN_ERR_FLAG):
                nerr += 1
                continue
            idf = raw & CAN_ID_MASK
            ide = 1 if len(idhex) == 8 else 0
            if ts is None:
                t = seq * 0.001          # no timestamps: synthesise an order
                seq += 1
            else:
                t = float(ts)
                if t0 is None:
                    t0 = t
                t -= t0
            if max_seconds is not None and t > max_seconds:
                break
            frames.append((t, idf, ide, dlc, data))
    return frames, nerr, t0


def analyse(frames, dump, do_changes, do_ascii, cribs, degenerate_check=True):
    """Per-ID inventory plus the optional hunts. Shared by both input paths."""
    byid = defaultdict(list)
    for t, idf, ide, dlc, data in frames:
        byid[idf].append((t, data))
    print(f"distinct IDs = {len(byid)}")
    for idf, recs in sorted(byid.items(), key=lambda kv: -len(kv[1])):
        dlcs = Counter(len(d) for _, d in recs)
        datc = Counter(d.hex() for _, d in recs)
        tag = 'ext' if idf > 0x7ff else 'std'
        print(f"  {idf:08x} ({tag}) n={len(recs):6d} dlc={dict(dlcs)} "
              f"distinct={len(datc)} top={datc.most_common(2)}")
    if byid and degenerate_check:
        varying = sum(1 for recs in byid.values()
                      if len({d for _, d in recs}) > 1)
        if len(byid) <= 5 and varying == 0:
            print("  !! DEGENERATE CAPTURE: few IDs and not one of them ever changes its")
            print("     payload. That is the signature of a node with NO PEER on the bus:")
            print("     nothing ACKs its frames, so it retransmits one message forever and")
            print("     goes error-passive. You cannot sniff an isolated CAN transmitter.")
            print("     Capture with the HU connected to the real in-car bus instead.")
    if byid and len(byid) <= 5:
        print("  (note: a real in-car B_CAN segment carries DOZENS of IDs. A handful "
              "means\n   the tap or the bitrate is wrong, or the HU is off the bus.)")
    if dump is not None:
        print(f"\nDUMP of ID {dump:08x}:")
        for t, d in byid.get(dump, []):
            print(f"  t={t:8.3f}s  {d.hex():16s}  {printable(d)}")
    if do_changes:
        changes_report(byid)
        assemble_report(byid)
    if do_ascii:
        ascii_hunt(byid)
    if cribs:
        crib_search(byid, cribs)


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__); return
    path = args[0]
    chan = None
    bit = 8.0e-6
    do_ascii = do_changes = False
    invert = False
    loose = False
    cribs = []
    dump = None
    max_t = None
    k = 1
    while k < len(args):
        a = args[k]
        if a == '--chan':
            chan = int(args[k + 1]); k += 2
        elif a == '--bit-us':
            bit = float(args[k + 1]) * 1e-6; k += 2
        elif a == '--ascii':
            do_ascii = True; k += 1
        elif a == '--changes':
            do_changes = True; k += 1
        elif a == '--invert':
            invert = True; k += 1
        elif a == '--loose':
            loose = True; k += 1
        elif a == '--crib':
            cribs.append(args[k + 1]); k += 2
        elif a == '--dump':
            dump = int(args[k + 1], 16); k += 2
        elif a == '--max-seconds':
            max_t = float(args[k + 1]); k += 2
        else:
            k += 1
    # --- candump log (Pi + USB-CAN dongle) takes a completely different path:
    #     the dongle already decoded CAN in hardware, so there is no bit stream,
    #     no threshold problem and no PHY report. Straight to the analysis. ---
    if is_candump(path):
        frames, nerr, abs_t0 = load_candump(path, max_t)
        if not frames:
            print("candump log parsed but contained no frames"); return
        span = frames[-1][0] - frames[0][0]
        print(f"candump log: {len(frames)} frames over {span:.1f}s "
              f"({len(frames) / max(span, 1e-9):.0f}/s)")
        if abs_t0:
            print(f"  (timestamps shown RELATIVE to the first frame. The Pi has no "
                  f"real-time clock,\n   so an in-car absolute start time of "
                  f"{abs_t0:.0f} is probably wrong -- relative is exact.)")
        if nerr:
            print(f"  !! {nerr} ERROR FRAMES in this log. A healthy listen-only capture")
            print("     has ZERO. Two causes, both worth fixing before trusting anything:")
            print("     1. BITRATE MISMATCH -- B_CAN is 125000. A controller at the wrong")
            print("        bitrate misreads every frame AND transmits error frames onto")
            print("        the car's bus, which can disturb it.")
            print("     2. The interface was NOT in listen-only mode (listen-only never")
            print("        emits error frames). Re-run with 'listen-only on'.")
        analyse(frames, dump, do_changes, do_ascii, cribs, degenerate_check=False)
        return

    names = channel_names(path)
    if chan is None:
        chan, trans = busiest_channel(path)
        print(f"auto channel = column {chan} (transitions per col: {trans[1:]})")
    cname = names[chan] if chan < len(names) else f'col{chan}'
    print(f"probing column {chan} ({cname}){', INVERTED' if invert else ''}, "
          f"bit = {bit * 1e6:.2f} us")
    T, L = load_transitions(path, chan, invert, max_t)
    if len(T) < 4:
        print(f"channel {chan}: only {len(T)} transitions -- idle/no signal"); return
    bits, run_bitidx, run_time, merged = deglitch_to_bits(T, L, bit, bit / 4)
    phy_report(bits, merged, bit)
    frames = decode(bits, run_bitidx, run_time, bit, loose)
    span = len(bits) * bit
    label = "frames (LOOSE: CRC not enforced)" if loose else "CRC-valid frames"
    print(f"{label} = {len(frames)}  ({len(frames) / max(span, 1e-9):.0f}/s)")
    analyse(frames, dump, do_changes, do_ascii, cribs)


if __name__ == '__main__':
    main()
