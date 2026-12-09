// FindAnyToken.java - decompile every function; report those whose C contains ANY token, with
// the matching lines. Args: <outfile> <token> [token...]   (plain substring match)
// @category CRV
import ghidra.app.script.GhidraScript; import ghidra.app.decompiler.*; import ghidra.program.model.listing.*; import java.io.*;
public class FindAnyToken extends GhidraScript { public void run() throws Exception {
 String[] a=getScriptArgs(); PrintWriter o=new PrintWriter(new FileWriter(a[0]));
 DecompInterface di=new DecompInterface(); di.openProgram(currentProgram); int n=0,h=0;
 for(Function f: currentProgram.getFunctionManager().getFunctions(true)){ n++; if(monitor.isCancelled())break;
  var z=di.decompileFunction(f,30,monitor); if(z==null||z.getDecompiledFunction()==null)continue;
  String c=z.getDecompiledFunction().getC(); StringBuilder sb=new StringBuilder();
  for(String line: c.split("\n")) for(int i=1;i<a.length;i++) if(line.contains(a[i])){ sb.append("   ").append(line.trim()).append("\n"); break; }
  if(sb.length()>0){ h++; o.println("==== "+f.getName()+" @"+f.getEntryPoint()); o.print(sb); } }
 o.println("TOTAL "+n+" hits "+h); di.dispose(); o.close(); }}
