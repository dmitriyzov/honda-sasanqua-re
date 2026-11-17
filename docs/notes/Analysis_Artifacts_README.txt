CR-V firmware analysis artifact map
===================================

Recovered application image
---------------------------

MEF_extracted/ contains the complete 492-file Windows CE application
filesystem extraction recovered from /private/tmp/crv-navi-extracted. The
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
not in /private/tmp.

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

Current handoff summary: the exercise is to learn the smallest existing
firmware path by which CarPlay Now Playing data could reach the newer
CarPlay-compatible HU's secondary display/iMID output (targeting the newer
2015-16 B_CAN iMID), so a future change can reuse that path with minimal
firmware edits. No firmware has been modified. CarPlay iAP2 metadata receipt
is evident and is queued into NEventWatcher's worker/sequencer. The downstream
payload consumer and link to Player/AV/B_CAN are unresolved. Player has iPod
track-info callbacks and a record-to-NDeviceLib conversion using ordinal
setters, but their field labels and relation to the external display remain
unresolved. `PlayingTrackInfoUpdated` appears in Player subscription records;
sampled subscribers are not yet identified as display handlers. Shared
NEventBaseLib ordinal imports do not establish shared metadata dispatch.

Transport/source identity remains open: this static investigation has not
shown whether this particular head unit supports wireless CarPlay. References
to Wi-Fi should be treated as a possible transport capability, not a finding
about this HU. The current evidence suggests source/display status and track
metadata can travel on separate internal paths (CarPlay's known external
display notification is a short status such as Apps), but whether a separate
source code is sent to the iMID and by which B_CAN message has not yet been
traced. Do not claim the protocol includes or omits source identity based only
on the present artifacts.

Ghidra was invoked directly against the preserved project using
`support/analyzeHeadless`, `-process Player.exe` or `NEventWatcher.exe`,
`-noanalysis`, and the durable `GhidraScripts` directory. A host cache warning
mentions `/var/tmp/<user>-ghidra`, but targeted scripts completed and wrote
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

Analysis stopped at the user's request. The end of CarPlay_Metadata_Findings.txt
has the next-session pickup points. Static evidence still does not connect the
CarPlay iAP2 worker queue to Player/AV or the B_CAN sender. The highest-value
next step is live bench comparison of CD/iPod versus CarPlay with capture on
the HU-to-iMID bus and any accessible event/log path. No firmware was changed.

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
