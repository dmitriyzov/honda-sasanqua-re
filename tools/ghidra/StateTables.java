// StateTables.java - for every task handler (name contains "task_h"), decompile, find the
// unrecovered state x event jump table "(&PTR_LAB_ram_X_ram_TABLE)[state*4+event]", then
// walk the table (32-bit code ptrs, stop at first non-code / >256 entries), disassemble +
// create a function at each distinct target, named <task>_aNN (first slot index). Prints a map.
// Args: <outfile>
// @category CRV
import ghidra.app.script.GhidraScript; import ghidra.app.decompiler.*; import ghidra.program.model.listing.*;
import ghidra.program.model.address.*; import ghidra.program.model.symbol.*; import ghidra.app.cmd.disassemble.DisassembleCommand;
import java.io.*; import java.util.*; import java.util.regex.*;
public class StateTables extends GhidraScript { public void run() throws Exception {
 PrintWriter o=new PrintWriter(new FileWriter(getScriptArgs()[0]));
 AddressSpace sp=currentProgram.getAddressFactory().getDefaultAddressSpace();

 DecompInterface di=new DecompInterface(); di.openProgram(currentProgram);
 Pattern pt=Pattern.compile("PTR_[A-Za-z_]*ram_([0-9a-f]{6,8})_ram_([0-9a-f]{6,8})\\)\\[([^\\]]+)\\]");
 List<Function> tasks=new ArrayList<>(); for(Function f: currentProgram.getFunctionManager().getFunctions(true)) if(f.getName().contains("task_h")||f.getName().matches("task[0-9a-f]{2}_.*")) tasks.add(f);
 int made=0;
 for(Function f: tasks){
  var z=di.decompileFunction(f,60,monitor); if(z==null||z.getDecompiledFunction()==null) continue;
  String cc=z.getDecompiledFunction().getC();
  Matcher m=pt.matcher(cc);
  // second form: (&switchD_ram:XXXX::switchdataD_ram_TABLE)[idx]  (e.g. task 0x1f)
  Matcher m2=Pattern.compile("switchdataD_ram_([0-9a-f]{6,8})\\)\\[([^\\]]+)\\]").matcher(cc);
  long tab; String idx;
  if(m.find()){ tab=Long.parseLong(m.group(2),16); idx=m.group(3); }
  else if(m2.find()){ tab=Long.parseLong(m2.group(1),16); idx=m2.group(2); }
  else { o.println(f.getName()+"  (no state table)"); continue; }
  String tn=f.getName().matches(".*task_h[0-9a-f]{2}.*")?f.getName().replaceAll(".*(task_h[0-9a-f]{2}).*","$1"):f.getName();
  o.println(tn+" @"+f.getEntryPoint()+"  table=0x"+Long.toHexString(tab)+"  index="+idx);
  Map<Long,Integer> first=new LinkedHashMap<>(); int i=0;
  for(;i<256;i++){ long v; try{ v=currentProgram.getMemory().getInt(sp.getAddress(tab+i*4L))&0xffffffffL; }catch(Exception e){break;}
   if(v<0x14d00||v>0x17ffff||(v&1)!=0) break; first.putIfAbsent(v,i); }
  o.println("   entries="+i+" distinct="+first.size()+"  (states~"+(i/4)+")");
  StringBuilder row=new StringBuilder();
  for(Map.Entry<Long,Integer> e: first.entrySet()){ Address t=sp.getAddress(e.getKey());
   if(getInstructionAt(t)==null) new DisassembleCommand(t,null,true).applyTo(currentProgram);
   Function g=getFunctionAt(t); if(g==null) g=createFunction(t,null);
   String nm=String.format("%s_a%02x",tn,e.getValue());
   if(g!=null){ if(g.getName().startsWith("FUN_")||g.getName().startsWith("LAB_")) { try{ g.setName(nm,SourceType.USER_DEFINED);}catch(Exception ex){} } made++; }
   else createLabel(t,nm,true);
   row.append(String.format("      [%02x] %s %s\n", e.getValue(), t, g==null?nm+"(label)":g.getName())); }
  o.print(row); }
 o.println("functions defined/named: "+made); di.dispose(); o.close(); }}
