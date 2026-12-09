// ScanWords.java - find every 32-bit LE word (any 2-byte alignment) equal to given values,
// and every instruction whose scalar/pcode constant equals them. Args: <outfile> <hex> [hex..]
// @category CRV
import ghidra.app.script.GhidraScript; import ghidra.program.model.mem.*; import ghidra.program.model.address.*;
import ghidra.program.model.listing.*; import ghidra.program.model.pcode.*; import java.io.*; import java.util.*;
public class ScanWords extends GhidraScript { public void run() throws Exception {
 String[] a=getScriptArgs(); PrintWriter o=new PrintWriter(new FileWriter(a[0]));
 Set<Long> want=new HashSet<>(); for(int i=1;i<a.length;i++) want.add(Long.parseLong(a[i].replace("0x",""),16));
 Memory M=currentProgram.getMemory();
 for(MemoryBlock b: M.getBlocks()){ if(!b.isInitialized())continue; Address at=b.getStart(), end=b.getEnd();
  while(at.compareTo(end)<0){ try{ long v=M.getInt(at)&0xffffffffL; if(want.contains(v)){
     Function f=getFunctionContaining(at); o.println("WORD "+Long.toHexString(v)+" @"+at+(f==null?" (data)":" in "+f.getName())); } }catch(Exception e){break;} at=at.add(2);} }
 InstructionIterator it=currentProgram.getListing().getInstructions(true);
 while(it.hasNext()){ Instruction ins=it.next();
  for(PcodeOp op: ins.getPcode()) for(Varnode vn: op.getInputs()) if(vn.isConstant() && want.contains(vn.getOffset()&0xffffffffL)){
    Function f=getFunctionContaining(ins.getAddress()); o.println("CONST "+Long.toHexString(vn.getOffset())+" @"+ins.getAddress()+" "+ins+(f==null?"":" in "+f.getName())); } }
 o.close(); }}
