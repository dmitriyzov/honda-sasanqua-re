// SfrByFunc.java  args: <outfile>
// For every function that references an off-image (SFR) address, list the SFR blocks it
// touches (base & 0xffffff00) with counts. Groups the peripheral drivers by function.
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;
public class SfrByFunc extends GhidraScript {
    public void run() throws Exception {
        PrintWriter o = new PrintWriter(new FileWriter(getScriptArgs()[0]));
        long LO=0x14d00L, HI=0x17ffffL;
        TreeMap<String,TreeMap<Long,Integer>> fnBlocks = new TreeMap<>();
        InstructionIterator it = currentProgram.getListing().getInstructions(true);
        while(it.hasNext()){
            Instruction ins=it.next();
            for(Reference r: ins.getReferencesFrom()){
                if(!r.getReferenceType().isData()) continue;
                Address t=r.getToAddress();
                if(!t.getAddressSpace().isMemorySpace()) continue;
                long off=t.getOffset();
                if((off>=LO&&off<=HI)||off<0x100000L) continue;
                Function f=getFunctionContaining(ins.getAddress());
                String fn=(f==null?"?":f.getName());
                fnBlocks.computeIfAbsent(fn,x->new TreeMap<>()).merge(off & 0xffffff00L,1,Integer::sum);
            }
        }
        o.println("function : { sfr-block : count }");
        for(var e: fnBlocks.entrySet()){
            StringBuilder sb=new StringBuilder();
            for(var b: e.getValue().entrySet()) sb.append(String.format("%08x:%d  ", b.getKey(), b.getValue()));
            o.printf("%-28s %s%n", e.getKey(), sb);
        }
        o.close();
        println("SfrByFunc wrote "+getScriptArgs()[0]);
    }
}
