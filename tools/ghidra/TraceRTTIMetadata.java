import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
import ghidra.program.model.address.*;
import java.io.*;import java.util.*;
public class TraceRTTIMetadata extends GhidraScript {
 public void run() throws Exception {PrintWriter o=new PrintWriter(new BufferedWriter(new FileWriter(getScriptArgs()[0])));String[] ss={"0035e2ac","0035e348","0035e370","0035e320","0036606c","00366798","00366ccc","00366cf4","00366d20"};Set<String> targets=new TreeSet<>();for(String s:ss){Address a=currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(s);Data d=currentProgram.getListing().getDataAt(a);o.println("\n== "+s+" "+(d==null?"":d.getValue())+" ==");ReferenceIterator ri=currentProgram.getReferenceManager().getReferencesTo(a);while(ri.hasNext()){Reference r=ri.next();o.println("XREF "+r.getFromAddress()+" "+r.getReferenceType());targets.add(r.getFromAddress().toString());}}for(String s:targets){Address a=currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(s);ReferenceIterator ri=currentProgram.getReferenceManager().getReferencesTo(a);while(ri.hasNext()){Reference r=ri.next();Function f=currentProgram.getFunctionManager().getFunctionContaining(r.getFromAddress());o.println("REF2 "+s+" <- "+r.getFromAddress()+" "+r.getReferenceType()+" fn="+(f==null?"none":f.getEntryPoint()+" "+f.getName()));}}o.close();}
}
