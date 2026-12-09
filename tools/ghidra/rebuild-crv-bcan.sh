#!/bin/sh
# Rebuild the Ghidra program crv-bcan:/SYS_INF_subcpu.bin (V850 sub-CPU) from scratch, fully
# annotated: sweep disassembly, gp/tp context + iRAM, RTOS dispatch tables, task state machines,
# CA850 callt prologue/epilogue glue fix, types (types/v850_subcpu.h), curated names
# (names/crv-bcan.names.csv). The firmware file itself is never modified.
#   usage: rebuild-crv-bcan.sh [projectDir] [projectName]      (defaults: firmware/GhidraProjects crv-bcan)
#   env:   GHIDRA (install dir), JAVA_HOME, FW (firmware dir with analysis/MEF_sections/SYS_INF_subcpu.bin)
# WARNING: -overwrite replaces an existing program of the same name in that project. Back it up first.
set -e
# Headless resolves a script NAME relative to the current directory first, so cd into this
# directory: otherwise a same-named copy in the caller's cwd (e.g. firmware/GhidraScripts) runs
# instead of the repo version. (Absolute -postScript paths fail: not a registered script dir.)
GH=${GHIDRA:-$HOME/Downloads/ghidra_12.1.3_PUBLIC}
: "${JAVA_HOME:=/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home}"; export JAVA_HOME
FW=${FW:-"$HOME/Documents/CR-V Radio/firmware"}
PROJDIR=${1:-"$FW/GhidraProjects"}; PROJ=${2:-crv-bcan}
HERE=$(cd "$(dirname "$0")" && pwd)
BIN="$FW/analysis/MEF_sections/SYS_INF_subcpu.bin"
H="$GH/support/analyzeHeadless"
mkdir -p "$PROJDIR"
cd "$HERE"
echo "== 1/2 import (raw binary, V850 LE, base 0x14d00; no auto-analysis)"
"$H" "$PROJDIR" "$PROJ" -import "$BIN" -loader BinaryLoader -loader-baseAddr 0x14d00 \
     -processor V850:LE:32:default -noanalysis -overwrite
echo "== 2/2 annotate"
"$H" "$PROJDIR" "$PROJ" -process SYS_INF_subcpu.bin -noanalysis -scriptPath "$HERE" \
  -postScript DisasmAllV850.java \
  -postScript AddMemRefs.java xRAM 0x03FE4000 0x8000 0 CAN 0x03FEC000 0x1000 1 \
  -postScript SetGpTp.java 0x03FF810C 0x0 0x03FF0000 0x10000 1 \
  -postScript DefineTableFuncs.java 0x223dc 73 task_h 0xcd1c8 \
  -postScript DefineTableFuncs.java 0x22500 73 task_i 0xcd658 \
  -postScript StateTables.java /dev/null \
  -postScript FixCA850Glue.java 0x2ae10 0 \
  -postScript FixCA850Glue.java 0x2ae10 0 \
  -postScript ApplyTypes.java "$HERE/types/v850_subcpu.h" \
  -postScript ApplyNames.java "$HERE/names/crv-bcan.names.csv"
echo "== done"
