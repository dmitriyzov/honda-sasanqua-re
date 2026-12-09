// SetGpTp.java - V850/CA850: create internal-RAM block if missing, set gp/tp (and ep) register
// context over all initialized code blocks, then re-run auto-analysis so gp/tp-relative
// accesses become absolute addresses with references.  Args: <gpHex> <tpHex> <ramStart> <ramLen> [reanalyze:1/0]
// @category CRV
import ghidra.app.script.GhidraScript; import ghidra.program.model.address.*; import ghidra.program.model.mem.*;
import ghidra.program.model.lang.*; import ghidra.program.model.listing.*; import java.math.BigInteger;
public class SetGpTp extends GhidraScript { public void run() throws Exception {
 String[] a=getScriptArgs(); long gp=Long.decode(a[0]), tp=Long.decode(a[1]), rs=Long.decode(a[2]), rl=Long.decode(a[3]);
 boolean re=a.length<5||a[4].equals("1");
 AddressSpace sp=currentProgram.getAddressFactory().getDefaultAddressSpace(); Memory M=currentProgram.getMemory();
 println("blocks before:"); for(MemoryBlock b: M.getBlocks()) println("  "+b.getName()+" "+b.getStart()+"-"+b.getEnd()+" init="+b.isInitialized());
 Address ra=sp.getAddress(rs);
 if(M.getBlock(ra)==null){ MemoryBlock nb=M.createUninitializedBlock("iRAM",ra,rl,false); nb.setRead(true); nb.setWrite(true); nb.setVolatile(false); println("created iRAM "+ra+" len 0x"+Long.toHexString(rl)); }
 ProgramContext pc=currentProgram.getProgramContext();
 Register rgp=pc.getRegister("gp"), rtp=pc.getRegister("tp");
 for(MemoryBlock b: M.getBlocks()){ if(!b.isInitialized()||!b.isExecute() && !b.getName().toLowerCase().contains("ram") && b.getStart().getOffset()>0x200000) continue;
  if(b.getStart().getOffset()>=0x200000) continue;
  pc.setValue(rgp,b.getStart(),b.getEnd(),BigInteger.valueOf(gp)); pc.setValue(rtp,b.getStart(),b.getEnd(),BigInteger.valueOf(tp));
  println("set gp=0x"+Long.toHexString(gp)+" tp=0x"+Long.toHexString(tp)+" over "+b.getName()+" "+b.getStart()+"-"+b.getEnd()); }
 if(re){ println("re-analyzing..."); analyzeAll(currentProgram); println("analysis done"); } }}
