// Callers.java  args: <outfile> <addr ...>
// For each target, list all referencing (caller) addresses + containing function.
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;
public class Callers extends GhidraScript {
    public void run() throws Exception {
        String[] a=getScriptArgs();
        PrintWriter o=new PrintWriter(new FileWriter(a[0]));
        AddressSpace sp=currentProgram.getAddressFactory().getDefaultAddressSpace();
        for(int k=1;k<a.length;k++){
            Address t=sp.getAddress(a[k]);
            o.println("\n==== callers of "+a[k]+" ====");
            ReferenceIterator ri=currentProgram.getReferenceManager().getReferencesTo(t);
            while(ri.hasNext()){
                Reference r=ri.next();
                Function f=getFunctionContaining(r.getFromAddress());
                o.println("  "+r.getFromAddress()+"  "+r.getReferenceType()+"  in "+(f==null?"?":f.getName()+"@"+f.getEntryPoint()));
            }
        }
        o.close();
        println("Callers wrote "+a[0]);
    }
}
