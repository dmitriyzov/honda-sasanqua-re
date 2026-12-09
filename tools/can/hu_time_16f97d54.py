#!/usr/bin/env python3
"""Decode / encode the head unit's B-CAN wall-clock broadcast, CAN ID 0x16F97D54.

Source of the layout: V850 sub-CPU firmware (SYS_INF_subcpu.bin), task 0x04
FUN_000eb114 (bit-packer) + FUN_000eb296 (BCANSendData record builder, ID bytes
16 f9 7d 54).  Verified against the 2026-12-05 car capture: all 215 frames decode as a
coherent clock (2013-01-01 01:00:23 -> 01:03:57, exact minute rollovers, day count
consistent with Y/M/D, day-of-week consistent).  See docs/notes/CLOCK-to-iMID-path.txt.

8 data bytes (DLC 8), ~1 Hz, sender node 0x54 (the HU):
  d0        status byte  (sub-CPU gp-0x26b; 0xA2 in the capture; meaning OPEN)
  d1,d2     days since 2000-01-01:  d1 = days[14:7],  d2 = days[6:0] << 1
  d3        (year-2000)[6:0] << 1 | month[3]
  d4        month[2:0] << 5 | day[4:0]
  d5        hour[4:0] << 3 | minute[5:3]
  d6        minute[2:0] << 5 | second[5:1]
  d7        second[0] << 7 | dow'[2:0] << 4 | nibble
            dow' = day-of-week + 1, wrapping 8 -> 1 (2013-01-01, a Tuesday, encodes as 3)
            low nibble = sub-CPU gp-0x26a (1 in the capture; counter/checksum role OPEN)
The sub-CPU boots its clock to 2013-01-01 01:00:00 (FUN_000eaee6) until something sets it.

Usage:  hu_time_16f97d54.py <candump-log>      # decode every 16F97D54 frame
        hu_time_16f97d54.py --selftest
"""
import datetime
import sys

CAN_ID = 0x16F97D54
EPOCH = datetime.date(2000, 1, 1)


def decode(data: bytes) -> dict:
    if len(data) != 8:
        raise ValueError("16F97D54 is DLC 8")
    b = data[1:8]
    days = (b[0] << 7) | (b[1] >> 1)
    year = 2000 + (b[2] >> 1)
    month = ((b[2] & 1) << 3) | (b[3] >> 5)
    day = b[3] & 0x1F
    hour = b[4] >> 3
    minute = ((b[4] & 7) << 3) | (b[5] >> 5)
    second = ((b[5] & 0x1F) << 1) | (b[6] >> 7)
    dow1 = (b[6] >> 4) & 7
    out = dict(status=data[0], days=days, year=year, month=month, day=day, hour=hour,
               minute=minute, second=second, dow_plus1=dow1, nibble=b[6] & 0xF)
    try:
        out["consistent"] = EPOCH + datetime.timedelta(days=days) == datetime.date(year, month, day)
    except ValueError:
        out["consistent"] = False
    return out


def encode(dt: datetime.datetime, status: int = 0xA2, nibble: int = 1) -> bytes:
    days = (dt.date() - EPOCH).days
    dow1 = ((dt.isoweekday() % 7) + 1)          # Sunday=0 -> +1 ; wraps 8 -> 1
    dow1 = 1 if dow1 == 8 else dow1
    y = dt.year - 2000
    return bytes([
        status & 0xFF,
        (days >> 7) & 0xFF,
        (days & 0x7F) << 1,
        ((y & 0x7F) << 1) | ((dt.month >> 3) & 1),
        ((dt.month & 7) << 5) | (dt.day & 0x1F),
        ((dt.hour & 0x1F) << 3) | ((dt.minute >> 3) & 7),
        ((dt.minute & 7) << 5) | ((dt.second >> 1) & 0x1F),
        ((dt.second & 1) << 7) | ((dow1 & 7) << 4) | (nibble & 0xF),
    ])


def _selftest():
    # real frames from the 2026-12-05 capture
    for hexs, want in (("a2251a1a21080bb1", (2013, 1, 1, 1, 0, 23)),
                       ("a2251a1a21084031", (2013, 1, 1, 1, 2, 0)),
                       ("a2251a1a21087cb1", (2013, 1, 1, 1, 3, 57))):
        d = decode(bytes.fromhex(hexs))
        got = (d["year"], d["month"], d["day"], d["hour"], d["minute"], d["second"])
        assert got == want and d["consistent"] and d["dow_plus1"] == 3, (hexs, d)
        assert encode(datetime.datetime(*want)).hex() == hexs, (hexs, encode(datetime.datetime(*want)).hex())
    print("selftest OK")


def main(argv):
    if len(argv) > 1 and argv[1] == "--selftest":
        return _selftest()
    for line in open(argv[1]):
        p = line.split()
        if len(p) < 3 or "#" not in p[2]:
            continue
        cid, payload = p[2].split("#", 1)
        if int(cid, 16) != CAN_ID:
            continue
        d = decode(bytes.fromhex(payload))
        print(f"{p[0]} {d['year']}-{d['month']:02}-{d['day']:02} {d['hour']:02}:{d['minute']:02}:{d['second']:02}"
              f"  dow+1={d['dow_plus1']} status={d['status']:02x} nib={d['nibble']:x} consistent={d['consistent']}")


if __name__ == "__main__":
    main(sys.argv)
