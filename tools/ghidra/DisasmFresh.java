// DisasmFresh.java - disassemble raw bytes in [start,end) with a fresh pseudo-disassembler (no listing changes). Args: <start> <end>
import ghidra.app.script.GhidraScript; import ghidra.app.util.PseudoDisassembler; import ghidra.app.util.PseudoInstruction;
public class DisasmFresh extends GhidraScript { public void run() throws Exception {
 var sp=currentProgram.getAddressFactory().getDefaultAddressSpace(); long s=Long.decode(getScriptArgs()[0]), e=Long.decode(getScriptArgs()[1]);
 PseudoDisassembler pd=new PseudoDisassembler(currentProgram); long a=s;
 while(a<e){ PseudoInstruction pi=null; try{ pi=pd.disassemble(sp.getAddress(a)); }catch(Exception x){}
  if(pi==null){ println(String.format("%06x  ??",a)); a+=2; continue; }
  println(String.format("%06x  %s",a,pi.toString())); a+=pi.getLength(); } }}
