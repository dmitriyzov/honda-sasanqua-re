import ghidra.app.script.GhidraScript; import ghidra.program.model.symbol.*;
public class RefsTo extends GhidraScript { public void run() throws Exception {
 for(String s: getScriptArgs()){ var a=currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(Long.decode(s)); int n=0;
  for(Reference r: currentProgram.getReferenceManager().getReferencesTo(a)){ n++; var f=getFunctionContaining(r.getFromAddress());
   println("REF "+a+" <- "+r.getFromAddress()+" "+r.getReferenceType()+" "+(f==null?"":f.getName())); }
  println("TOTAL "+a+" refs="+n); }
 int c=0; for(var it=currentProgram.getReferenceManager().getReferenceDestinationIterator(currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(0x03ff0000L),true); it.hasNext();){ var x=it.next(); if(x.getOffset()>0x03ffffffL)break; c++; }
 println("distinct iRAM addresses with references: "+c); }}
