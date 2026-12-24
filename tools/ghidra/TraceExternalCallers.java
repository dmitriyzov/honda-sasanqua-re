import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.Function;
import ghidra.program.model.symbol.Reference;
import ghidra.program.model.symbol.ReferenceIterator;
import ghidra.program.model.symbol.Symbol;
import ghidra.program.model.symbol.SymbolIterator;
import ghidra.program.model.address.Address;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.HashSet;
import java.util.Set;

public class TraceExternalCallers extends GhidraScript {
    public void run() throws Exception {
        PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(getScriptArgs()[0])));
        String library = getScriptArgs()[1];
        SymbolIterator symbols = currentProgram.getSymbolTable().getAllSymbols(true);
        while (symbols.hasNext()) {
            Symbol s = symbols.next();
            if (!s.isExternal() || !s.getParentNamespace().getName().equalsIgnoreCase(library)) continue;
            Set<String> seen = new HashSet<>();
            ReferenceIterator refs = currentProgram.getReferenceManager().getReferencesTo(s.getAddress());
            while (refs.hasNext()) {
                Reference r = refs.next();
                Function thunk = currentProgram.getFunctionManager().getFunctionContaining(r.getFromAddress());
                if (thunk == null || !seen.add(thunk.getEntryPoint().toString())) continue;
                out.println("\nIMPORT " + s.getName() + " thunk=" + thunk.getEntryPoint() + " " + thunk.getName());
                ReferenceIterator callers = currentProgram.getReferenceManager().getReferencesTo(thunk.getEntryPoint());
                while (callers.hasNext()) {
                    Reference c = callers.next();
                    Function caller = currentProgram.getFunctionManager().getFunctionContaining(c.getFromAddress());
                    out.println("  CALLER " + c.getFromAddress() + " " + c.getReferenceType() + " fn=" +
                        (caller == null ? "none" : caller.getEntryPoint() + " " + caller.getName()));
                }
            }
        }
        out.close();
    }
}
