// SymGroup.java - find symbols whose name contains any given substring; for function symbols
// decompile and print; for data (vtable) symbols find code refs (ctors) and decompile those.
// Prints the whole C so we can read group(+1 word = +4 byte) and field stores.
// Args: <outfile> <substr> [substr...]
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;

public class SymGroup extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new BufferedWriter(new FileWriter(a[0])));
        SymbolTable st = currentProgram.getSymbolTable();
        ReferenceManager R = currentProgram.getReferenceManager();
        FunctionManager FM = currentProgram.getFunctionManager();
        DecompInterface di = new DecompInterface();
        di.openProgram(currentProgram);
        Set<Function> funcs = new LinkedHashSet<>();
        SymbolIterator it = st.getAllSymbols(false);
        int hits=0;
        while (it.hasNext()) {
            Symbol s = it.next();
            String n = s.getName();
            boolean m=false; for (int i=1;i<a.length;i++) if (n.contains(a[i])) m=true;
            if (!m) continue;
            hits++;
            o.println("SYM " + s.getSymbolType() + "  " + s.getAddress() + "  " + n);
            Function f = FM.getFunctionContaining(s.getAddress());
            if (f!=null && f.getEntryPoint().equals(s.getAddress())) { funcs.add(f); continue; }
            // data symbol (e.g. vftable): find code refs -> ctors
            for (Reference r : R.getReferencesTo(s.getAddress())) {
                Function cf = FM.getFunctionContaining(r.getFromAddress());
                if (cf!=null) { funcs.add(cf); o.println("    ref ctor " + cf.getName()+"@"+cf.getEntryPoint()); }
            }
        }
        o.println("\nsymbol hits="+hits+"  funcs="+funcs.size());
        o.println("\n============ DECOMPILES ============");
        for (Function f : funcs) {
            o.println("\n==== "+f.getName()+" @"+f.getEntryPoint()+" ====");
            DecompileResults z = di.decompileFunction(f, 60, monitor);
            if (z!=null && z.getDecompiledFunction()!=null) o.println(z.getDecompiledFunction().getC());
        }
        di.dispose(); o.close();
    }
}
