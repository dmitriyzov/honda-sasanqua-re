// ListingState.java - for [start,end): each instruction with containing function, flow override, refs-from.
import ghidra.app.script.GhidraScript; import ghidra.program.model.listing.*; import ghidra.program.model.symbol.*;
public class ListingState extends GhidraScript { public void run() throws Exception {
 var sp=currentProgram.getAddressFactory().getDefaultAddressSpace(); long s=Long.decode(getScriptArgs()[0]), e=Long.decode(getScriptArgs()[1]);
 for(Instruction i: currentProgram.getListing().getInstructions(sp.getAddress(s),true)){ if(i.getAddress().getOffset()>=e)break;
  Function f=getFunctionContaining(i.getAddress()); Function at=getFunctionAt(i.getAddress());
  StringBuilder r=new StringBuilder(); for(Reference x: i.getReferencesFrom()) r.append(" ").append(x.getReferenceType()).append("->").append(x.getToAddress());
  println(String.format("%s %-34s fn=%s%s fo=%s %s", i.getAddress(), i, f==null?"-":f.getName()+"@"+f.getEntryPoint(), at!=null?" [ENTRY]":"", i.getFlowOverride(), r)); } }}
