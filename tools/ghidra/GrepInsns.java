// Print every instruction whose text matches a regex, with N preceding instructions. Args: <outfile> <regex> <before>
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import java.io.*;
import java.util.*;
public class GrepInsns extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        java.util.regex.Pattern p = java.util.regex.Pattern.compile(a[1]);
        int nb = Integer.parseInt(a[2]);
        Deque<String> win = new ArrayDeque<>();
        for (Instruction ins : currentProgram.getListing().getInstructions(true)) {
            String s = ins.getAddress() + "  " + ins;
            if (p.matcher(ins.toString()).find()) {
                Function f = getFunctionContaining(ins.getAddress());
                o.println("---- " + (f == null ? "(no func)" : f.getName()));
                for (String w : win) o.println("   " + w);
                o.println(" > " + s);
            }
            win.addLast(s); if (win.size() > nb) win.removeFirst();
        }
        o.close();
    }
}
