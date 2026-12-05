// Chain2.java  args: <outfile> <startAddr> [maxFuncs]
// Forward reachability following BOTH calls (jarl) AND unconditional jumps/branches to
// other functions (trampolines, tail calls). Ignores callt (compiler glue). Reports every
// reachable function that directly references an off-image SFR, with a call path, and flags
// the serial pages (fffffa00/fffffd00) and CAN (03fec).
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import java.io.*;
import java.util.*;
public class Chain2 extends GhidraScript {
    long LO=0x14d00L, HI=0x17ffffL;
    public void run() throws Exception {
        String[] a=getScriptArgs();
        PrintWriter o=new PrintWriter(new FileWriter(a[0]));
        AddressSpace sp=currentProgram.getAddressFactory().getDefaultAddressSpace();
        int maxF=a.length>2?Integer.parseInt(a[2]):2000;
        Function start=getFunctionContaining(sp.getAddress(a[1]));
        o.println("START "+a[1]+" -> "+(start==null?"?":start.getName()));
        Deque<Function> stack=new ArrayDeque<>(); Set<Function> seen=new HashSet<>();
        Map<Function,Function> parent=new HashMap<>();
        TreeMap<Long,Function> sfr=new TreeMap<>();
        stack.push(start); seen.add(start); parent.put(start,null);
        int visited=0;
        Listing lst=currentProgram.getListing();
        while(!stack.isEmpty() && visited<maxF){
            Function f=stack.pop(); visited++;
            for(Instruction ins=lst.getInstructionAt(f.getEntryPoint());
                ins!=null && getFunctionContaining(ins.getAddress())==f; ins=ins.getNext()){
                String m=ins.getMnemonicString().toLowerCase();
                if(m.startsWith("callt")) continue;              // compiler glue - skip
                for(Reference r:ins.getReferencesFrom()){
                    Address t=r.getToAddress();
                    if(!t.getAddressSpace().isMemorySpace()) continue;
                    long off=t.getOffset();
                    RefType rt=r.getReferenceType();
                    boolean follow = rt.isCall() || rt.isJump();   // calls + (un)conditional jumps
                    if(follow && off>=LO && off<=HI){
                        Function g=getFunctionAt(t); if(g==null) g=getFunctionContaining(t);
                        if(g!=null && g!=f && !seen.contains(g)){ seen.add(g); parent.put(g,f); stack.push(g); }
                    } else if(rt.isData() && (off<LO||off>HI) && off>=0x100000L){
                        sfr.putIfAbsent(off,f);
                    }
                }
            }
        }
        o.println("functions visited: "+visited+(visited>=maxF?" (CAP)":""));
        TreeMap<Long,Integer> byBlk=new TreeMap<>();
        for(Long off:sfr.keySet()) byBlk.merge(off&0xffffff00L,1,Integer::sum);
        o.println("\n=== SFR pages reachable from start ===");
        for(var e:byBlk.entrySet()){
            long blk=e.getKey();
            String tag = (blk>=0x03fec000L&&blk<0x03fed000L)?"  <<< CAN/B-CAN":
                         (blk==0xfffffa00L||blk==0xfffffd00L)?"  <<< SERIAL":"";
            o.printf("  %08x : %d%s%n", blk, e.getValue(), tag);
        }
        o.println("\n=== serial/CAN addrs with path ===");
        for(Long off:sfr.keySet()){
            long blk=off&0xffffff00L;
            if(!((blk>=0x03fec000L&&blk<0x03fed000L)||blk==0xfffffa00L||blk==0xfffffd00L||blk==0xfffff500L||blk==0xfffff600L)) continue;
            Function f=sfr.get(off); StringBuilder p=new StringBuilder();
            for(Function q=f;q!=null;q=parent.get(q)) p.insert(0,q.getName()+(parent.get(q)!=null?" <- ":""));
            o.printf("%08x  %s%n    %s%n", off, f.getName(), p);
        }
        o.close(); println("Chain2 wrote "+a[0]+" visited="+visited);
    }
}
