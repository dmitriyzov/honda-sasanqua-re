// ForceFunc.java - for each target address: disassemble a window around it, scan back to an
// SH4 prologue (mov.l rN,@-r15 / sts.l PR,@-r15), createFunction there, and decompile it.
// For code reached only indirectly (vtable) that Ghidra left unbounded.
// Args: <outfile> <addr> [addr...]
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.address.*;
import ghidra.program.model.listing.*;
import java.io.*;

public class ForceFunc extends GhidraScript {
    public void run() throws Exception {
        PrintWriter o = new PrintWriter(new FileWriter(getScriptArgs()[0]));
        DecompInterface d = new DecompInterface();
        d.openProgram(currentProgram);
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        for (int k = 1; k < getScriptArgs().length; k++) {
            long target = Long.parseLong(getScriptArgs()[k].replace("0x",""), 16);
            // disassemble a window so instructions exist
            for (long a = target - 0x800; a <= target + 0x80; a += 2) {
                try {
                    Address ad = sp.getAddress(a);
                    if (getInstructionAt(ad) == null) {
                        Data dd = getDataAt(ad);
                        if (dd != null && dd.isDefined()) clearListing(ad, ad);  // un-mark mislabeled data
                        disassemble(ad);
                    }
                } catch (Exception e) {}
            }
            // scan back for a prologue
            Address entry = null;
            for (long a = target; a >= target - 0x800; a -= 2) {
                Address ad = sp.getAddress(a);
                Instruction ins = getInstructionAt(ad);
                if (ins == null) continue;
                String s = ins.toString();
                // nearest prologue at or below target: first register-push / PR-save we hit
                if (s.matches("mov\\.l r\\d+,@-r15") || s.startsWith("sts.l PR,@-r15")) { entry = ad; break; }
            }
            o.println("\n==== target 0x" + Long.toHexString(target) + " entry=" + entry + " ====");
            if (entry != null) {
                Function f = getFunctionAt(entry);
                if (f == null) f = createFunction(entry, null);
                if (f != null) {
                    DecompileResults z = d.decompileFunction(f, 60, monitor);
                    if (z != null && z.getDecompiledFunction() != null)
                        o.println(z.getDecompiledFunction().getC());
                } else o.println("createFunction failed");
            } else o.println("no prologue found");
        }
        d.dispose(); o.close();
    }
}
