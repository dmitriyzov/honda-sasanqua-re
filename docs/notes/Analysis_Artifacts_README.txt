CR-V firmware analysis artifact map
===================================

Raw tool output (decompiles, disassembly, xref and caller lists, memory dumps) named
here and in the other notes is kept offline with the firmware, not in this repository:
it is decompiled vendor code (see LEGAL.md). The notes keep the findings drawn from it.

Recovered application image
---------------------------

MEF_extracted/ contains the complete 492-file Windows CE application
filesystem extraction recovered from a temporary extraction directory. The
temporary source is not required for continued work. Key binaries include:

  MEF_extracted/fs/Windows/Player.exe
  MEF_extracted/fs/Windows/CarPlay.exe
  MEF_extracted/fs/Windows/AV.exe
  MEF_extracted/fs/Windows/Communication.exe
  MEF_extracted/fs/Windows/HMIManager.exe
  MEF_extracted/fs/Windows/NDeviceLib.dll
  MEF_extracted/fs/Windows/CANMsgLib.dll

MEF_extracted_SHA256.txt records a SHA-256 digest for each extracted file.
The seven key binaries were compared with the recoverable source extraction;
their copied hashes match.

Ghidra project and work products
--------------------------------

GhidraProjects/crv-bcan.gpr and GhidraProjects/crv-bcan.rep/ are the copied
Ghidra 12.1.3 project and databases. A headless reopen of Player.exe succeeded.
GhidraScripts/ contains the focused scripts used by this investigation.
analysis/ contains generated traces and future analysis outputs. Keep new
firmware-derived files, scripts, and reports in these durable directories,
not in temporary directories.

Current analysis checkpoint
---------------------------

The Ghidra project includes the existing CANMsgLib, AV, Player, CarPlay,
Communication, HMIManager, udevice, and NDeviceLib analyses, plus a fresh
NEventWatcher.exe import/analysis and a new NEventBaseLib.dll analysis. The
current checkpoint and next targeted
static probes are recorded at the end of CarPlay_Metadata_Findings.txt.
Useful recent outputs include:

  analysis/NEventWatcher-iAP2-Metadata-Trace.txt
  analysis/NEventWatcher-iAP2-Callback-Decomp.txt
  analysis/NEventWatcher-Event-Queue.txt
  analysis/NEventWatcher-Message-Loop-Callers.txt
  analysis/NEventBaseLib-message-strings.txt
  analysis/NEventWatcher-NEventBaseLib-Callsites.txt
  analysis/CANMsgLib-Serializer-Callers.txt
  analysis/udevice-BCAN-Track-Crossrefs.txt

The original extracted NK_extracted/ tree remains separate: it contains the
base NK image and Windows CE system files, not these application components.

Latest focused traces (2026-11-11)
----------------------------------

The latest checkpoint is appended to CarPlay_Metadata_Findings.txt. New
outputs from the focused NEventWatcher queue and Player source/event pass:

  analysis/NEventWatcher-NowPlaying-Handler-Xrefs.txt
  analysis/NEventWatcher-RTTI-Pointer-Xrefs.txt
  analysis/NEventWatcher-EventQueue-Caller-Trace.txt
  analysis/Player-iPod-Event-Handlers-Decomp.txt
  analysis/Player-iPod-TrackInfo-Conversion-Decomp.txt
  analysis/Player-ExtDisp-Source-Strings.txt
  analysis/Player-PlayingTrackInfo-EventTables.txt
  analysis/Player-PlayingTrackInfo-Subscribers-Decomp.txt
  analysis/Player-PlayingTrackInfo-Subscriber-Objects.txt

Where these artifacts led: see docs/notes/DESIGN-Output-CarPlay-As-iPod.txt (the design)
and CarPlay_Metadata_Findings.txt (CarPlay metadata facts). The iMID text path is Resona ->
sub-CPU GADISP -> GA-Net, not B_CAN.

Ghidra was invoked directly against the preserved project using
`support/analyzeHeadless`, `-process Player.exe` or `NEventWatcher.exe`,
`-noanalysis`, and the durable `GhidraScripts` directory. A host cache warning
mentions a per-user Ghidra cache under `/var/tmp`, but targeted scripts completed and wrote
their outputs under `analysis/`.

Final NDeviceLib pass before pause
----------------------------------

  analysis/NDeviceLib-TrackMetadata-Type-Trace.txt
  analysis/NDeviceLib-Player-Setter-Ordinal-Decomp.txt
  analysis/NDeviceLib-Player-Setter-Xrefs.txt
  analysis/NDeviceLib-Setter-Export-Tables.txt

NDeviceLib has 7,980 export slots and no named exports. The Player conversion
at 0x0025814c calls ordinal setters which write object fields and set a
presence bitmap at offset 0xa4. The output contains exact ordinal-to-address
mapping and decompilation; field semantics remain unknown. NDeviceLib also
contains `NAudPlayFileInfoEvent` title/artist/album setter implementations
which copy UTF-16 strings, and a separate iPod message family. Do not assume
the Player conversion targets the former class or that either class is used by
CarPlay without tracing constructor/RTTI and publication/consumer paths.

Phase 1 Resona protocol work (2026-11-11, Claude)
-------------------------------------------------

  analysis/Resona-Protocol-Phase1.txt          protocol, part/site/routing map, payload layouts
  analysis/Resona-Parts-and-Routing.txt        generated part table and routing dump
  analysis/RNCommLib-Resona-Core-Decomp.txt    RNCommMgr decompilation
  analysis/Player-ExtDisp-Notify-Stubs.txt     ExtDisp notify stubs in Player.exe
  analysis/Player-ExtDisp-Struct-Serializers.txt
  analysis/MEF_sections/SYS_INF_subcpu.bin     sub-CPU firmware carved from SwUpdate.mef
                                               (SHA-256 55ab405d...83d0f)
  GhidraScripts/StringRefsDecomp.java, AddrRefsDecomp.java (DecompAt.java patched to
  resolve addresses in the default address space)
  GhidraScripts/python/*.py                    PE/string/Resona table parsers (run with python3 -I)
  RNCommLib.dll and RNAppFramework.dll were imported into the Ghidra project.

Phase 3 sub-CPU work (2026-11-11, Claude)
-----------------------------------------
  analysis/SubCPU-Phase3.txt                   checkpoint report (V850, state machine, patch options)
  analysis/SubCPU-GADISP-EventStateMatrix.txt  event x state handler table
  analysis/SubCPU-*-Decomp.txt / *-Disasm.txt  raw outputs
  Ghidra project: SYS_INF_subcpu.bin (Raw Binary, V850:LE:32:default, base 0x14d00)
  Phase 2 extras: analysis/AV-AudioSource-ID-Table.txt (source IDs)
  Note: an RX62T SLEIGH module was briefly installed into Ghidra before the
  CPU was identified as V850; it was removed 2026-11-11.

Whole-program decompile dumps (2026-12-09)
------------------------------------------
  firmware/analysis/decomp/<project>/<program>.c (+ .index.tsv), generated by
  tools/ghidra/DumpDecomp.java for every program in crv-bcan, crv-wince and crv-hmi, and
  since 2026-12-19 also crv-dipo (DiPOClient, DiPOAdapter), crv-video (DecoderFilterH264,
  DTDVideoRenderer, DTD) and crv-kitl (nk.exe, kitl.dll; 2026-12-24). Each
  function is headed "// ==== name @addr size=n callers(k): ...". Search with rg instead of
  running Ghidra; re-dump after changing names/types. Firmware-derived: kept out of the repo.

