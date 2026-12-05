// Probe.java  args: <outfile> [addr ...]
// Prints memory blocks, then for each addr: decomp + outgoing calls + referenced absolute addresses.
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import ghidra.program.model.mem.*;
import java.io.*;
import java.util.*;

public class Probe extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        o.println("IMAGE BASE " + currentProgram.getImageBase());
        o.println("=== MEMORY BLOCKS ===");
        for (MemoryBlock b : currentProgram.getMemory().getBlocks()) {
            o.printf("%-16s %s - %s  %s%s%s %s%n", b.getName(), b.getStart(), b.getEnd(),
                b.isRead()?"r":"-", b.isWrite()?"w":"-", b.isExecute()?"x":"-",
                b.isInitialized()?"init":"UNINIT");
        }
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        DecompInterface d = new DecompInterface();
        d.openProgram(currentProgram);
        for (int k = 1; k < a.length; k++) {
            Address addr = sp.getAddress(a[k]);
            Function f = getFunctionContaining(addr);
            o.println("\n==== " + a[k] + "  " + (f==null?"<no function>":f.getName()+" @"+f.getEntryPoint()) + " ====");
            if (f == null) continue;
            // outgoing calls
            Set<String> calls = new TreeSet<>();
            Set<String> datarefs = new TreeSet<>();
            for (Instruction ins = getFunctionContaining(addr).getProgram().getListing().getInstructionAt(f.getEntryPoint());
                 ins != null && getFunctionContaining(ins.getAddress()) == f; ins = ins.getNext()) {
                for (Reference r : ins.getReferencesFrom()) {
                    RefType rt = r.getReferenceType();
                    Address t = r.getToAddress();
                    if (rt.isCall()) calls.add(t.toString());
                    else if (rt.isData()) datarefs.add(t.toString());
                }
            }
            o.println("CALLS: " + calls);
            o.println("DATAREFS: " + datarefs);
            DecompileResults z = d.decompileFunction(f, 60, monitor);
            if (z != null && z.getDecompiledFunction() != null)
                o.println(z.getDecompiledFunction().getC());
        }
        d.dispose();
        o.close();
        println("Probe wrote " + a[0]);
    }
}
