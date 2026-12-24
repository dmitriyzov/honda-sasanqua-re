// Decompile every function and report those whose C text contains ALL of the given tokens.
// Args: <outfile> <maxFuncsToDump> <token> [token...]   e.g. "0x51" "0x2e" "0x16"
// Tokens match as whole words. The first line reports the total function count.
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;

public class FindFuncsWithConstants extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        int max = Integer.parseInt(a[1]);
        List<Pattern> pats = new ArrayList<>();
        for (int i = 2; i < a.length; i++) pats.add(Pattern.compile("\\b" + Pattern.quote(a[i]) + "\\b"));
        DecompInterface di = new DecompInterface();
        di.openProgram(currentProgram);
        int n = 0, hit = 0;
        for (Function f : currentProgram.getFunctionManager().getFunctions(true)) {
            n++;
            if (monitor.isCancelled()) break;
            DecompileResults z = di.decompileFunction(f, 30, monitor);
            if (z == null || z.getDecompiledFunction() == null) continue;
            String c = z.getDecompiledFunction().getC();
            boolean all = true;
            for (Pattern p : pats) if (!p.matcher(c).find()) { all = false; break; }
            if (all) {
                hit++;
                o.println("\n==== " + f.getName() + " @" + f.getEntryPoint() + " (" + c.length() + " chars) ====");
                if (hit <= max) o.println(c);
            }
        }
        o.println("\nTOTAL functions " + n + ", matches " + hit);
        di.dispose();
        o.close();
    }
}
