#!/bin/bash
# B_CAN listen-only capture for the CR-V head-unit reverse-engineering project.
#
# Brings up a USB-CAN dongle (CANable / candleLight, driver gs_usb) and logs
# candump output to a timestamped file. Written to run unattended from systemd at
# boot, so an IN-CAR capture needs no network, no laptop and no interaction:
# power the Pi from a battery pack, do the CD routine, shut down.
#
# Tunables (all overridable in the systemd unit via Environment=):
#   BCAN_IFACE        interface name            (default can0)
#   BCAN_BITRATE      bus bit rate              (default 125000 = Honda B_CAN)
#   BCAN_OUTDIR       where logs go             (default /var/lib/bcan-captures)
#   BCAN_MAX_SECONDS  stop each file after this (default 1800; systemd
#                     restarts us, so capture ROLLS to a new file, never ends)
#   BCAN_ALLOW_ACK    1 = allow non-listen-only (default 0 = refuse; see below)
set -u

IFACE="${BCAN_IFACE:-can0}"
BITRATE="${BCAN_BITRATE:-125000}"
OUTDIR="${BCAN_OUTDIR:-/var/lib/bcan-captures}"
MAXSEC="${BCAN_MAX_SECONDS:-1800}"
ALLOW_ACK="${BCAN_ALLOW_ACK:-0}"

log() { echo "[bcan-capture] $*"; }

mkdir -p "$OUTDIR"

# USB enumeration can lag boot by a few seconds; wait rather than fail.
for _ in $(seq 1 30); do
    ip link show "$IFACE" >/dev/null 2>&1 && break
    sleep 1
done
if ! ip link show "$IFACE" >/dev/null 2>&1; then
    log "no $IFACE after 30s -- dongle not plugged in? Nothing captured."
    exit 1
fi

ip link set "$IFACE" down 2>/dev/null || true

# LISTEN-ONLY IS THE SAFETY PROPERTY. In listen-only the controller transmits
# neither ACKs nor error frames, so it physically cannot disturb the car's bus
# even if the bitrate were wrong. Without it, a wrong bitrate makes the
# controller spray error frames onto a live vehicle bus. So: refuse by default.
if ip link set "$IFACE" up type can bitrate "$BITRATE" listen-only on 2>/dev/null; then
    log "$IFACE up at ${BITRATE} bit/s, listen-only"
elif [ "$ALLOW_ACK" = "1" ]; then
    if ! ip link set "$IFACE" up type can bitrate "$BITRATE"; then
        log "could not bring up $IFACE at ${BITRATE} bit/s"; exit 1
    fi
    log "WARNING: $IFACE up at ${BITRATE} bit/s WITHOUT listen-only (it will ACK)"
else
    log "listen-only was REJECTED by the driver/firmware."
    log "Refusing to continue: without it a wrong bitrate would put error frames"
    log "on the car's bus. Confirm the bitrate, then set BCAN_ALLOW_ACK=1."
    exit 1
fi

# Unique filename even with a wrong clock -- the Pi has no RTC and in the car
# there is no network to set it from, so date/time here may be nonsense.
i=0
while :; do
    OUT="$OUTDIR/bcan-$(date +%Y%m%d-%H%M%S)-$i.log"
    [ -e "$OUT" ] || break
    i=$((i + 1))
done
log "logging to $OUT (rolls to a new file after ${MAXSEC}s)"

# An in-car capture normally ends by pulling the power, so keep flushing: any
# lines still sitting in the page cache would be lost. stdbuf -oL stops libc
# buffering 4K at a time now that stdout is a file rather than a terminal.
( while :; do sleep 5; sync; done ) &
SYNC_PID=$!
trap 'kill "$SYNC_PID" 2>/dev/null; sync' EXIT

timeout --signal=INT "$MAXSEC" stdbuf -oL candump -L "$IFACE" > "$OUT"
rc=$?
sync
lines=$(wc -l < "$OUT")
# rc=124 is `timeout` doing its job: the per-file limit was reached and systemd
# will start a fresh file. It is the NORMAL path, not a fault -- say so, because
# a bare "rc=124" in the journal reads like an error months later.
if [ "$rc" -eq 124 ]; then
    log "file time limit (${MAXSEC}s) reached, rolling over; $lines lines in $OUT"
elif [ "$rc" -eq 0 ]; then
    log "candump exited cleanly; $lines lines in $OUT"
else
    log "candump exited UNEXPECTEDLY rc=$rc; $lines lines in $OUT"
fi
