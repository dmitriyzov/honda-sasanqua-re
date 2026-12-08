// ScanCtorGroups.java - find MiconMsg-style ctors and report the group/subid header bytes
// they set. A ctor here = a function that stores a vtable pointer into *param AND sets a byte
// at object offset +4 (group) to an immediate. Prints: function, group(+4), subid(+5).
// Lets us map group-byte -> class to find a specific group (e.g. 0x18) across all classes.
// Args: optional target group byte(s) in hex to filter (e.g. 18 27); none = print all ctors.
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import java.util.*;
import java.util.regex.*;

public class ScanCtorGroups extends GhidraScript {
    public void run() throws Exception {
        Set<Integer> want = new HashSet<>();
        for (String a : getScriptArgs()) want.add(Integer.parseInt(a.trim(), 16));
        DecompInterface d = new DecompInterface();
        d.openProgram(currentProgram);
        // ctor sets +4 group: Ghidra renders as "(param_1 + 1) = 0xNN" (undefined4* +1 = +4 bytes)
        Pattern pGroup = Pattern.compile("\\(param_1 \\+ 1\\) = 0x([0-9a-fA-F]{1,2});");
        Pattern pSub   = Pattern.compile("\\(int\\)param_1 \\+ 5\\) = 0x([0-9a-fA-F]{1,2});");
        Pattern pVt    = Pattern.compile("\\*param_1 = ");
        FunctionIterator fi = currentProgram.getFunctionManager().getFunctions(true);
        int printed = 0, scanned = 0;
        while (fi.hasNext()) {
            if (monitor.isCancelled()) break;
            Function f = fi.next();
            if (f.getBody().getNumAddresses() > 200) continue;   // ctors are tiny
            scanned++;
            DecompileResults z = d.decompileFunction(f, 20, monitor);
            if (z == null || z.getDecompiledFunction() == null) continue;
            String c = z.getDecompiledFunction().getC();
            if (!pVt.matcher(c).find()) continue;
            Matcher mg = pGroup.matcher(c);
            if (!mg.find()) continue;
            int grp = Integer.parseInt(mg.group(1), 16);
            if (!want.isEmpty() && !want.contains(grp)) continue;
            Matcher ms = pSub.matcher(c);
            String sub = ms.find() ? ms.group(1) : "?";
            println(String.format("CTOR %s  group=0x%02x subid=0x%s", f.getEntryPoint(), grp, sub));
            printed++;
        }
        println("scanned small funcs=" + scanned + " ctors matched=" + printed);
        d.dispose();
    }
}
