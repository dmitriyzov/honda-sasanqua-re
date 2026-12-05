// Chain.java  args: <outfile> <startAddr> [maxFuncs]
// Forward DFS over the call graph from start. Follows callt thunks. For every reachable
// function, records any off-image (SFR / peripheral) data references, and prints the ones
// that touch peripherals, plus a shortest call path to each peripheral address.
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;

public class Chain extends GhidraScript {
    long LO=0x14d00L, HI=0x17ffffL;
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        int maxF = a.length>2 ? Integer.parseInt(a[2]) : 600;
        Function start = getFunctionContaining(sp.getAddress(a[1]));
        o.println("START " + a[1] + " -> " + (start==null?"?":start.getName()));
        Deque<Function> stack = new ArrayDeque<>();
        Set<Function> seen = new HashSet<>();
        Map<Function,Function> parent = new HashMap<>();
        TreeMap<Long,Function> sfrHit = new TreeMap<>();   // sfr addr -> first func that hit it
        stack.push(start); seen.add(start); parent.put(start,null);
        int visited=0;
        while(!stack.isEmpty() && visited<maxF){
            Function f = stack.pop(); visited++;
            Listing lst = currentProgram.getListing();
            for (Instruction ins = lst.getInstructionAt(f.getEntryPoint());
                 ins!=null && getFunctionContaining(ins.getAddress())==f; ins = ins.getNext()){
                for (Reference r : ins.getReferencesFrom()){
                    Address t = r.getToAddress();
                    if(!t.getAddressSpace().isMemorySpace()) continue;
                    long off=t.getOffset();
                    if(r.getReferenceType().isCall()){
                        Function g = getFunctionAt(t);
                        if(g==null) g=getFunctionContaining(t);
                        if(g!=null && !seen.contains(g)){ seen.add(g); parent.put(g,f); stack.push(g); }
                    } else if(r.getReferenceType().isData() && (off<LO||off>HI) && off>=0x100000L){
                        sfrHit.putIfAbsent(off, f);
                    }
                }
            }
        }
        o.println("functions visited: " + visited + (visited>=maxF?" (HIT CAP)":""));
        o.println("\n=== peripheral (off-image) addresses reachable from start ===");
        TreeMap<Long,Integer> byBlk = new TreeMap<>();
        for(Long off: sfrHit.keySet()) byBlk.merge(off & 0xffff0000L,1,Integer::sum);
        o.println("--- by block ---");
        for(var e: byBlk.entrySet()) o.printf("  %08x0000-range : %d distinct addrs%n", e.getKey()>>16, e.getValue());
        o.println("--- each addr : first-hit function : call path from start ---");
        for(Long off: sfrHit.keySet()){
            Function f = sfrHit.get(off);
            StringBuilder path=new StringBuilder();
            for(Function p=f;p!=null;p=parent.get(p)) path.insert(0, p.getName()+(parent.get(p)!=null?" <- ":""));
            o.printf("%08x  %s%n      %s%n", off, f.getName(), path.toString());
        }
        o.close();
        println("Chain wrote " + a[0]);
    }
}
