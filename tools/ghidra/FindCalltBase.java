// FindCalltBase.java  args: <outfile>
// Brute-force the CA850 callt table base (CTBP): the single address A such that, for the
// callt indices observed in the code, A + u16@(A + idx*2) lands on a function entry.
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import java.io.*;
import java.util.*;
public class FindCalltBase extends GhidraScript {
    public void run() throws Exception {
        PrintWriter o = new PrintWriter(new FileWriter(getScriptArgs()[0]));
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        long LO=0x14f00L, HI=0x17ffffL;
        int[] idx = {0,2,4,0x14,0x16,0x1c,0x1e,0x22,0x38,0x3a,0x3e,0x50,0x52};
        FunctionManager fm = currentProgram.getFunctionManager();
        List<long[]> hits = new ArrayList<>(); // base, score
        for (long A=LO; A<=HI-0xa8; A+=2) {
            int fe=0, inRange=0, bad=0;
            for (int i : idx) {
                int off = getShort(sp.getAddress(A + i*2)) & 0xffff;
                long tgt = A + off;
                if (tgt<LO || tgt>HI) { bad++; continue; }
                inRange++;
                if (fm.getFunctionAt(sp.getAddress(tgt)) != null) fe++;
            }
            if (bad==0 && fe>=10) hits.add(new long[]{A, fe, inRange});
        }
        o.println("candidate CTBP bases (bad==0, >=10 func-entry targets):");
        for (long[] h : hits) o.printf("  CTBP=%08x  funcEntryTargets=%d/%d%n", h[0], h[1], h[2]);
        if (hits.size()>=1) {
            long A = hits.get(0)[0];
            o.println("\n-- resolve all indices for first candidate "+String.format("%08x",A)+" --");
            for (int i=0;i<0x54;i++){
                int off = getShort(sp.getAddress(A + i*2)) & 0xffff;
                long tgt = A + off;
                Function f = (tgt>=LO&&tgt<=HI)? fm.getFunctionAt(sp.getAddress(tgt)) : null;
                o.printf("  callt 0x%02x -> %08x %s%n", i, tgt, f==null?"":f.getName());
            }
        }
        o.close();
        println("FindCalltBase wrote "+getScriptArgs()[0]+" hits="+hits.size());
    }
}
