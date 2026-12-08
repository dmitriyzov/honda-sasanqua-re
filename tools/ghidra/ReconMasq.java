// ReconMasq.java - masquerade-patch recon for a single program.
// Dumps: (1) executable memory layout + code caves (runs of 0x00 / SH4 nop 0x0009),
//        (2) ASCII-string hits + the functions that reference them,
//        (3) imported-ordinal thunks (RNCommLib etc.) and their call-site functions.
// Args: a comma-separated list of ASCII substrings to hunt (optional; defaults below).
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
import java.util.*;

public class ReconMasq extends GhidraScript {
    public void run() throws Exception {
        String prog = currentProgram.getName();
        println("########## RECON " + prog + " ##########");

        // ---- (1) executable blocks + cave scan ----
        println("---- executable blocks ----");
        List<MemoryBlock> exe = new ArrayList<>();
        for (MemoryBlock mb : currentProgram.getMemory().getBlocks()) {
            if (mb.isExecute()) {
                exe.add(mb);
                println(String.format("  %-10s %s - %s  (0x%x bytes) init=%b",
                    mb.getName(), mb.getStart(), mb.getEnd(), mb.getSize(), mb.isInitialized()));
            }
        }
        println("---- code caves (>=24 bytes of 0x00 or 0x0009 nop in exec blocks) ----");
        for (MemoryBlock mb : exe) {
            if (!mb.isInitialized()) continue;
            long len = mb.getSize();
            byte[] buf = new byte[(int)Math.min(len, Integer.MAX_VALUE)];
            mb.getBytes(mb.getStart(), buf);
            int run = 0; long runStart = 0;
            for (int i = 0; i < buf.length; i++) {
                boolean zero = buf[i] == 0;
                boolean nop = (i+1 < buf.length) && buf[i]==0x09 && buf[i+1]==0x00; // SH4 LE nop
                if (zero) { if (run==0) runStart=i; run++; }
                else {
                    if (run >= 24) report(mb, runStart, run);
                    run = 0;
                }
            }
            if (run >= 24) report(mb, runStart, run);
        }

        // ---- (2) ASCII string hunt ----
        String argline = (getScriptArgs().length>0) ? getScriptArgs()[0] :
            "RN_ExtDisp_iPod,RN_ExtDispCarPlay,RN_ExtDisp,nowplaying,AudioModeInfo,RNModeManager,SourceInfo,TrackTitle,ArtistName,AlbumName";
        println("---- string hits + referencing functions ----");
        for (String s : argline.split(",")) {
            s = s.trim(); if (s.isEmpty()) continue;
            Iterator<Address> it = findStrings(s);
            int n=0;
            while (it.hasNext() && n<12) {
                Address a = it.next(); n++;
                StringBuilder refs = new StringBuilder();
                ReferenceIterator ri = currentProgram.getReferenceManager().getReferencesTo(a);
                int rc=0;
                while (ri.hasNext() && rc<6) {
                    Reference r = ri.next(); rc++;
                    Function f = getFunctionContaining(r.getFromAddress());
                    refs.append(" <- ").append(r.getFromAddress())
                        .append(f!=null?("("+f.getName()+"@"+f.getEntryPoint()+")"):"");
                }
                if (rc>0) println(String.format("  \"%s\" @%s%s", s, a, refs));
            }
        }

        // ---- (3) ordinal/import thunks + their callers ----
        println("---- external (imported) functions whose name matches RNComm/Micon/DiPO/Resona + callers ----");
        SymbolTable st = currentProgram.getSymbolTable();
        SymbolIterator si = st.getExternalSymbols();
        int printed=0;
        while (si.hasNext() && printed<200) {
            Symbol sym = si.next();
            String nm = sym.getName();
            String path = sym.getParentNamespace()!=null?sym.getParentNamespace().getName():"";
            if (!(path.matches("(?i).*(RNComm|Micon|DiPO|Dipo|Resona).*") || nm.matches("(?i).*(RNComm|Micon|DiPO).*"))) continue;
            Reference[] rs = sym.getReferences();
            if (rs.length==0) continue;
            printed++;
            StringBuilder sb = new StringBuilder();
            int c=0;
            for (Reference r : rs) {
                if (c++>=6) break;
                Function f = getFunctionContaining(r.getFromAddress());
                sb.append(" ").append(r.getFromAddress()).append(f!=null?("/"+f.getName()):"");
            }
            println(String.format("  %s!%s refs=%d:%s", path, nm, rs.length, sb));
        }
        println("########## END " + prog + " ##########");
    }

    private Iterator<Address> findStrings(String s) {
        List<Address> hits = new ArrayList<>();
        byte[] pat = s.getBytes();
        Memory mem = currentProgram.getMemory();
        for (MemoryBlock mb : mem.getBlocks()) {
            if (!mb.isInitialized()) continue;
            Address a = mb.getStart();
            Address found;
            while ((found = mem.findBytes(a, mb.getEnd(), pat, null, true, monitor)) != null) {
                hits.add(found);
                a = found.add(1);
                if (hits.size()>2000) break;
            }
        }
        return hits.iterator();
    }

    private void report(MemoryBlock mb, long off, int run) {
        try {
            Address s = mb.getStart().add(off);
            println(String.format("  CAVE %s len=%d (0x%x)", s, run, run));
        } catch (Exception e) {}
    }
}
