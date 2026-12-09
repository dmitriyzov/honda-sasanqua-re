// ApplyNames.java - apply a curated names CSV (repo: tools/ghidra/names/*.names.csv).
// Rows: kind,address,name,type_or_signature,comment   (# comments; quote-free; comment may contain commas)
//   fn   name the function CONTAINING address (create at address if none) + plate comment
//   sig  apply a C signature to the function containing address
//   data label + typed data (type parsed by DataTypeParser incl. /CRV types and arrays T[n])
//   lbl  plain label (+ EOL comment)
// Args: <csv>
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.cmd.function.ApplyFunctionSignatureCmd;
import ghidra.program.model.address.*;
import ghidra.program.model.data.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
import ghidra.util.data.DataTypeParser;
import java.nio.file.*;
public class ApplyNames extends GhidraScript { public void run() throws Exception {
  AddressSpace sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
  DataTypeManager dtm = currentProgram.getDataTypeManager();
  DataTypeParser tp = new DataTypeParser(dtm, dtm, null, DataTypeParser.AllowedDataTypes.ALL);
  int ok = 0, bad = 0;
  java.util.Map<ghidra.program.model.address.Address,String> named = new java.util.HashMap<>();
  for (String line : Files.readAllLines(Paths.get(getScriptArgs()[0]))) {
    if (line.isBlank() || line.startsWith("#")) continue;
    String[] c = line.split(",", 5);
    String kind = c[0].trim(); Address a = sp.getAddress(Long.decode(c[1].trim()));
    String name = c.length > 2 ? c[2].trim() : ""; String ty = c.length > 3 ? c[3].trim() : ""; String cm = c.length > 4 ? c[4].trim() : "";
    if (kind.equals("sig")) {   // signatures contain commas: type = everything after 3rd comma up to the LAST comma
      String rest = line.split(",", 4)[3]; int k = rest.lastIndexOf(',');
      ty = (k >= 0 ? rest.substring(0, k) : rest).trim(); cm = k >= 0 ? rest.substring(k + 1).trim() : ""; }
    try {
      switch (kind) {
        case "fn": {
          Function f = getFunctionContaining(a); if (f == null) f = createFunction(a, null);
          if (f == null) throw new Exception("no function");
          String prev = named.get(f.getEntryPoint());
          if (prev != null && !prev.equals(name))
            throw new Exception("COLLISION: " + a + " is inside " + f.getEntryPoint() + ", already named '" + prev + "' by an earlier row (use lbl for addresses inside a function)");
          named.put(f.getEntryPoint(), name);
          f.setName(name, SourceType.USER_DEFINED);
          if (!cm.isEmpty()) f.setComment(cm);
          break; }
        case "sig": {
          Function f = getFunctionContaining(a); if (f == null) throw new Exception("no function");
          java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*(.+?)\\s+\\w+\\s*\\((.*)\\)\\s*$").matcher(ty);
          if (!m.find()) throw new Exception("bad signature syntax");
          FunctionDefinitionDataType sig = new FunctionDefinitionDataType(f.getName(), dtm);
          sig.setReturnType(tp.parse(m.group(1).trim()));
          java.util.List<ParameterDefinition> ps = new java.util.ArrayList<>();
          String args = m.group(2).trim();
          if (!args.isEmpty() && !args.equals("void")) for (String arg : args.split(",")) {
            arg = arg.trim(); int k = Math.max(arg.lastIndexOf(' '), arg.lastIndexOf('*'));
            String pt = arg.substring(0, k + 1).trim(), pn = arg.substring(k + 1).trim();
            ps.add(new ParameterDefinitionImpl(pn, tp.parse(pt), null)); }
          sig.setArguments(ps.toArray(new ParameterDefinition[0]));
          if (!new ApplyFunctionSignatureCmd(f.getEntryPoint(), sig, SourceType.USER_DEFINED).applyTo(currentProgram)) throw new Exception("sig apply failed");
          break; }
        case "data": {
          DataType dt = tp.parse(ty);
          clearListing(a, a.add(Math.max(1, dt.getLength()) - 1));
          createData(a, dt);
          createLabel(a, name, true, SourceType.USER_DEFINED);
          if (!cm.isEmpty()) setPlateComment(a, cm);
          break; }
        case "lbl": {
          createLabel(a, name, true, SourceType.USER_DEFINED);
          if (!cm.isEmpty()) setEOLComment(a, cm);
          break; }
        default: throw new Exception("unknown kind " + kind);
      }
      ok++;
    } catch (Exception ex) { bad++; println("FAIL " + line + "  :: " + ex.getMessage()); }
  }
  println("applied " + ok + "  failed " + bad);
}}
