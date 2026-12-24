// Decompile every function that references a string containing one of the given substrings.
// Follows SH4 literal pools: string <- pool word <- code.
// Args: <outfile> <substring> [substring...]   (prefix a substring with "x:" to also list exports)
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;

public class StringRefsDecomp extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        Listing L = currentProgram.getListing();
        ReferenceManager R = currentProgram.getReferenceManager();
        FunctionManager FM = currentProgram.getFunctionManager();
        Map<Function, Set<String>> hits = new LinkedHashMap<>();
        for (Data d : L.getDefinedData(true)) {
            if (!d.hasStringValue()) continue;
            String s = String.valueOf(d.getValue());
            boolean m = false;
            for (int i = 1; i < a.length; i++) if (s.contains(a[i])) m = true;
            if (!m) continue;
            o.println("STRING " + d.getAddress() + " : " + s);
            List<Address> froms = new ArrayList<>();
            for (Reference r : R.getReferencesTo(d.getAddress())) {
                froms.add(r.getFromAddress());
                for (Reference r2 : R.getReferencesTo(r.getFromAddress())) froms.add(r2.getFromAddress());
            }
            for (Address f : froms) {
                Function fn = FM.getFunctionContaining(f);
                if (fn == null) { o.println("   ref " + f + " (no function)"); continue; }
                o.println("   ref " + f + " in " + fn.getName() + " @" + fn.getEntryPoint());
                hits.computeIfAbsent(fn, k -> new TreeSet<>()).add(s);
            }
        }
        DecompInterface di = new DecompInterface();
        di.openProgram(currentProgram);
        for (Function fn : hits.keySet()) {
            o.println("\n==== " + fn.getName() + " @" + fn.getEntryPoint() + " ====");
            for (String s : hits.get(fn)) o.println("// uses: " + s);
            DecompileResults z = di.decompileFunction(fn, 90, monitor);
            if (z != null && z.getDecompiledFunction() != null) o.println(z.getDecompiledFunction().getC());
        }
        di.dispose();
        o.close();
    }
}
