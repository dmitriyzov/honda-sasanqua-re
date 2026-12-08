// ScanStoreDisp.java - scan every instruction for a given signed displacement/scalar operand.
// Use to find reads AND writes of a gp-relative global when Ghidra attached no data xref.
// Args: one or more signed decimal values (e.g. -15687 for -0x3d47). Prints matching
// instructions, flagging stores (mnemonic starting "st") as WRITE, with containing function
// and the 2 preceding instructions (to confirm the base reg = movhi -1,gp).
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.scalar.Scalar;
import ghidra.program.model.lang.OperandType;
import java.util.*;

public class ScanStoreDisp extends GhidraScript {
    public void run() throws Exception {
        Set<Long> want = new HashSet<>();
        for (String a : getScriptArgs()) want.add(Long.parseLong(a.trim()));
        Listing lst = currentProgram.getListing();
        InstructionIterator it = lst.getInstructions(true);
        Instruction prev1 = null, prev2 = null;
        int hits = 0;
        while (it.hasNext()) {
            Instruction ins = it.next();
            boolean match = false;
            for (int op = 0; op < ins.getNumOperands(); op++) {
                for (Object o : ins.getOpObjects(op)) {
                    if (o instanceof Scalar) {
                        long v = ((Scalar)o).getSignedValue();
                        long u = ((Scalar)o).getUnsignedValue() & 0xFFFF;
                        if (want.contains(v) || want.contains((long)(short)u)) match = true;
                    }
                }
            }
            if (match) {
                hits++;
                String mn = ins.getMnemonicString();
                boolean write = mn.toLowerCase().startsWith("st");
                Function f = getFunctionContaining(ins.getAddress());
                println((write?"**WRITE** ":"  read    ") + ins.getAddress() + "  " + ins
                    + "   [" + (f!=null?f.getName()+"@"+f.getEntryPoint():"no func") + "]");
                if (prev2!=null) println("            ctx-2: "+prev2.getAddress()+"  "+prev2);
                if (prev1!=null) println("            ctx-1: "+prev1.getAddress()+"  "+prev1);
            }
            prev2 = prev1; prev1 = ins;
        }
        println("total matches: " + hits);
    }
}
