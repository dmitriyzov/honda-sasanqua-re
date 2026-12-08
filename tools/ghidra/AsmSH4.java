// AsmSH4.java - assemble SH4 instructions at a given address and print the bytes.
// Verifies hand-written stubs against Ghidra's own assembler. Does NOT modify the program.
// Args: <addrHex> then one instruction string per arg (quote each). Assembles sequentially.
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.plugin.assembler.*;
import ghidra.program.model.address.*;

public class AsmSH4 extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        long at = Long.parseLong(a[0].replace("0x",""),16);
        Assembler asm = Assemblers.getAssembler(currentProgram);
        for (int i=1;i<a.length;i++) {
            Address ad = sp.getAddress(at);
            try {
                byte[] b = asm.assembleLine(ad, a[i]);
                StringBuilder hex = new StringBuilder();
                for (byte x : b) hex.append(String.format("%02x", x & 0xff));
                println(String.format("0x%06x  %-10s  %s", at, hex.toString(), a[i]));
                at += b.length;
            } catch (Exception e) {
                println(String.format("0x%06x  ASM-FAIL   %s   (%s)", at, a[i], e.getMessage()));
                at += 2;
            }
        }
    }
}
