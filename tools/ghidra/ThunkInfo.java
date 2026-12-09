import ghidra.app.script.GhidraScript; import ghidra.program.model.listing.*;
public class ThunkInfo extends GhidraScript { public void run() throws Exception {
 for(String s: getScriptArgs()){ for(Function f: currentProgram.getFunctionManager().getFunctions(true)){
   if(f.getName().equals(s)){ Function t=f.getThunkedFunction(false);
     println("THUNK "+s+" @"+f.getEntryPoint()+" -> "+(t==null?"?":t.getEntryPoint())+" refs="+currentProgram.getReferenceManager().getReferenceCountTo(f.getEntryPoint())); } } } }}
