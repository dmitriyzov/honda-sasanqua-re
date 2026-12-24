// For each target addr, disassemble a window, scan back to the SH4 prologue
// (0x4f22 sts.l pr,@-r15  or 0x2fe6 mov.l r14,@-r15) that follows a terminator
// (rts 0x000b / padding), create the function there, decompile it. Args: <out> <hexaddr>...
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import java.io.*; import java.util.*;
public class ScanBackDecomp extends GhidraScript {
  public void run() throws Exception {
    String[] a = getScriptArgs();
    PrintWriter o = new PrintWriter(new FileWriter(a[0]));
    DecompInterface di = new DecompInterface(); di.openProgram(currentProgram);
    Set<Long> done = new HashSet<>();
    for (int i=1;i<a.length;i++){
      Address t = currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(a[i]);
      // disassemble a window before/around
      try { disassemble(t.subtract(0x400)); } catch(Exception e){}
      Address pro=null;
      for (long d=0; d<0x400; d+=2){
        Address p=t.subtract(d);
        int hw; try{ hw=getShort(p)&0xffff; }catch(Exception e){ break; }
        if (hw==0x4f22 || hw==0x2fe6){
          int prev; try{ prev=getShort(p.subtract(2))&0xffff; }catch(Exception e){ prev=0; }
          if (prev==0x000b || prev==0x0009 || prev==0x0000 || prev==0xffff){ pro=p; break; }
        }
      }
      if (pro==null){ o.println("// no prologue found before "+a[i]); continue; }
      if (!done.add(pro.getOffset())) continue;
      Function f=getFunctionContaining(pro);
      if (f==null){ try{ disassemble(pro); f=createFunction(pro,null);}catch(Exception e){} }
      if (f==null){ o.println("// create failed at "+pro+" (for "+a[i]+")"); continue; }
      o.println("\n==== "+f.getName()+" @"+f.getEntryPoint()+" (target "+a[i]+") covers="+f.getBody().contains(t)+" ====");
      DecompileResults z=di.decompileFunction(f,60,monitor);
      if (z!=null && z.getDecompiledFunction()!=null) o.println(z.getDecompiledFunction().getC());
    }
    di.dispose(); o.close();
  }
}
