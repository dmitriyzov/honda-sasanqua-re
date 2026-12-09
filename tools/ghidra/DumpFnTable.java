// DumpFnTable.java - dump N 32-bit entries from addr, resolve each to containing function and
// whether it's a thunk (and its target). Args: <addrHex> <count>
// @category CRV
import ghidra.app.script.GhidraScript; import ghidra.program.model.listing.*; import ghidra.program.model.address.*;
public class DumpFnTable extends GhidraScript { public void run() throws Exception {
 String[] a=getScriptArgs(); AddressSpace sp=currentProgram.getAddressFactory().getDefaultAddressSpace();
 long base=Long.parseLong(a[0].replace("0x",""),16); int n=Integer.parseInt(a[1]);
 for(int i=0;i<n;i++){ Address at=sp.getAddress(base+i*4L); long v=currentProgram.getMemory().getInt(at)&0xffffffffL;
  Function f=null; try{ f=getFunctionContaining(sp.getAddress(v)); }catch(Exception e){}
  String t=""; if(f!=null && f.isThunk() && f.getThunkedFunction(false)!=null) t=" => "+f.getThunkedFunction(false).getName();
  println(String.format("[%02x] @%s  %08x  %s%s", i, at, v, f==null?"-":(f.getName()+(f.getEntryPoint().getOffset()==v?"":"+"+Long.toHexString(v-f.getEntryPoint().getOffset()))), t)); } }}
