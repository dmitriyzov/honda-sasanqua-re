// FixCA850Glue.java - make Ghidra understand Renesas CA850 callt prologue/epilogue glue on V850.
// Program-only changes (firmware bytes untouched):
//  1. callt table @CTBP: idx 0x00-0x1d -> "prepare {..},N ; ctret" (prologue glue),
//     idx 0x1e-0x3b -> "dispose N,{..},[lp]" (epilogue glue). Create functions there; mark the
//     prologue glue INLINE so the decompiler models the register save + frame allocation.
//  2. Every prologue callt gets a primary CALL_OVERRIDE_UNCONDITIONAL ref to its glue function.
//     Every epilogue callt gets FlowOverride.RETURN (it ends the function).
//  3. CA850 lays functions out as   B: body ... <epilogue callt>   E=B-2: br S   S: callt P | prepare ; br B
//     (E may also be S itself). Ghidra split E, S, B into separate functions. Merge each chain into one
//     function at E, keeping the meaningful names (non FUN_/thunk_/LAB_), joined with "__".
// Args: <CTBP hex> [dry:1/0]
// @category CRV
import ghidra.app.script.GhidraScript;
import ghidra.app.cmd.disassemble.DisassembleCommand;
import ghidra.program.model.address.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
import ghidra.program.model.scalar.Scalar;
import java.util.*;

public class FixCA850Glue extends GhidraScript {
    AddressSpace sp;
    Address A(long v) { return sp.getAddress(v); }

    public void run() throws Exception {
        sp = currentProgram.getAddressFactory().getDefaultAddressSpace();
        String[] a = getScriptArgs();
        long ctbp = Long.decode(a[0]);
        boolean dry = a.length > 1 && a[1].equals("1");
        FunctionManager fm = currentProgram.getFunctionManager();
        ReferenceManager rm = currentProgram.getReferenceManager();

        // ---- 1. glue functions
        Map<Integer, Address> glue = new HashMap<>();
        int nPro = 0, nEpi = 0;
        for (int i = 0; i < 0x3c; i++) {
            int off = currentProgram.getMemory().getShort(A(ctbp + i * 2L)) & 0xffff;
            Address t = A(ctbp + off);
            glue.put(i, t);
            if (i < 0x1e) nPro++; else nEpi++;
            if (dry) continue;
            if (getInstructionAt(t) == null) new DisassembleCommand(t, null, true).applyTo(currentProgram);
            Function g = fm.getFunctionAt(t);
            if (g == null) { Function c = fm.getFunctionContaining(t); if (c != null) fm.removeFunction(c.getEntryPoint()); g = createFunction(t, null); }
            if (g == null) { println("WARN could not create glue fn @" + t); continue; }
            g.setName(String.format(i < 0x1e ? "ca850_prologue_%02x" : "ca850_epilogue_%02x", i), SourceType.USER_DEFINED);
            if (i < 0x1e) g.setInline(true);
        }
        println("glue functions: prologue " + nPro + " epilogue " + nEpi);

        // ---- 2. callt sites
        int sitesPro = 0, sitesEpi = 0, sitesOther = 0;
        List<Instruction> callts = new ArrayList<>();
        for (Instruction ins : currentProgram.getListing().getInstructions(true))
            if (ins.getMnemonicString().equalsIgnoreCase("callt")) callts.add(ins);
        for (Instruction ins : callts) {
            Scalar s = ins.getScalar(0);
            if (s == null) { sitesOther++; println("  unparsed callt @" + ins.getAddress() + " " + ins); continue; }
            int idx = (int) s.getUnsignedValue();
            if (idx < 0x1e) {
                sitesPro++;
                if (!dry) {
                    for (Reference r : ins.getReferencesFrom()) if (r.getReferenceType().isCall()) rm.delete(r);
                    Reference nr = rm.addMemoryReference(ins.getAddress(), glue.get(idx), RefType.CALL_OVERRIDE_UNCONDITIONAL, SourceType.USER_DEFINED, 0);
                    rm.setPrimary(nr, true);
                }
            } else if (idx < 0x3c) {
                sitesEpi++;
                if (!dry) ins.setFlowOverride(FlowOverride.RETURN);
            } else { sitesOther++; println("  non-glue callt idx 0x" + Integer.toHexString(idx) + " @" + ins.getAddress()); }
        }
        println("callt sites: prologue " + sitesPro + " epilogue " + sitesEpi + " other " + sitesOther);

        // ---- 2b. orphan entries: a br/jr outside any function whose target is a prologue stub
        //          (callt<0x1e or prepare) is a function entry E reachable only via data pointers.
        int orphans = 0;
        List<Address> orphanE = new ArrayList<>();
        for (Instruction ins : currentProgram.getListing().getInstructions(true)) {
            String m = ins.getMnemonicString().toLowerCase();
            if (!(m.equals("br") || m.equals("jr"))) continue;
            if (fm.getFunctionContaining(ins.getAddress()) != null) continue;
            Address[] fl = ins.getFlows(); if (fl == null || fl.length != 1) continue;
            Instruction ti = getInstructionAt(fl[0]); if (ti == null) continue;
            String tm = ti.getMnemonicString().toLowerCase();
            boolean stub = tm.equals("prepare");
            if (tm.equals("callt")) { Scalar s = ti.getScalar(0); stub = s != null && s.getUnsignedValue() < 0x1e; }
            if (stub) orphanE.add(ins.getAddress());
        }
        for (Address e : orphanE) {
            if (dry) { orphans++; continue; }
            try { fm.createFunction(null, e, new AddressSet(e, e.add(getInstructionAt(e).getLength() - 1)), SourceType.DEFAULT); orphans++; }
            catch (Exception ex) { /* overlaps: leave */ }
        }
        println("orphan stub entries given a function: " + orphans);

        // ---- 3. merge entry-stub chains
        List<List<Function>> chains = new ArrayList<>();
        Map<Function, Address> bodyOf = new HashMap<>();
        for (Function f : fm.getFunctions(true)) {
            List<Address> path = chainFrom(f.getEntryPoint());
            if (path == null) continue;
            bodyOf.put(f, path.get(path.size() - 1));
            List<Function> ch = new ArrayList<>(); ch.add(f);
            for (int k = 1; k < path.size(); k++) { Function x = fm.getFunctionAt(path.get(k)); if (x != null && x != f && !ch.contains(x)) ch.add(x); }
            chains.add(ch);
        }
        Set<Address> nonEntry = new HashSet<>();
        for (List<Function> ch : chains) for (int k = 1; k < ch.size(); k++) nonEntry.add(ch.get(k).getEntryPoint());
        int merged = 0, failed = 0, shown = 0, skipped = 0, trivial = 0, overlapFallback = 0;
        for (List<Function> ch : chains) {
            Function f = ch.get(0);
            if (nonEntry.contains(f.getEntryPoint())) { skipped++; continue; }
            if (ch.size() < 2) {                           // no separate S/B functions
                Address b = bodyOf.get(f);
                if (b == null || f.getBody().contains(b)) { trivial++; continue; }   // body already inside
                // entry function exists but its body stops at the stub: rebuild below
            }
            boolean dead = false; for (Function x : ch) if (x.isDeleted()) dead = true;
            if (dead) { skipped++; continue; }
            String keep = pickName(ch);
            if (shown++ < 12) { StringBuilder sb = new StringBuilder("  merge"); for (Function x : ch) sb.append(" ").append(x.getName()).append("@").append(x.getEntryPoint()); println(sb + "  -> " + keep); }
            if (dry) { merged++; continue; }
            Address e = f.getEntryPoint();
            try {
                for (Address ba : branchesOf(e)) {
                    Instruction bi = getInstructionAt(ba);
                    if (bi.getFlowOverride() != FlowOverride.NONE) bi.setFlowOverride(FlowOverride.NONE);
                }
                for (Function x : ch) fm.removeFunction(x.getEntryPoint());
                // explicit body (follows E -> S -> B flow) so Ghidra's thunk heuristic can't re-split it
                AddressSetView body = ghidra.app.cmd.function.CreateFunctionCmd.getFunctionBody(currentProgram, e, monitor);
                Function nf;
                try {
                    nf = (keep != null) ? fm.createFunction(keep, e, body, SourceType.USER_DEFINED)
                                        : fm.createFunction(null, e, body, SourceType.DEFAULT);
                } catch (Exception ov) {
                    nf = createFunction(e, null); overlapFallback++;
                    if (nf != null && keep != null) nf.setName(keep + "_" + e.toString().replace("ram:", ""), SourceType.USER_DEFINED);
                }
                if (nf == null) { failed++; println("  FAIL recreate @" + e); continue; }
                merged++;
            } catch (Exception ex) { failed++; println("  FAIL @" + e + " " + ex); }
        }
        println("chains " + chains.size() + "  merged " + merged + "  skipped(non-entry) " + skipped + "  trivial " + trivial + "  failed " + failed + "  overlapFallback " + overlapFallback + (dry ? "   (DRY RUN - nothing changed)" : ""));
    }

    // Walk from e: [br S] ; S: (callt P<0x1e | prepare) ; br B.  Returns [e, S?, B] or null.
    List<Address> chainFrom(Address e) {
        List<Address> path = new ArrayList<>(); path.add(e);
        Instruction i = getInstructionAt(e);
        boolean sawGlue = false; int steps = 0;
        while (i != null && steps++ < 6) {
            String m = i.getMnemonicString().toLowerCase();
            if (m.equals("callt")) { Scalar s = i.getScalar(0); if (s == null || s.getUnsignedValue() >= 0x1e) return null; sawGlue = true; i = i.getNext(); continue; }
            if (m.equals("prepare")) { sawGlue = true; i = i.getNext(); continue; }
            if (m.equals("nop") && sawGlue) { i = i.getNext(); continue; }
            if (m.equals("br") || m.equals("jr")) {
                Address[] fl = i.getFlows(); if (fl == null || fl.length != 1) return null;
                Address t = fl[0]; Instruction ti = getInstructionAt(t); if (ti == null) return null;
                String tm = ti.getMnemonicString().toLowerCase();
                if (!sawGlue && (tm.equals("callt") || tm.equals("prepare"))) { path.add(t); i = ti; continue; }
                if (!sawGlue) return null;
                path.add(t); return path;
            }
            return null;
        }
        return null;
    }

    List<Address> branchesOf(Address e) {
        List<Address> out = new ArrayList<>(); Instruction i = getInstructionAt(e); int steps = 0; boolean glue = false;
        while (i != null && steps++ < 8) {
            String m = i.getMnemonicString().toLowerCase();
            if (m.equals("callt") || m.equals("prepare")) { glue = true; i = i.getNext(); continue; }
            if (m.equals("nop")) { i = i.getNext(); continue; }
            if (m.equals("br") || m.equals("jr")) { out.add(i.getAddress()); Address[] fl = i.getFlows();
                if (fl == null || fl.length != 1) break; if (glue) break; i = getInstructionAt(fl[0]); continue; }
            break;
        }
        return out;
    }

    static boolean meaningful(Function f) {
        if (f.isThunk()) return false;
        String n = f.getName();
        return !(n.startsWith("FUN_") || n.startsWith("thunk_") || n.startsWith("LAB_") || n.startsWith("ca850_"));
    }
    static String pickName(List<Function> ch) {
        List<String> m = new ArrayList<>();
        for (Function x : ch) if (meaningful(x) && !m.contains(x.getName())) m.add(x.getName());
        return m.isEmpty() ? null : String.join("__", m);
    }
}
