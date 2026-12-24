// Walk callers upward from a function (BFS, depth N), skipping nothing; print tree, decompile the top-level non-trivial ones.
// Args: <outfile> <depth> <hexaddr>
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;
public class CallChainUp extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        int depth = Integer.parseInt(a[1]);
        Function start = getFunctionContaining(currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(a[2]));
        DecompInterface di = new DecompInterface(); di.openProgram(currentProgram);
        Set<Function> seen = new HashSet<>(); List<Function> level = List.of(start); seen.add(start);
        List<Function> big = new ArrayList<>();
        for (int d = 1; d <= depth && !level.isEmpty(); d++) {
            List<Function> next = new ArrayList<>();
            for (Function f : level) for (Reference r : currentProgram.getReferenceManager().getReferencesTo(f.getEntryPoint())) {
                Function c = getFunctionContaining(r.getFromAddress());
                o.println("d" + d + " " + f.getName() + " <- " + r.getFromAddress() + " " + r.getReferenceType() + (c == null ? " (no func)" : " " + c.getName() + " size=" + c.getBody().getNumAddresses()));
                if (c != null && seen.add(c)) { next.add(c); if (c.getBody().getNumAddresses() > 40) big.add(c); }
            }
            level = next;
        }
        for (Function f : big) {
            o.println("\n==== " + f.getName() + " @" + f.getEntryPoint() + " ====");
            var z = di.decompileFunction(f, 60, monitor);
            if (z != null && z.getDecompiledFunction() != null) o.println(z.getDecompiledFunction().getC());
        }
        di.dispose(); o.close();
    }
}
