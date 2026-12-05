// Disassemble (if needed) and print instructions in [start,end). Args: <outfile> <start> <end>
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import java.io.*;
public class DisasmRange extends GhidraScript {
    public void run() throws Exception {
        String[] a = getScriptArgs();
        PrintWriter o = new PrintWriter(new FileWriter(a[0]));
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        Address s = sp.getAddress(a[1]), e = sp.getAddress(a[2]);
        Address p = s;
        while (p.compareTo(e) < 0) {
            Instruction ins = getInstructionAt(p);
            if (ins == null) { disassemble(p); ins = getInstructionAt(p); }
            if (ins == null) { o.println(p + "  ?? " + String.format("%04x", getShort(p) & 0xffff)); p = p.add(2); continue; }
            Function f = getFunctionContaining(p);
            o.println(p + "  " + ins + (f != null && f.getEntryPoint().equals(p) ? "    <== " + f.getName() : ""));
            p = p.add(ins.getLength());
        }
        o.close();
    }
}
