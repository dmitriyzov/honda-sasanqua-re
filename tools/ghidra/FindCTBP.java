// FindCTBP.java  args: <outfile>
// Scan for ldsr writing CTBP and the mov-immediate feeding it; also dump a candidate table.
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.scalar.*;
import java.io.*;
public class FindCTBP extends GhidraScript {
    public void run() throws Exception {
        PrintWriter o = new PrintWriter(new FileWriter(getScriptArgs()[0]));
        InstructionIterator it = currentProgram.getListing().getInstructions(true);
        long lastImm = -1; String lastImmStr="";
        while (it.hasNext()) {
            Instruction ins = it.next();
            String m = ins.getMnemonicString().toLowerCase();
            String s = ins.toString().toLowerCase();
            // track recent immediate loads
            if (m.equals("movhi")||m.equals("movea")||m.equals("mov")) {
                for (int i=0;i<ins.getNumOperands();i++){
                    Object[] ops = ins.getOpObjects(i);
                    for (Object ob: ops) if (ob instanceof Scalar) { lastImm=((Scalar)ob).getUnsignedValue(); lastImmStr=ins.getAddress()+" "+ins; }
                }
            }
            if (m.equals("ldsr") || s.contains("ctbp")) {
                o.println(ins.getAddress()+"  "+ins+"   [recent imm: "+lastImmStr+"]");
            }
        }
        o.close();
        println("FindCTBP wrote "+getScriptArgs()[0]);
    }
}
