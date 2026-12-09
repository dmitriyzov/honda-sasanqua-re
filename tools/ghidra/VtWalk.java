// VtWalk.java - from class-name substrings, find vtable(s) by memory-scan (not references):
// name string -> TD(name-8); scan mem for ptr==TD => COL candidate=loc-0xC (if COL+0xC==TD);
// scan mem for ptr==COL => vtable=loc+4; dump vtable method ptrs; decompile each method.
// Also decompile functions that reference each vtable (ctors). Args: <outfile> <substr> [substr..]
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.decompiler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;
import java.io.*;
import java.util.*;

public class VtWalk extends GhidraScript {
    Memory M; AddressFactory AF;
    long rd(long a){ try{ return M.getInt(AF.getDefaultAddressSpace().getAddress(a))&0xffffffffL; }catch(Exception e){ return -1; } }
    boolean inMem(long a){ try{ return M.contains(AF.getDefaultAddressSpace().getAddress(a)); }catch(Exception e){ return false; } }
    List<Long> scanFor(long val){ List<Long> r=new ArrayList<>();
        for (MemoryBlock b: M.getBlocks()){ if(!b.isInitialized())continue; Address at=b.getStart(),end=b.getEnd();
            while(at.compareTo(end)<0){ try{ if((M.getInt(at)&0xffffffffL)==val) r.add(at.getOffset()); }catch(Exception e){break;} at=at.add(4);} }
        return r; }
    public void run() throws Exception {
        M=currentProgram.getMemory(); AF=currentProgram.getAddressFactory();
        String[] a=getScriptArgs();
        PrintWriter o=new PrintWriter(new FileWriter(a[0]));
        Listing L=currentProgram.getListing();
        DecompInterface di=new DecompInterface(); di.openProgram(currentProgram);
        var FM=currentProgram.getFunctionManager();
        Set<Function> methods=new LinkedHashSet<>();
        for (Data d: L.getDefinedData(true)){
            if(!d.hasStringValue())continue; String s=String.valueOf(d.getValue());
            boolean m=false; for(int i=1;i<a.length;i++) if(s.contains(a[i])) m=true; if(!m)continue;
            long td=d.getAddress().subtract(8).getOffset();
            o.println("\n########## "+s+"  TD="+Long.toHexString(td));
            for(long colRef: scanFor(td)){ long col=colRef-0xC; if(rd(col+0xC)!=td) continue;
                o.println("  COL="+Long.toHexString(col)+" (sig="+Long.toHexString(rd(col))+")");
                for(long vtRef: scanFor(col)){ long vt=vtRef+4;
                    o.println("    vtable="+Long.toHexString(vt));
                    for(int k=0;k<60;k++){ long p=rd(vt+k*4); if(p==-1||!inMem(p))break;
                        Function fn=FM.getFunctionContaining(AF.getDefaultAddressSpace().getAddress(p));
                        if(fn==null) fn=createFunction(AF.getDefaultAddressSpace().getAddress(p),null);
                        o.println("      vt["+k+"] "+Long.toHexString(p)+" "+(fn==null?"?":fn.getName()));
                        if(fn!=null) methods.add(fn);
                        // stop if a label starts a new vtable after k>0
                    }
                }
            }
        }
        o.println("\n============ METHOD DECOMPILES ============");
        for(Function f: methods){ o.println("\n==== "+f.getName()+" @"+f.getEntryPoint()+" ====");
            var z=di.decompileFunction(f,60,monitor); if(z!=null&&z.getDecompiledFunction()!=null) o.println(z.getDecompiledFunction().getC()); }
        di.dispose(); o.close();
    }
}
