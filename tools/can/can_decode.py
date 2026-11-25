#!/usr/bin/env python3
"""
Decode a Saleae digital CSV capture of a Honda CAN line (B_CAN = 125 kbit/s).

Written for the CR-V head-unit B_CAN investigation: does the 2015-16 CarPlay HU
emit CD/USB now-playing as text on B_CAN that a bridge could read off the wire
(which would avoid a firmware patch)? This tool is the decoder for that question.

PHYSICAL LAYER / WIRING
  B_CAN is 125 kbit/s => 8.0 us per bit. The decoder assumes a SINGLE-ENDED probe
  on CAN_L with the analyzer's own threshold: idle (recessive) reads HIGH, dominant
  reads LOW. That is how a cheap FX2/Saleae-Logic-1 clone sees CAN_L.

  !! A bare digital analyzer only reads CAN cleanly when the line OVER-swings. An
     unterminated node (HU on the bench, nothing else on the bus) over-drives and
     decodes fine. On a PROPERLY TERMINATED in-car bus the CAN_L swing is only
     ~2.5V->1.5V and a fixed ~1.5V logic threshold clips it: you capture ~one
     dominant sliver per frame and nothing decodes. If CRC pass-rate is ~0 and the
     longest dominant run is 1 bit, that is the threshold problem -- NOT this tool.
     Fix: feed the bus through a CAN transceiver (SN65HVD230 / MCP2551) and probe
     its RXD, or use a USB-CAN dongle. Then this tool decodes the result.

METHOD
  1. Stream the CSV, keep only transitions of the chosen channel.
  2. Deglitch: drop any run shorter than 1/4 bit (the captures carry ~40 ns spikes
     that a naive decoder reads as bits).
  3. Reconstruct the bit stream by run-length: round(run_duration / bit_time) copies
     of the level. This measures each run independently, so it is immune to the
     phase drift that open-loop centre-sampling suffers over a 100+ bit frame.
  4. At every recessive->dominant edge (SOF candidate) de-stuff (CAN inserts a
     complementary bit after 5 identical), parse SOF/ID/control/DLC/data/CRC, and
     verify CRC-15 (poly 0x4599). Accept only CRC-valid frames; advance past EOF.

Usage:
  python3 -I can_decode.py <capture.csv> [--chan N] [--bit-us 8.0] [--ascii]
    --chan   channel column index (1 = first data column). Default: busiest.
    --bit-us bit time in microseconds (8.0 = B_CAN 125k; 2.0 = F-CAN 500k).
    --ascii  concatenate each ID's payloads and hunt for printable text.
"""
import sys, bisect
from collections import defaultdict, Counter

POLY = 0x4599


def load_transitions(path, chan):
    """Stream the CSV, return transition times/levels for one channel column."""
    T, L, prev = [], [], None
    with open(path) as f:
        f.readline()  # header
        for line in f:
            # fast split: timestamp is col 0, channel data follows
            parts = line.split(',', chan + 1)
            if len(parts) <= chan:
                continue
            try:
                lv = 1 if parts[chan].strip() == '1' else 0
                t = float(parts[0])
            except ValueError:
                continue
            if lv != prev:
                T.append(t); L.append(lv); prev = lv
    return T, L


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
    """Deglitch transitions and reconstruct the full bit stream by run length."""
    runs = []
    for i in range(len(T)):
        en = T[i + 1] if i + 1 < len(T) else T[i] + bit
        runs.append([L[i], en - T[i]])
    clean = []
    for lv, d in runs:
        if d < minw and clean:
            clean[-1][1] += d
        elif clean and clean[-1][0] == lv:
            clean[-1][1] += d
        else:
            clean.append([lv, d])
    merged = []
    for lv, d in clean:
        if merged and merged[-1][0] == lv:
            merged[-1][1] += d
        else:
            merged.append([lv, d])
    bits = bytearray()
    for lv, d in merged:
        k = max(1, int(round(d / bit)))
        bits.extend(bytes([lv]) * k)
    return bits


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


def decode(bits):
    frames = []
    i, N = 1, len(bits)
    while i < N:
        if bits[i] == 0 and bits[i - 1] == 1:
            r = frame_at(bits, i)
            if r and r[4]:
                frames.append(r)
                i = r[5] + 9     # skip CRC delim + ACK + EOF
            else:
                i += 1
        else:
            i += 1
    return frames


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__); return
    path = args[0]
    chan = None
    bit = 8.0e-6
    ascii_hunt = False
    k = 1
    while k < len(args):
        if args[k] == '--chan':
            chan = int(args[k + 1]); k += 2
        elif args[k] == '--bit-us':
            bit = float(args[k + 1]) * 1e-6; k += 2
        elif args[k] == '--ascii':
            ascii_hunt = True; k += 1
        else:
            k += 1
    if chan is None:
        chan, trans = busiest_channel(path)
        print(f"auto channel = column {chan} (transitions per col: "
              f"{[t for t in trans[1:]]})")
    T, L = load_transitions(path, chan)
    if len(T) < 4:
        print(f"channel {chan}: only {len(T)} transitions -- idle/no signal"); return
    bits = deglitch_to_bits(T, L, bit, bit / 4)
    dom = sum(1 for x in bits if x == 0)
    print(f"{len(bits)} bits ({len(bits) * bit:.1f}s), dominant {100*dom/len(bits):.3f}%"
          f"  (<0.1% + no frames below usually means the threshold is clipping a "
          f"terminated bus -- use a CAN transceiver)")
    frames = decode(bits)
    ok = len(frames)
    print(f"CRC-valid frames = {ok}  ({ok/(len(bits)*bit):.0f}/s)")
    byid = defaultdict(lambda: [0, Counter(), Counter()])
    for idf, ide, dlc, data, okk, _ in frames:
        e = byid[idf]; e[0] += 1; e[1][dlc] += 1; e[2][bytes(data).hex()] += 1
    print(f"distinct IDs = {len(byid)}")
    for idf, (cnt, dlcs, datc) in sorted(byid.items(), key=lambda kv: -kv[1][0]):
        tag = 'ext' if idf > 0x7ff else 'std'
        print(f"  {idf:08x} ({tag}) n={cnt:6d} dlc={dict(dlcs)} "
              f"top={datc.most_common(2)}")
    if ascii_hunt:
        print("\nASCII hunt (per-ID payload concatenation):")
        hit_any = False
        for idf, (cnt, dlcs, datc) in sorted(byid.items(), key=lambda kv: -kv[1][0]):
            cat = b''.join(bytes.fromhex(h) * c for h, c in datc.items())
            pr = sum(1 for ch in cat if 32 <= ch < 127) / max(1, len(cat))
            if pr > 0.35 and len(cat) > 24:
                hit_any = True
                s = ''.join(chr(ch) if 32 <= ch < 127 else '.' for ch in cat[:160])
                print(f"  {idf:08x} printable={pr:.2f}: {s}")
        if not hit_any:
            print("  (no ASCII-dense payloads)")


if __name__ == '__main__':
    main()
