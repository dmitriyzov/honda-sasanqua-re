// ApplyTypes.java - parse a C header (structs/typedefs) into the program's data type manager
// under category /CRV. Args: <header.h>
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.util.cparser.C.CParser;
import ghidra.program.model.data.*;
import java.nio.file.*;
public class ApplyTypes extends GhidraScript { public void run() throws Exception {
  String src = new String(Files.readAllBytes(Paths.get(getScriptArgs()[0])));
  DataTypeManager dtm = currentProgram.getDataTypeManager();
  CParser p = new CParser(dtm, true, null);
  p.parse(src);
  int n = 0;
  for (DataType dt : p.getComposites().values()) {
    dt.setCategoryPath(new CategoryPath("/CRV"));
    DataType r = dtm.addDataType(dt, DataTypeConflictHandler.REPLACE_HANDLER);
    println("type " + r.getPathName() + " size=" + r.getLength()); n++; }
  for (DataType dt : p.getTypes().values()) if (dt instanceof TypeDef) {
    DataType r = dtm.addDataType(dt, DataTypeConflictHandler.REPLACE_HANDLER); println("typedef " + r.getPathName()); }
  println("composites applied: " + n);
}}
