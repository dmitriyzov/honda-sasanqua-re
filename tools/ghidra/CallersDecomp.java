// Decompile all callers of the given functions (via references to their entry points).
// FIX 2026-12-09: also follows references to every THUNK whose thunked function is the target.
// (Previously only the reverse case was handled, so calls made through "thunk_FUN_x" wrappers
// were invisible - that blind spot is what made the V850 RTOS post/enqueue look like a
// "single-caller wall" in ROUND 7; the post thunk @0xcced4 actually has 169 direct callers.)
// Args: <outfile> <hexaddr> [hexaddr...]
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;
public class CallersDecomp extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        DecompInterface di = new DecompInterface(); di.openProgram(currentProgram);
        ReferenceManager rm = currentProgram.getReferenceManager();
        FunctionManager fm = currentProgram.getFunctionManager();
        Set<Function> seen = new LinkedHashSet<>();
        for (int i = 1; i < a.length; i++) {
            Address t = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(a[i]);
            Function tf = getFunctionAt(t);
            List<Address> targets = new ArrayList<>(); targets.add(t);
            if (tf != null) for (Function th : fm.getFunctions(true))
                if (th.isThunk() && th.getThunkedFunction(true) == tf) { targets.add(th.getEntryPoint());
                    o.println("thunk of " + t + ": " + th.getName() + " @" + th.getEntryPoint()); }
            for (Address tt : targets) for (Reference r : rm.getReferencesTo(tt)) {
                Function f = getFunctionContaining(r.getFromAddress());
                o.println("ref to " + tt + " from " + r.getFromAddress() + " " + r.getReferenceType() + (f == null ? "" : " in " + f.getName()));
                if (f != null && !targets.contains(f.getEntryPoint())) seen.add(f);
            }
        }
        o.println("\ncallers (non-thunk): " + seen.size());
        for (Function f : seen) {
            if (f.isThunk()) continue;
            o.println("\n==== " + f.getName() + " @" + f.getEntryPoint() + " ====");
            var z = di.decompileFunction(f, 60, monitor);
            if (z != null && z.getDecompiledFunction() != null) o.println(z.getDecompiledFunction().getC());
        }
        di.dispose(); o.close();
    }
}
