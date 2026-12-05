// SfrScan.java  args: <outfile>
// Finds every reference whose target is OUTSIDE the loaded image (candidate SFR / peripheral
// register accesses), groups by target address, and lists the functions that touch each.
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;

public class SfrScan extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        long lo = 0x14d00L, hi = 0x17ffffL;
        // target addr -> set of "func@site" , and count
        TreeMap<Long,int[]> count = new TreeMap<>();
        TreeMap<Long,TreeSet<String>> funcs = new TreeMap<>();
        InstructionIterator it = currentProgram.getListing().getInstructions(true);
        while (it.hasNext()) {
            Instruction ins = it.next();
            for (Reference r : ins.getReferencesFrom()) {
                Address t = r.getToAddress();
                if (!t.getAddressSpace().isMemorySpace()) continue;
                long off = t.getOffset();
                if (off >= lo && off <= hi) continue;          // inside image -> skip
                if (off < 0x100000L) continue;                  // low addrs (likely data in-image gaps) skip under 1MB
                count.computeIfAbsent(off, k->new int[1])[0]++;
                Function f = getFunctionContaining(ins.getAddress());
                funcs.computeIfAbsent(off, k->new TreeSet<>())
                     .add((f==null?"?":f.getName()) + "@" + ins.getAddress() + " " + ins.getMnemonicString());
            }
        }
        o.println("=== off-image reference targets (candidate SFRs), grouped ===");
        // cluster by high 16 bits to show peripheral blocks
        TreeMap<Long,Integer> blockCount = new TreeMap<>();
        for (Long off : count.keySet()) blockCount.merge(off & 0xff0000L | (off & 0xff000000L), count.get(off)[0], Integer::sum);
        o.println("\n--- block summary (addr & 0xffff0000-ish) : total refs ---");
        TreeMap<Long,Integer> byBlk = new TreeMap<>();
        for (Long off : count.keySet()) byBlk.merge(off & 0xffff0000L, count.get(off)[0], Integer::sum);
        for (var e : byBlk.entrySet()) o.printf("  %08x0000-range : %d refs%n", e.getKey()>>16, e.getValue());
        o.println("\n--- every distinct target, with touching sites ---");
        for (Long off : count.keySet()) {
            o.printf("%n%08x  (%d refs)%n", off, count.get(off)[0]);
            int n=0; for (String s : funcs.get(off)) { o.println("    " + s); if(++n>=12){o.println("    ...");break;} }
        }
        o.close();
        println("SfrScan wrote " + a[0]);
    }
}
