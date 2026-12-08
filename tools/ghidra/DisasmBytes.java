// DisasmBytes.java - print address, raw hex bytes, and mnemonic for each instruction in a range.
// For authoring binary patches (need exact bytes + encodings). Args: <startHex> <endHex>
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.listing.*;

public class DisasmBytes extends GhidraScript {
    public void run() throws Exception {
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        long s = Long.parseLong(getScriptArgs()[0].replace("0x",""),16);
        long e = Long.parseLong(getScriptArgs()[1].replace("0x",""),16);
        Listing lst = currentProgram.getListing();
        InstructionIterator it = lst.getInstructions(sp.getAddress(s), true);
        while (it.hasNext()) {
            Instruction ins = it.next();
            if (ins.getAddress().getOffset() > e) break;
            byte[] b = ins.getBytes();
            StringBuilder hex = new StringBuilder();
            for (byte x : b) hex.append(String.format("%02x", x & 0xff));
            println(String.format("%s  %-10s  %s", ins.getAddress(), hex.toString(), ins.toString()));
        }
    }
}
