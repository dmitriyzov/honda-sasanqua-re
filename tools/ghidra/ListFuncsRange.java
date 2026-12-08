// ListFuncsRange.java - list function entries + body size in a VA range.
// Args: <startHex> <endHex>
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.*;
import ghidra.program.model.listing.*;

public class ListFuncsRange extends GhidraScript {
    public void run() throws Exception {
        AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        long s = Long.parseLong(getScriptArgs()[0].replace("0x",""),16);
        long e = Long.parseLong(getScriptArgs()[1].replace("0x",""),16);
        FunctionIterator fi = currentProgram.getFunctionManager().getFunctions(sp.getAddress(s), true);
        while (fi.hasNext()) {
            Function f = fi.next();
            long a = f.getEntryPoint().getOffset();
            if (a > e) break;
            println(String.format("%s  size=%d", f.getEntryPoint(), f.getBody().getNumAddresses()));
        }
    }
}
