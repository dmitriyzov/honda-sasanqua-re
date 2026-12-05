// ChannelScan.java  args: <outfile> <targetAddr>
// For every CALL site referencing <targetAddr> (the UART HAL public entry), scan backward in
// the same function to find the last immediate loaded into r6 (CA850 arg1 = UART channel).
// Group call sites by channel value; list the containing function for each. This reveals which
// functions drive which UART channel (6=A0, 7=A1/iMID, 8=A2, 9=A3).
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.address.*;
import ghidra.program.model.symbol.*;
import ghidra.program.model.scalar.*;
import ghidra.program.model.lang.Register;
import java.io.*;
import java.util.*;
public class ChannelScan extends GhidraScript {
    public void run() throws Exception {
        String[] a=getScriptArgs();
        PrintWriter o=new PrintWriter(new FileWriter(a[0]));
        AddressSpace sp=currentProgram.getAddressFactory().getDefaultAddressSpace();
        Address target=sp.getAddress(a[1]);
        Listing lst=currentProgram.getListing();
        // channel value -> list of "callSite in func (op=..)"
        TreeMap<Integer,List<String>> byChan=new TreeMap<>();
        List<String> unknown=new ArrayList<>();
        ReferenceIterator ri=currentProgram.getReferenceManager().getReferencesTo(target);
        int total=0;
        while(ri.hasNext()){
            Reference r=ri.next();
            if(!r.getReferenceType().isCall()) continue;
            total++;
            Address site=r.getFromAddress();
            Function f=getFunctionContaining(site);
            // walk backward up to 16 instructions within same function, last set of r6 (arg1) and r7 (arg2=op)
            Integer chan=null, op=null;
            Instruction ins=lst.getInstructionAt(site);
            int steps=0;
            for(Instruction p=ins!=null?ins.getPrevious():null; p!=null && steps<16; p=p.getPrevious(), steps++){
                if(f!=null && getFunctionContaining(p.getAddress())!=f) break;
                // destination register is operand 0 for mov/movea/movhi forms
                Object[] res=p.getResultObjects();
                String mn=p.getMnemonicString().toLowerCase();
                for(Object ob:res){
                    if(!(ob instanceof Register)) continue;
                    String rn=((Register)ob).getName();
                    if((rn.equals("r6")&&chan==null)||(rn.equals("r7")&&op==null)){
                        // find an immediate source
                        Integer imm=null;
                        for(int k=0;k<p.getNumOperands();k++)
                            for(Object s:p.getOpObjects(k))
                                if(s instanceof Scalar) imm=(int)((Scalar)s).getUnsignedValue();
                        if(imm!=null){
                            if(rn.equals("r6")) chan=imm; else op=imm;
                        } else {
                            // r6 set from a register/memory (not immediate) -> mark -1 (dynamic)
                            if(rn.equals("r6")) chan=-1; else op=-1;
                        }
                    }
                }
                if(chan!=null) break; // got channel
            }
            String desc=site+"  in "+(f==null?"?":f.getName())+(op!=null?("  op="+(op<0?"dyn":"0x"+Integer.toHexString(op))):"");
            if(chan==null||chan<0) unknown.add(desc+(chan!=null&&chan<0?"  (r6=dynamic)":"  (r6 not found)"));
            else byChan.computeIfAbsent(chan,x->new ArrayList<>()).add(desc);
        }
        o.println("total CALL sites to "+a[1]+": "+total);
        for(var e:byChan.entrySet()){
            o.println("\n==== channel 0x"+Integer.toHexString(e.getKey())+" ("+e.getValue().size()+" sites) ====");
            for(String s:e.getValue()) o.println("  "+s);
        }
        o.println("\n==== channel UNKNOWN/dynamic ("+unknown.size()+" sites) ====");
        for(String s:unknown) o.println("  "+s);
        o.close();
        println("ChannelScan wrote "+a[0]+" total="+total);
    }
}
