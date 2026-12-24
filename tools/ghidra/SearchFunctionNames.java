import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.Function;
import ghidra.program.model.listing.FunctionIterator;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.Locale;

public class SearchFunctionNames extends GhidraScript {
    public void run() throws Exception {
        PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(getScriptArgs()[0])));
        String[] terms = getScriptArgs()[1].toLowerCase(Locale.ROOT).split("\\|");
        FunctionIterator it = currentProgram.getFunctionManager().getFunctions(true);
        while (it.hasNext()) {
            Function f = it.next();
            String name = f.getName();
            String lower = name.toLowerCase(Locale.ROOT);
            for (String term : terms) {
                if (!term.isEmpty() && lower.contains(term)) {
                    out.println(f.getEntryPoint() + "\t" + f.getBody().getNumAddresses() + "\t" + name);
                    break;
                }
            }
        }
        out.close();
    }
}
