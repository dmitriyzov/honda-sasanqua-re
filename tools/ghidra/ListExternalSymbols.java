import ghidra.app.script.GhidraScript;
import ghidra.program.model.symbol.Symbol;
import ghidra.program.model.symbol.SymbolIterator;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.PrintWriter;

public class ListExternalSymbols extends GhidraScript {
    public void run() throws Exception {
        PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(getScriptArgs()[0])));
        SymbolIterator it = currentProgram.getSymbolTable().getAllSymbols(true);
        while (it.hasNext()) {
            Symbol s = it.next();
            if (s.isExternal()) {
                out.println(s.getAddress() + "\t" + s.getName() + "\t" + s.getParentNamespace().getName());
            }
        }
        out.close();
    }
}
