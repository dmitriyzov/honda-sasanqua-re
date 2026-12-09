import ghidra.app.script.GhidraScript; import ghidra.app.decompiler.*; import ghidra.program.model.listing.*;
public class DecompAtList extends GhidraScript { public void run() throws Exception {
 String[] a=getScriptArgs(); DecompInterface di=new DecompInterface(); di.openProgram(currentProgram);
 for(int i=0;i<a.length;i++){ var ad=currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(a[i]);
  Function f=getFunctionContaining(ad); if(f==null){println("no fn @"+a[i]);continue;}
  println("\n==== "+f.getName()+" @"+f.getEntryPoint()+" ====");
  var z=di.decompileFunction(f,60,monitor); if(z!=null&&z.getDecompiledFunction()!=null) println(z.getDecompiledFunction().getC()); }
 di.dispose(); }}
