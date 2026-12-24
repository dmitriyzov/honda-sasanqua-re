import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.DecompInterface;
import ghidra.app.decompiler.DecompileResults;
import ghidra.program.model.listing.Function;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;
import ghidra.program.model.symbol.Symbol;
import ghidra.program.model.symbol.SymbolIterator;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.Map;
import java.util.TreeMap;

public class TraceExternalRefs extends GhidraScript {
    public void run() throws Exception {
        PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(getScriptArgs()[0])));
        String[] terms = getScriptArgs()[1].toLowerCase().split("\\|");
        Map<String, Function> functions = new TreeMap<>();
        SymbolIterator symbols = currentProgram.getSymbolTable().getAllSymbols(true);
        while (symbols.hasNext()) {
            Symbol s = symbols.next();
            if (!s.isExternal()) continue;
            String name = s.getName().toLowerCase();
            boolean match = false;
            for (String term : terms) if (!term.isEmpty() && name.contains(term)) match = true;
            if (!match) continue;
            out.println("\nIMPORT " + s.getAddress() + " " + s.getName() + " " + s.getParentNamespace().getName());
            ReferenceIterator refs = currentProgram.getReferenceManager().getReferencesTo(s.getAddress());
            while (refs.hasNext()) {
                Reference r = refs.next();
                Function f = currentProgram.getFunctionManager().getFunctionContaining(r.getFromAddress());
                out.println("XREF " + r.getFromAddress() + " " + r.getReferenceType() + " fn=" +
                    (f == null ? "none" : f.getEntryPoint() + " " + f.getName()));
                if (f != null) functions.put(f.getEntryPoint().toString(), f);
            }
        }
        DecompInterface decompiler = new DecompInterface();
        decompiler.openProgram(currentProgram);
        for (Function f : functions.values()) {
            out.println("\n=== " + f.getEntryPoint() + " " + f.getName() + " ===");
            DecompileResults result = decompiler.decompileFunction(f, 60, monitor);
            if (result != null && result.decompileCompleted() && result.getDecompiledFunction() != null)
                out.println(result.getDecompiledFunction().getC());
        }
        decompiler.dispose();
        out.close();
    }
}
