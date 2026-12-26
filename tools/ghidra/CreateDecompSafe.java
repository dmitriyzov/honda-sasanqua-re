// CreateDecompSafe.java - like CreateDecomp, but each address is wrapped in try/catch, and the
// literal-pool words each function loads are resolved to imports/strings in a trailing POOL block.
// Args: <outfile> <hexaddr>...
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;

public class CreateDecompSafe extends GhidraScript {
    String describe(Address w) {
        try {
            Data d = getDataAt(w);
            if (d != null && d.hasStringValue()) return "\"" + d.getValue() + "\"";
            Symbol s = getSymbolAt(w);
            if (s != null) return s.getName(true);
            // UTF-16 guess
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 80; i++) {
                int c = (getShort(w.add(2 * i)) & 0xffff);
                if (c == 0) break;
                if (c < 32 || c > 126) { sb.setLength(0); break; }
                sb.append((char) c);
            }
            if (sb.length() > 2) return "u\"" + sb + "\"";
        } catch (Exception e) { }
        return null;
    }
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        DecompInterface d = new DecompInterface();
        d.openProgram(currentProgram);
        for (int k = 1; k < a.length; k++) {
            try {
                Address ad = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(Long.decode(a[k]));
                Function f = getFunctionAt(ad);
                if (f == null) { disassemble(ad); f = createFunction(ad, null); }
                if (f == null) f = getFunctionContaining(ad);
                o.println("\n==== " + a[k] + " " + (f == null ? "failed" : f.getName() + " @" + f.getEntryPoint()) + " ====");
                if (f == null) continue;
                var z = d.decompileFunction(f, 60, monitor);
                if (z != null && z.getDecompiledFunction() != null) o.println(z.getDecompiledFunction().getC());
                // pool words: data referenced by instructions in the body
                StringBuilder pool = new StringBuilder();
                for (Address x : f.getBody().getAddresses(true)) {
                    for (Reference r : getReferencesFrom(x)) {
                        Address t = r.getToAddress();
                        if (!t.isMemoryAddress() || getInstructionAt(t) != null) continue;
                        try {
                            long v = getInt(t) & 0xffffffffL;
                            Address w = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(v);
                            String s = describe(w);
                            if (s != null) pool.append("  POOL ").append(t).append(" -> ").append(Long.toHexString(v)).append(" ").append(s).append("\n");
                        } catch (Exception e) { }
                    }
                }
                o.print(pool);
            } catch (Exception e) {
                o.println("// error at " + a[k] + ": " + e);
            }
        }
        d.dispose();
        o.close();
    }
}
