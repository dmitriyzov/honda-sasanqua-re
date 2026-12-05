// FindImm.java  args: <outfile> <token> [token ...]
// Print every instruction whose textual form contains the token (e.g. "-0x6ecc"),
// grouped by containing function.
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import java.io.*;
import java.util.*;
public class FindImm extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        for (int k=1;k<a.length;k++){
            o.println("===== token: "+a[k]+" =====");
            TreeMap<String,List<String>> byFunc = new TreeMap<>();
            InstructionIterator it = currentProgram.getListing().getInstructions(true);
            while(it.hasNext()){
                Instruction ins=it.next();
                if(ins.toString().contains(a[k])){
                    Function f=getFunctionContaining(ins.getAddress());
                    String fn=(f==null?"?":f.getName()+"@"+f.getEntryPoint());
                    byFunc.computeIfAbsent(fn,x->new ArrayList<>()).add(ins.getAddress()+"  "+ins);
                }
            }
            for(var e: byFunc.entrySet()){
                o.println("  "+e.getKey()+"  ("+e.getValue().size()+")");
                for(String s: e.getValue()) o.println("      "+s);
            }
        }
        o.close();
        println("FindImm wrote "+a[0]);
    }
}
