// Decompile every function that references one of the given addresses (directly or via an SH4 literal-pool word).
// Args: <outfile> <hexaddr> [hexaddr...]
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;

public class AddrRefsDecomp extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        ReferenceManager R = currentProgram.getReferenceManager();
        FunctionManager FM = currentProgram.getFunctionManager();
        Memory M = currentProgram.getMemory();
        Map<Function, Set<String>> hits = new LinkedHashMap<>();
        for (int i = 1; i < a.length; i++) {
            Address t = toAddr(a[i]);
            o.println("TARGET " + t);
            Set<Address> froms = new LinkedHashSet<>();
            for (Reference r : R.getReferencesTo(t)) froms.add(r.getFromAddress());
            // raw scan for literal-pool words holding the target value
            byte[] pat = new byte[]{(byte) t.getOffset(), (byte) (t.getOffset() >> 8), (byte) (t.getOffset() >> 16), (byte) (t.getOffset() >> 24)};
            Address p = M.findBytes(M.getMinAddress(), pat, null, true, monitor);
            while (p != null) {
                froms.add(p);
                for (Reference r : R.getReferencesTo(p)) froms.add(r.getFromAddress());
                p = M.findBytes(p.add(1), pat, null, true, monitor);
            }
            for (Address f : froms) {
                Function fn = FM.getFunctionContaining(f);
                o.println("   from " + f + (fn == null ? " (no function)" : " in " + fn.getName() + " @" + fn.getEntryPoint()));
                if (fn != null) hits.computeIfAbsent(fn, k -> new TreeSet<>()).add(a[i]);
            }
        }
        DecompInterface di = new DecompInterface();
        di.openProgram(currentProgram);
        for (Function fn : hits.keySet()) {
            o.println("\n==== " + fn.getName() + " @" + fn.getEntryPoint() + " refs " + hits.get(fn) + " ====");
            DecompileResults z = di.decompileFunction(fn, 90, monitor);
            if (z != null && z.getDecompiledFunction() != null) o.println(z.getDecompiledFunction().getC());
        }
        di.dispose();
        o.close();
    }
}
