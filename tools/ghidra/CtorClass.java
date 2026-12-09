// CtorClass.java - for each tiny MiconMsg ctor (stores *param_1 & sets +4 group), resolve the
// class name: scan the function's data references for a vftable candidate V (word at V is a code
// ptr; word at V-4 -> COL; COL+0xC -> TypeDescriptor; TD+8 -> ".?AV<name>@@"), and print
// ctor@entry group subid className. Args: <outfile>
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.regex.*;

public class CtorClass extends GhidraScript {
    Memory M; AddressFactory AF;
    String nameAt(long v) {
        try {
            Address a = AF.getDefaultAddressSpace().getAddress(v);
            if (!M.contains(a)) return null;
            StringBuilder sb = new StringBuilder();
            for (int i=0;i<80;i++){ byte b=M.getByte(a.add(i)); if(b==0) break; sb.append((char)(b&0xff)); }
            String s=sb.toString();
            return s.contains(".?A") ? s : null;
        } catch(Exception e){ return null; }
    }
    String classFromVftable(long v) {
        try {
            Address vt = AF.getDefaultAddressSpace().getAddress(v);
            if (!M.contains(vt)) return null;
            long first = M.getInt(vt) & 0xffffffffL;      // vft[0] should be code
            if (!M.contains(AF.getDefaultAddressSpace().getAddress(first))) return null;
            long col = M.getInt(vt.subtract(4)) & 0xffffffffL;     // metaslot -> COL
            Address colA = AF.getDefaultAddressSpace().getAddress(col);
            if (!M.contains(colA)) return null;
            long td = M.getInt(colA.add(0xC)) & 0xffffffffL;       // COL+0xC -> TypeDescriptor
            Address tdA = AF.getDefaultAddressSpace().getAddress(td);
            if (!M.contains(tdA)) return null;
            return nameAt(td + 8);                                  // TD+8 -> name string
        } catch(Exception e){ return null; }
    }
    public void run() throws Exception {
        M = currentProgram.getMemory(); AF = currentProgram.getAddressFactory();
        PrintWriter o = new PrintWriter(new FileWriter(getScriptArgs()[0]));
        ReferenceManager R = currentProgram.getReferenceManager();
        DecompInterface d = new DecompInterface(); d.openProgram(currentProgram);
        Pattern pGroup = Pattern.compile("\\(param_1 \\+ 1\\) = 0x([0-9a-fA-F]{1,2});");
        Pattern pSub   = Pattern.compile("\\(int\\)param_1 \\+ 5\\) = 0x([0-9a-fA-F]{1,2});");
        for (Function f : currentProgram.getFunctionManager().getFunctions(true)) {
            if (monitor.isCancelled()) break;
            if (f.getBody().getNumAddresses() > 220) continue;
            DecompileResults z = d.decompileFunction(f, 20, monitor);
            if (z==null||z.getDecompiledFunction()==null) continue;
            String c = z.getDecompiledFunction().getC();
            if (!c.contains("*param_1 = ")) continue;
            Matcher mg = pGroup.matcher(c); if (!mg.find()) continue;
            int grp = Integer.parseInt(mg.group(1),16);
            Matcher ms = pSub.matcher(c); String sub = ms.find()? ms.group(1):"?";
            // resolve class via data refs from this function
            String cls = "?";
            var it = R.getReferenceIterator(f.getEntryPoint());
            // iterate refs within function body
            for (Address ad : f.getBody().getAddresses(true)) {
                for (Reference r : R.getReferencesFrom(ad)) {
                    if (!r.isMemoryReference()) continue;
                    long v = r.getToAddress().getOffset();
                    String n = classFromVftable(v);
                    if (n != null) { cls = n; break; }
                }
                if (!cls.equals("?")) break;
            }
            o.println(String.format("CTOR %s group=0x%02x subid=0x%s  %s", f.getEntryPoint(), grp, sub, cls));
        }
        d.dispose(); o.close();
    }
}
