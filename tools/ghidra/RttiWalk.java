// Walk MSVC32 RTTI from a class-name string to its vftable + methods + constructors.
// Chain: name string <- TypeDescriptor(+8) <- COL.pTypeDescriptor(+0xC) <- (vftable-4) -> vftable[methods]; code refs to vftable = ctors.
// Args: <outfile> <nameSubstring> [nameSubstring...]
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;

public class RttiWalk extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new BufferedWriter(new FileWriter(a[0])));
        Listing L = currentProgram.getListing();
        ReferenceManager R = currentProgram.getReferenceManager();
        FunctionManager FM = currentProgram.getFunctionManager();
        Memory M = currentProgram.getMemory();
        AddressFactory AF = currentProgram.getAddressFactory();
        DecompInterface di = new DecompInterface();
        di.openProgram(currentProgram);
        Set<Function> toDecomp = new LinkedHashSet<>();

        for (Data d : L.getDefinedData(true)) {
            if (!d.hasStringValue()) continue;
            String s = String.valueOf(d.getValue());
            boolean m = false;
            for (int i = 1; i < a.length; i++) if (s.contains(a[i])) m = true;
            if (!m) continue;
            Address nameVA = d.getAddress();
            Address tdVA = nameVA.subtract(8);
            o.println("\n########## " + s + " ##########");
            o.println("nameVA=" + nameVA + "  TypeDescriptor=" + tdVA);
            // refs to TypeDescriptor -> COL.pTypeDescriptor (COL start = ref - 0xC) and base-class descriptors
            for (Reference r : R.getReferencesTo(tdVA)) {
                Address refAddr = r.getFromAddress();
                o.println("  ->TD ref from " + refAddr + " (" + r.getReferenceType() + ")");
                Address colStart = refAddr.subtract(0xC);
                o.println("    candidate COL start=" + colStart);
                // find data refs to colStart -> (vftable-4)
                for (Reference r2 : R.getReferencesTo(colStart)) {
                    Address metaSlot = r2.getFromAddress();
                    Address vftable = metaSlot.add(4);
                    o.println("      COL referenced at " + metaSlot + " -> vftable=" + vftable);
                    // dump vftable method pointers
                    try {
                        for (int k = 0; k < 40; k++) {
                            Address slot = vftable.add(k * 4L);
                            // stop if slot has a label (next vftable) after k>0
                            if (k > 0) {
                                Symbol sy = getSymbolAt(slot);
                                if (sy != null && sy.getSource() != SourceType.DEFAULT) break;
                            }
                            long p = M.getInt(slot) & 0xFFFFFFFFL;
                            Address fp = AF.getDefaultAddressSpace().getAddress(p);
                            if (!M.contains(fp)) break;
                            Function fn = FM.getFunctionContaining(fp);
                            if (fn == null) {
                                Function nf = createFunction(fp, null);
                                fn = nf != null ? nf : FM.getFunctionContaining(fp);
                            }
                            o.println("        vft[" + k + "] " + fp + "  " + (fn == null ? "(no fn)" : fn.getName()));
                            if (fn != null) toDecomp.add(fn);
                        }
                    } catch (Exception e) { o.println("        (vftable read stop: " + e + ")"); }
                    // code refs to vftable -> constructors
                    for (Reference r3 : R.getReferencesTo(vftable)) {
                        Function cf = FM.getFunctionContaining(r3.getFromAddress());
                        o.println("      ctor-ref vftable from " + r3.getFromAddress() + " fn=" + (cf == null ? "none" : cf.getName() + "@" + cf.getEntryPoint()));
                        if (cf != null) toDecomp.add(cf);
                    }
                }
            }
        }
        o.println("\n\n================ DECOMPILES ================");
        for (Function fn : toDecomp) {
            o.println("\n==== " + fn.getName() + " @" + fn.getEntryPoint() + " ====");
            DecompileResults z = di.decompileFunction(fn, 90, monitor);
            if (z != null && z.getDecompiledFunction() != null) o.println(z.getDecompiledFunction().getC());
        }
        di.dispose();
        o.close();
    }
}
