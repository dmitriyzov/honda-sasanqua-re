// AddMemRefs.java - add uninitialized memory blocks (if missing) and then create references
// with ONLY the constant-propagation analyzer (no function creation/splitting, unlike
// AnalyzeAll - safe to run after FixCA850Glue). Args: [name start len volatile(0/1)]...
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.plugin.core.analysis.ConstantPropagationAnalyzer;
import ghidra.app.util.importer.MessageLog;
import ghidra.program.model.address.*;
import ghidra.program.model.mem.*;
public class AddMemRefs extends GhidraScript { public void run() throws Exception {
  String[] a = getScriptArgs(); AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
  Memory M = currentProgram.getMemory();
  for (int i = 0; i + 3 < a.length; i += 4) {
    Address s = sp.getAddress(Long.decode(a[i+1])); long len = Long.decode(a[i+2]);
    if (M.getBlock(s) != null) { println("exists: " + M.getBlock(s).getName() + " @" + s); continue; }
    MemoryBlock b = M.createUninitializedBlock(a[i], s, len, false);
    b.setRead(true); b.setWrite(true); b.setVolatile(a[i+3].equals("1"));
    println("created " + a[i] + " " + s + " len 0x" + Long.toHexString(len));
  }
  long before = countRefs();
  ConstantPropagationAnalyzer cp = new ConstantPropagationAnalyzer();
  cp.added(currentProgram, M.getExecuteSet().isEmpty() ? M.getLoadedAndInitializedAddressSet() : M.getExecuteSet(), monitor, new MessageLog());
  println("memory references: before " + before + " after " + countRefs() + "  functions " + currentProgram.getFunctionManager().getFunctionCount());
}
  long countRefs() { long n = 0; var it = currentProgram.getReferenceManager().getReferenceSourceIterator(currentProgram.getMinAddress(), true);
    while (it.hasNext()) { var ad = it.next(); for (var r : currentProgram.getReferenceManager().getReferencesFrom(ad)) if (r.isMemoryReference()) n++; } return n; }
}
