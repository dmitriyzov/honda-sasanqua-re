// MemProbe.java - dump 32 bytes at each given addr, and search all initialized memory for a
// given 32-bit LE value. Args: <searchHexVal> <addr> [addr...]
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;

public class MemProbe extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        Memory M = currentProgram.getMemory();
        AddressFactory AF = currentProgram.getAddressFactory();
        long want = Long.parseLong(a[0].replace("0x",""),16);
        println("endian big? " + currentProgram.getLanguage().isBigEndian());
        for (int i=1;i<a.length;i++) {
            Address at = AF.getDefaultAddressSpace().getAddress(Long.parseLong(a[i].replace("0x",""),16));
            StringBuilder sb = new StringBuilder();
            for (int k=0;k<32;k++){ try{ sb.append(String.format("%02x ", M.getByte(at.add(k))&0xff)); }catch(Exception e){sb.append("?? ");}}
            println("DUMP "+at+": "+sb);
            for (int k=0;k<8;k++){ try{ println("   +"+(k*4)+" int="+String.format("%08x", M.getInt(at.add(k*4))&0xffffffffL)); }catch(Exception e){} }
        }
        println("searching for LE value "+String.format("%08x",want)+" ...");
        int found=0;
        for (MemoryBlock b : M.getBlocks()) {
            if (!b.isInitialized()) continue;
            Address at=b.getStart(), end=b.getEnd();
            while (at.compareTo(end)<0) {
                try { if ((M.getInt(at)&0xffffffffL)==want){ println("  HIT at "+at); if(++found>20){println("  ...>20, stop");return;} } }
                catch(Exception e){ break; }
                at=at.add(4);
            }
        }
        println("total hits="+found);
    }
}
