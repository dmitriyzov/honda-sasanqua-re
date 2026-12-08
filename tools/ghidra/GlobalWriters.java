// GlobalWriters.java - given an instruction that references a global, find ALL references
// to that global and classify read vs write, with containing function.
// Sidesteps the RTOS call-graph wall: memory-write xrefs do not depend on call edges.
// Args: one or more instruction addresses that reference the target global (e.g. a known read site).
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
import java.util.*;

public class GlobalWriters extends GhidraScript {
    public void run() throws Exception {
        ReferenceManager rm = currentProgram.getReferenceManager();
        for (String arg : getScriptArgs()) {
            Address ins = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(arg);
            println("==== references FROM " + ins + " ====");
            Set<Address> targets = new HashSet<>();
            for (Reference r : rm.getReferencesFrom(ins)) {
                println("   " + r.getReferenceType() + " -> " + r.getToAddress());
                if (r.getReferenceType().isData() || r.isMemoryReference())
                    targets.add(r.getToAddress());
            }
            for (Address t : targets) {
                println("---- ALL references TO global " + t + " ----");
                ReferenceIterator it = rm.getReferencesTo(t);
                int reads=0, writes=0;
                List<String> wlist = new ArrayList<>();
                while (it.hasNext()) {
                    Reference r = it.next();
                    RefType rt = r.getReferenceType();
                    Function f = getFunctionContaining(r.getFromAddress());
                    String fn = (f!=null?f.getName()+"@"+f.getEntryPoint():"(no function)");
                    if (rt.isWrite()) { writes++; wlist.add("   WRITE @"+r.getFromAddress()+"  "+fn+"   "+rt); }
                    else reads++;
                }
                println("   reads="+reads+"  writes="+writes);
                for (String w : wlist) println(w);
            }
        }
    }
}
