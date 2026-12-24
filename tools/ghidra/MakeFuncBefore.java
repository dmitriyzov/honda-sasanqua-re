// For each address with no function: start right after the previous function's body, create a function there,
// and decompile it (if it covers the address). Args: <outfile> <hexaddr>...
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import java.io.*;
public class MakeFuncBefore extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        DecompInterface di = new DecompInterface(); di.openProgram(currentProgram);
        for (int i = 1; i < a.length; i++) {
            Address t = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(a[i]);
            Function f = getFunctionContaining(t);
            if (f == null) {
                Function prev = getFunctionBefore(t);
                Address s = prev == null ? t : prev.getBody().getMaxAddress().add(1);
                // skip padding/zero halfwords
                while (s.compareTo(t) < 0 && getShort(s) == 0) s = s.add(2);
                disassemble(s);
                f = createFunction(s, null);
                o.println("created at " + s + " -> " + (f == null ? "failed" : f.getName() + " covers=" + f.getBody().contains(t)));
            }
            if (f == null) continue;
            o.println("\n==== " + f.getName() + " @" + f.getEntryPoint() + " for " + t + " ====");
            var z = di.decompileFunction(f, 60, monitor);
            if (z != null && z.getDecompiledFunction() != null) o.println(z.getDecompiledFunction().getC());
        }
        di.dispose(); o.close();
    }
}
