// MsgGroup.java - from class-name substrings, recover vftable by memory-scanning for the COL
// pointer (vftable-4 holds &COL), find ctors (code refs to vftable), decompile them + print.
// Robust against Ghidra not auto-creating COL->vftable references.
// Args: <outfile> <nameSubstring> [nameSubstring...]
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;

public class MsgGroup extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new BufferedWriter(new FileWriter(a[0])));
        Listing L = currentProgram.getListing();
        ReferenceManager R = currentProgram.getReferenceManager();
        FunctionManager FM = currentProgram.getFunctionManager();
        Memory M = currentProgram.getMemory();
        AddressFactory AF = currentProgram.getAddressFactory();
        DecompInterface di = new DecompInterface();
        di.openProgram(currentProgram);
        Set<Function> ctors = new LinkedHashSet<>();

        for (Data d : L.getDefinedData(true)) {
            if (!d.hasStringValue()) continue;
            String s = String.valueOf(d.getValue());
            boolean m = false;
            for (int i = 1; i < a.length; i++) if (s.contains(a[i])) m = true;
            if (!m) continue;
            Address tdVA = d.getAddress().subtract(8);
            o.println("\n########## " + s + "   TD=" + tdVA);
            for (Reference r : R.getReferencesTo(tdVA)) {
                Address colStart = r.getFromAddress().subtract(0xC);
                long colVal = colStart.getOffset() & 0xFFFFFFFFL;
                o.println("  COL=" + colStart);
                // scan memory for a 4-byte LE pointer == colStart  -> that slot = vftable-4
                for (MemoryBlock blk : M.getBlocks()) {
                    if (!blk.isInitialized()) continue;
                    Address at = blk.getStart();
                    Address end = blk.getEnd();
                    while (at.compareTo(end) < 0) {
                        long v;
                        try { v = M.getInt(at) & 0xFFFFFFFFL; } catch (Exception e) { break; }
                        if (v == colVal) {
                            Address vftable = at.add(4);
                            o.println("    vftable=" + vftable + " (metaslot " + at + ")");
                            for (Reference r3 : R.getReferencesTo(vftable)) {
                                Function cf = FM.getFunctionContaining(r3.getFromAddress());
                                if (cf != null) { ctors.add(cf);
                                    o.println("      ctor ref @" + r3.getFromAddress() + " fn=" + cf.getName() + "@" + cf.getEntryPoint()); }
                            }
                        }
                        at = at.add(4);
                    }
                }
            }
        }
        o.println("\n================ CTOR DECOMPILES ================");
        for (Function fn : ctors) {
            o.println("\n==== " + fn.getName() + " @" + fn.getEntryPoint() + " ====");
            DecompileResults z = di.decompileFunction(fn, 90, monitor);
            if (z != null && z.getDecompiledFunction() != null) o.println(z.getDecompiledFunction().getC());
        }
        di.dispose();
        o.close();
    }
}
