// CtorDump.java - list every MiconMsg-style ctor: entry, stored vtable ptr, group(+4), subid(+5),
// and any 0x..->+N byte stores (field init). Lets us match a ctor to a class by vtable proximity
// to that class's COL address. Args: none (dump all) OR hex vtable-range lo hi to filter.
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import java.util.regex.*;

public class CtorDump extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        long lo = a.length>=2 ? Long.parseLong(a[0].replace("0x",""),16) : 0;
        long hi = a.length>=2 ? Long.parseLong(a[1].replace("0x",""),16) : 0xffffffffL;
        DecompInterface d = new DecompInterface();
        d.openProgram(currentProgram);
        Pattern pVt = Pattern.compile("\\*param_1 = \\(?[^;]*?0x([0-9a-fA-F]{6,8})");
        Pattern pVt2= Pattern.compile("\\*param_1 = .*?DAT_([0-9a-fA-F]{6,8})");
        Pattern pGroup = Pattern.compile("\\(param_1 \\+ 1\\) = 0x([0-9a-fA-F]{1,2});");
        Pattern pSub   = Pattern.compile("\\(int\\)param_1 \\+ 5\\) = 0x([0-9a-fA-F]{1,2});");
        FunctionIterator fi = currentProgram.getFunctionManager().getFunctions(true);
        while (fi.hasNext()) {
            if (monitor.isCancelled()) break;
            Function f = fi.next();
            if (f.getBody().getNumAddresses() > 220) continue;
            DecompileResults z = d.decompileFunction(f, 20, monitor);
            if (z == null || z.getDecompiledFunction()==null) continue;
            String c = z.getDecompiledFunction().getC();
            if (!c.contains("*param_1 = ")) continue;
            Matcher mg = pGroup.matcher(c);
            if (!mg.find()) continue;
            int grp = Integer.parseInt(mg.group(1),16);
            // capture whatever token follows "*param_1 = " up to ';'
            String vt = "?";
            Matcher mv = Pattern.compile("\\*param_1 = ([^;]+);").matcher(c);
            if (mv.find()) vt = mv.group(1).trim();
            Matcher ms = pSub.matcher(c);
            String sub = ms.find()? ms.group(1):"?";
            println(String.format("CTOR %s  group=0x%02x  subid=0x%s  vt=[%s]", f.getEntryPoint(), grp, sub, vt));
        }
        d.dispose();
    }
}
