import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import java.io.*;
import java.util.*;
public class TraceSwitch extends GhidraScript {
 public void run() throws Exception {
  PrintWriter o=new PrintWriter(new BufferedWriter(new FileWriter(getScriptArgs()[0])));
  String[][] tables={{"0032b198","17d90","26"},{"0032b1cc","18080","12"}};
  DecompInterface d=new DecompInterface(); d.openProgram(currentProgram);
  for(String[] t:tables){
   Address base=currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(t[0]);
   long origin=Long.parseLong(t[1],16); int n=Integer.parseInt(t[2],16);
   o.println("\nTABLE "+t[0]+" origin="+t[1]);
   for(int i=0;i<n;i++){
    Data x=currentProgram.getListing().getDataAt(base.add(i*2));
    short rel=(short)currentProgram.getMemory().getShort(base.add(i*2));
    Address a=currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(origin+rel);
    Function f=currentProgram.getFunctionManager().getFunctionContaining(a);
    o.println("case "+i+" rel="+Integer.toHexString(rel&0xffff)+" target="+a+" fn="+(f==null?"none":f.getEntryPoint()+" "+f.getName()));
    if(f!=null){DecompileResults r=d.decompileFunction(f,40,monitor); if(r!=null&&r.decompileCompleted()&&r.getDecompiledFunction()!=null)o.println(r.getDecompiledFunction().getC());}
   }
  }
  d.dispose();o.close();
 }
}
