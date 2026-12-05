// CalltSolve.java  args: <outfile>
// Decisively pin the CA850 CTBP (callt table base) and dump the index->target map.
// V850 callt imm6:  target = CTBP + u16[CTBP + imm6*2]   (table of 64 u16 displacements)
// Method: collect EVERY callt immediate actually used in the code, then brute-force the
// base A in image range; score each A by how many USED indices resolve to a real function
// entry (and how many are merely in-range). The true CTBP maximizes func-entry hits across
// the real index distribution, not a guessed subset. Then dump all 64 slots for the winner.
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.scalar.*;
import java.io.*;
import java.util.*;
public class CalltSolve extends GhidraScript {
    public void run() throws Exception {
        PrintWriter o = new PrintWriter(new FileWriter(getScriptArgs()[0]));
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        FunctionManager fm = currentProgram.getFunctionManager();
        long LO=0x14f00L, HI=0x17ffffL;

        // 1) collect every callt immediate used in the program, with counts + example sites
        TreeMap<Integer,Integer> useCount = new TreeMap<>();
        TreeMap<Integer,String> example = new TreeMap<>();
        InstructionIterator it = currentProgram.getListing().getInstructions(true);
        int totalCallt=0;
        while (it.hasNext()) {
            Instruction ins = it.next();
            if (!ins.getMnemonicString().toLowerCase().startsWith("callt")) continue;
            Integer imm=null;
            for (int i=0;i<ins.getNumOperands();i++)
                for (Object ob: ins.getOpObjects(i))
                    if (ob instanceof Scalar) imm=(int)((Scalar)ob).getUnsignedValue();
            if (imm==null) continue;
            totalCallt++;
            useCount.merge(imm,1,Integer::sum);
            example.putIfAbsent(imm, ins.getAddress().toString());
        }
        o.println("total callt instructions: "+totalCallt+"  distinct indices: "+useCount.size());
        o.println("used indices (idx:count): ");
        StringBuilder ub=new StringBuilder();
        for (var e:useCount.entrySet()) ub.append(String.format("0x%02x:%d  ",e.getKey(),e.getValue()));
        o.println("  "+ub);

        int[] used = new int[useCount.size()];
        { int k=0; for (int i:useCount.keySet()) used[k++]=i; }
        int maxIdx=0; for(int i:used) maxIdx=Math.max(maxIdx,i);

        // 2) brute force base; score by func-entry hits over USED indices
        o.println("\n=== candidate bases (scored over the "+used.length+" real used indices) ===");
        List<long[]> ranked = new ArrayList<>();
        for (long A=LO; A<=HI-(maxIdx*2+2); A+=2) {
            int fe=0, inr=0, bad=0;
            for (int i: used) {
                int off = getShort(sp.getAddress(A + i*2L)) & 0xffff;
                long tgt = A + off;
                if (tgt<LO || tgt>HI) { bad++; continue; }
                inr++;
                if (fm.getFunctionAt(sp.getAddress(tgt)) != null) fe++;
            }
            // require every used index in range, and a high func-entry rate
            if (bad==0 && fe >= (int)Math.ceil(used.length*0.6)) ranked.add(new long[]{A,fe,inr});
        }
        ranked.sort((x,y)-> x[1]!=y[1]? Long.compare(y[1],x[1]) : Long.compare(x[0],y[0]));
        int show=Math.min(ranked.size(),20);
        for (int r=0;r<show;r++){
            long[] h=ranked.get(r);
            o.printf("  CTBP=%08x  funcEntry=%d/%d  inRange=%d%n", h[0],h[1],used.length,h[2]);
        }
        o.println("  (total candidates meeting bar: "+ranked.size()+")");
        if (ranked.isEmpty()) { o.close(); println("no candidate"); return; }

        // 3) full 64-slot dump for the top candidate, marking used indices
        long A = ranked.get(0)[0];
        o.printf("%n=== FULL callt table for winner CTBP=%08x ===%n", A);
        for (int i=0;i<64;i++){
            int off = getShort(sp.getAddress(A + i*2L)) & 0xffff;
            long tgt = A + off;
            boolean inRange = tgt>=LO && tgt<=HI;
            Function f = inRange? fm.getFunctionAt(sp.getAddress(tgt)) : null;
            Function fc = (f==null && inRange)? getFunctionContaining(sp.getAddress(tgt)) : null;
            String u = useCount.containsKey(i)? ("  USED x"+useCount.get(i)+" eg "+example.get(i)) : "";
            String tgtName = f!=null? f.getName() : (fc!=null? ("(in "+fc.getName()+"+"+(tgt-fc.getEntryPoint().getOffset())+")") : (inRange?"<no func>":"<OUT OF RANGE>"));
            o.printf("  callt 0x%02x -> %08x  %s%s%n", i, tgt, tgtName, u);
        }
        o.close();
        println("CalltSolve wrote "+getScriptArgs()[0]+" winner="+String.format("%08x",A));
    }
}
