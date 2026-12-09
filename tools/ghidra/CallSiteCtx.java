// CallSiteCtx.java - for every reference to target addr, print the N instructions before the call.
// Args: <outfile> <targetHex> <N> [maxSites]
// @category CRV
import ghidra.app.script.GhidraScript; import ghidra.program.model.listing.*; import ghidra.program.model.symbol.*; import java.io.*;
public class CallSiteCtx extends GhidraScript { public void run() throws Exception {
 String[] a=getScriptArgs(); PrintWriter o=new PrintWriter(new FileWriter(a[0]));
 var t=currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(Long.parseLong(a[1].replace("0x",""),16));
 int N=Integer.parseInt(a[2]); int max=a.length>3?Integer.parseInt(a[3]):100000; int k=0;
 for(Reference r: currentProgram.getReferenceManager().getReferencesTo(t)){ if(k++>=max)break;
  Function f=getFunctionContaining(r.getFromAddress()); o.println("=== site "+r.getFromAddress()+" in "+(f==null?"?":f.getName()));
  Instruction ins=getInstructionAt(r.getFromAddress()); java.util.Deque<String> dq=new java.util.ArrayDeque<>();
  Instruction p=ins; for(int i=0;i<N && p!=null;i++){ p=p.getPrevious(); if(p!=null) dq.addFirst("   "+p.getAddress()+"  "+p); }
  for(String s: dq) o.println(s); o.println(" > "+ins); }
 o.close(); }}
