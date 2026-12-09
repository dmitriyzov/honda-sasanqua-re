// DefineTableFuncs.java - for a table of N 32-bit code pointers, disassemble + create a function
// at each target (skipping a given null-handler value), and name it <prefix><idx>.
// Args: <tableHex> <count> <prefix> [nullHex]
// @category CRV
import ghidra.app.script.GhidraScript; import ghidra.program.model.listing.*; import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*; import ghidra.app.cmd.disassemble.DisassembleCommand;
public class DefineTableFuncs extends GhidraScript { public void run() throws Exception {
 String[] a=getScriptArgs(); AddressSpace sp=currentProgram.getAddressFactory().getDefaultAddressSpace();
 long base=Long.parseLong(a[0].replace("0x",""),16); int n=Integer.parseInt(a[1]); String pre=a[2];
 long nul=a.length>3?Long.parseLong(a[3].replace("0x",""),16):-1; int made=0;
 for(int i=0;i<n;i++){ long v=currentProgram.getMemory().getInt(sp.getAddress(base+i*4L))&0xffffffffL; if(v==nul) continue;
  Address t=sp.getAddress(v);
  if(getInstructionAt(t)==null){ clearListing(t, t.add(1)); new DisassembleCommand(t,null,true).applyTo(currentProgram); }
  Function f=getFunctionAt(t);
  if(f==null){ Function c=getFunctionContaining(t); if(c!=null && !c.getEntryPoint().equals(t)) { /* mid-function target: split */ }
    f=createFunction(t,null); }
  String nm=String.format("%s%02x",pre,i);
  if(f!=null){ try{ if(f.getName().startsWith("FUN_")||f.getName().startsWith("thunk_")) f.setName(nm,SourceType.USER_DEFINED); else f.setName(f.getName()+"_"+nm,SourceType.USER_DEFINED);}catch(Exception e){}
    made++; println("OK "+nm+" @"+t+" -> "+f.getName()); }
  else { createLabel(t,nm,true); println("LABEL-ONLY "+nm+" @"+t); } }
 println("defined/renamed "+made); }}
