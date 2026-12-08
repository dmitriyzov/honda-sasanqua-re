// FindGpInit.java - find instructions that WRITE the gp register (V850 gp init in startup),
// so we can recover the gp base value and resolve gp-relative globals.
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.lang.Register;

public class FindGpInit extends GhidraScript {
    public void run() throws Exception {
        InstructionIterator it = currentProgram.getListing().getInstructions(true);
        Instruction prev = null;
        int n=0;
        while (it.hasNext() && n<60) {
            Instruction ins = it.next();
            boolean writesGp = false;
            for (Object o : ins.getResultObjects()) {
                if (o instanceof Register && ((Register)o).getName().equals("gp")) writesGp = true;
            }
            if (writesGp) {
                println(ins.getAddress() + "  " + (prev!=null?prev+"  ;  ":"") + ins);
                n++;
            }
            prev = ins;
        }
        println("total gp-writes shown: " + n);
    }
}
