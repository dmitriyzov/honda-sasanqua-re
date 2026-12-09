// PosterMap.java - V850 RTOS message-post map. For each call to the post thunk:
//  base = imm of 'movea imm,sp,r6' right before the call; scan back in the function for st.b to
//  [sp+base+0..3] (dest,src,code,sub); resolve stored reg to an immediate (mov/movea imm) or
//  mark ARGrN (wrapper param, r6-r9 unwritten) / ?. Then for every function with an ARG field
//  (a wrapper), decompile its callers and print the call line with constant args.
// Args: <outfile> <postThunkHex>
// @category CRV
import ghidra.app.script.GhidraScript; import ghidra.app.decompiler.*; import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*; import ghidra.program.model.scalar.*; import ghidra.program.model.address.*; import java.io.*; import java.util.*;
public class PosterMap extends GhidraScript {
 String resolveReg(Instruction from, String reg, Function f, int depth){
  Instruction p=from.getPrevious(); int n=0;
  while(p!=null && n++<80 && f.getBody().contains(p.getAddress())){
   String m=p.getMnemonicString().toLowerCase(); int no=p.getNumOperands();
   if(no>=2){ String dst=p.getDefaultOperandRepresentation(no-1);
    if(dst.equals(reg)){
     if(m.equals("mov")||m.equals("movea")){ Scalar s=p.getScalar(0); String src1=p.getDefaultOperandRepresentation(no>=3?1:0);
        if(s!=null && (m.equals("mov")|| src1.equals("r0"))) return String.format("0x%x",s.getUnsignedValue()&0xffff);
        if(m.equals("mov") && p.getDefaultOperandRepresentation(0).startsWith("r") && depth<3) return resolveReg(p,p.getDefaultOperandRepresentation(0),f,depth+1); }
     if(m.startsWith("ld")) return "LD("+p.getDefaultOperandRepresentation(0)+")";
     return "EXPR("+m+")"; } }
   p=p.getPrevious(); }
  if(reg.matches("r[6-9]")) return "ARG"+reg; return "?"+reg; }
 public void run() throws Exception {
  String[] a=getScriptArgs(); PrintWriter o=new PrintWriter(new FileWriter(a[0]));
  Address t=currentProgram.getAddressFactory().getDefaultAddressSpace().getAddress(Long.parseLong(a[1].replace("0x",""),16));
  Map<Function,String> wrappers=new LinkedHashMap<>();
  for(Reference r: currentProgram.getReferenceManager().getReferencesTo(t)){
   Instruction call=getInstructionAt(r.getFromAddress()); Function f=getFunctionContaining(r.getFromAddress()); if(call==null||f==null)continue;
   long base=-1; Instruction p=call.getPrevious();
   for(int i=0;i<4&&p!=null;i++,p=p.getPrevious()){ if(p.getMnemonicString().equalsIgnoreCase("movea") && p.toString().contains(",sp,r6")){ Scalar s=p.getScalar(0); if(s!=null) base=s.getSignedValue(); break; } }
   String[] fld={"-","-","-","-"};
   if(base>=0){ p=call.getPrevious(); int n=0;
    while(p!=null&&n++<70&&f.getBody().contains(p.getAddress())){
     if(p.getMnemonicString().equalsIgnoreCase("st.b")){ String s=p.toString(); // st.b rX,off[sp]
       java.util.regex.Matcher mm=java.util.regex.Pattern.compile("st\\.b (r\\d+|zero|r0),(-?0x[0-9a-f]+|\\d+)?\\[sp\\]").matcher(s.toLowerCase());
       if(mm.find()){ long off=mm.group(2)==null?0:Long.decode(mm.group(2)); long k=off-base;
         if(k>=0&&k<4&&fld[(int)k].equals("-")){ String rg=mm.group(1); fld[(int)k]= rg.equals("r0")||rg.equals("zero")?"0x0":resolveReg(p,rg,f,0);} } }
     p=p.getPrevious(); } }
   o.println(String.format("SITE %s %-28s dest=%-10s src=%-10s code=%-10s sub=%s", r.getFromAddress(), f.getName(), fld[0],fld[1],fld[2],fld[3]));
   for(String x: fld) if(x.startsWith("ARG")) { wrappers.put(f, String.join(",",fld)); break; } }
  DecompInterface di=new DecompInterface(); di.openProgram(currentProgram);
  for(Function w: wrappers.keySet()){
   o.println("\n#### WRAPPER "+w.getName()+" @"+w.getEntryPoint()+" fields(dest,src,code,sub)="+wrappers.get(w));
   Set<Function> callers=new LinkedHashSet<>(); for(Reference r: currentProgram.getReferenceManager().getReferencesTo(w.getEntryPoint())){ Function c=getFunctionContaining(r.getFromAddress()); if(c!=null) callers.add(c);}
   // include thunks of w
   for(Function th: currentProgram.getFunctionManager().getFunctions(true)) if(th.isThunk() && th.getThunkedFunction(false)==w) for(Reference r: currentProgram.getReferenceManager().getReferencesTo(th.getEntryPoint())){ Function c=getFunctionContaining(r.getFromAddress()); if(c!=null&&c!=w) callers.add(c);}
   for(Function c: callers){ var z=di.decompileFunction(c,30,monitor); if(z==null||z.getDecompiledFunction()==null)continue;
    for(String line: z.getDecompiledFunction().getC().split("\n")) if(line.contains(w.getName()+"(")) o.println("   "+c.getName()+": "+line.trim()); } }
  di.dispose(); o.close(); }}
