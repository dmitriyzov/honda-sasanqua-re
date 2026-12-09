// ApplyTypes.java - parse a C header (structs/typedefs) and install the composites into the
// program's data type manager under /CRV, REPLACING older versions (idempotent).
// 1-byte char fields are retyped to Ghidra 'byte' so the decompiler prints hex, not '5'.
// Parses into a scratch DTM first (parsing straight into the program collides on re-runs).
// Args: <header.h>
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.util.cparser.C.CParser;
import ghidra.program.model.data.*;
import java.nio.file.*;
import java.util.*;

public class ApplyTypes extends GhidraScript {
    public void run() throws Exception {
        String src = new String(Files.readAllBytes(Paths.get(getScriptArgs()[0])));
        DataTypeManager dtm = currentProgram.getDataTypeManager();
        StandAloneDataTypeManager scratch = new StandAloneDataTypeManager("crv-parse");
        CategoryPath cat = new CategoryPath("/CRV");
        int n = 0;
        int tx = scratch.startTransaction("parse");
        try {
            CParser p = new CParser(scratch, true, null);
            p.parse(src);
            for (DataType dt : p.getComposites().values()) {
                DataType copy = dt.copy(scratch);
                copy.setCategoryPath(cat);
                if (copy instanceof Structure) {
                    Structure s = (Structure) copy;
                    for (DataTypeComponent c : s.getDefinedComponents()) {
                        DataType t = c.getDataType();
                        if (t instanceof CharDataType || t.getName().equals("uchar") || t.getName().equals("unsigned char"))
                            s.replace(c.getOrdinal(), ByteDataType.dataType, 1, c.getFieldName(), c.getComment());
                    }
                }
                // drop stray root-level copies left by older versions of this script
                DataType stray = dtm.getDataType(CategoryPath.ROOT, dt.getName());
                if (stray != null) dtm.remove(stray, monitor);
                DataType existing = dtm.getDataType(cat, dt.getName());
                DataType r = (existing != null) ? dtm.replaceDataType(existing, copy, true)
                                                : dtm.addDataType(copy, DataTypeConflictHandler.REPLACE_HANDLER);
                println("type " + r.getPathName() + " size=" + r.getLength());
                n++;
            }
        } finally { scratch.endTransaction(tx, true); scratch.close(); }
        println("composites applied: " + n);
    }
}
