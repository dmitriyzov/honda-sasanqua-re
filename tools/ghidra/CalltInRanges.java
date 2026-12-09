import ghidra.app.script.GhidraScript; import ghidra.program.model.listing.*;
public class CalltInRanges extends GhidraScript { public void run() throws Exception {
 var sp=currentProgram.getAddressFactory().getDefaultAddressSpace(); String[] a=getScriptArgs(); int tot=0;
 for(int i=0;i+1<a.length;i+=2){ long s=Long.decode(a[i]), e=Long.decode(a[i+1]); int pro=0,epi=0;
  for(Instruction ins: currentProgram.getListing().getInstructions(sp.getAddress(s),true)){ if(ins.getAddress().getOffset()>=e)break;
   if(ins.getMnemonicString().equalsIgnoreCase("callt")){ var sc=ins.getScalar(0); if(sc!=null&&sc.getUnsignedValue()<0x1e)pro++; else epi++; } }
  println(String.format("%x-%x prologue %d epilogue %d",s,e,pro,epi)); tot+=pro; }
 println("total prologue in ranges "+tot); }}
