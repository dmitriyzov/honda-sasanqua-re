// DisasmAllV850.java - exhaustively disassemble every initialized/executable block (linear sweep),
// then create functions at all call targets. For raw-binary images (V850 sub-CPU) that were
// imported without auto-analysis, so instruction-wide scans (ScanStoreDisp) and data-write xrefs work.
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;

public class DisasmAllV850 extends GhidraScript {
    public void run() throws Exception {
        long disOk = 0, disFail = 0;
        for (MemoryBlock mb : currentProgram.getMemory().getBlocks()) {
            if (!mb.isInitialized() || !mb.isExecute()) continue;
            println("sweeping " + mb.getName() + " " + mb.getStart() + "-" + mb.getEnd());
            Address a = mb.getStart();
            Address end = mb.getEnd();
            while (a.compareTo(end) < 0) {
                if (monitor.isCancelled()) break;
                Instruction ins = getInstructionAt(a);
                if (ins == null) {
                    Data d = getDataAt(a);
                    boolean defined = (d != null && d.isDefined());
                    if (!defined) {
                        boolean ok = disassemble(a);     // follows flow from a
                        if (ok) disOk++; else disFail++;
                        ins = getInstructionAt(a);
                    }
                }
                long step = 2;                            // V850 min instr = 2 bytes
                if (ins != null) step = Math.max(2, ins.getLength());
                try { a = a.add(step); } catch (Exception e) { break; }
            }
        }
        println("disassembly attempts ok=" + disOk + " fail=" + disFail);

        // create functions at call targets
        int fnNew = 0;
        InstructionIterator it = currentProgram.getListing().getInstructions(true);
        while (it.hasNext()) {
            if (monitor.isCancelled()) break;
            Instruction ins = it.next();
            if (!ins.getFlowType().isCall()) continue;
            for (Reference r : ins.getReferencesFrom()) {
                if (!r.getReferenceType().isCall()) continue;
                Address t = r.getToAddress();
                if (getFunctionAt(t) == null && getInstructionAt(t) != null) {
                    if (createFunction(t, null) != null) fnNew++;
                }
            }
        }
        println("new functions created at call targets: " + fnNew);
        long total = 0;
        FunctionIterator fi = currentProgram.getFunctionManager().getFunctions(true);
        while (fi.hasNext()) { fi.next(); total++; }
        println("total functions now: " + total);
    }
}
