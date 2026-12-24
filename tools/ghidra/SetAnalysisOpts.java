// Set analysis options before headless auto-analysis; logs every available option.
//@category Analysis
import ghidra.app.script.GhidraScript;
import ghidra.framework.options.Options;
import ghidra.program.model.listing.Program;

public class SetAnalysisOpts extends GhidraScript {
    @Override
    public void run() throws Exception {
        Options o = currentProgram.getOptions(Program.ANALYSIS_PROPERTIES);
        String[] want = {
            "Aggressive Instruction Finder",
            "Windows x86 PE RTTI Analyzer",
            "Windows x86 PE Exception Handling",
            "Decompiler Parameter ID",
            "Demangler Microsoft",
            "Create Address Tables",
            "Create Address Tables - One Time",
            "Function Start Search",
            "Function Start Search After Code",
            "Function Start Search After Data",
            "Non-Returning Functions - Discovered",
            "Shared Return Calls",
            "Reference",
            "Data Reference",
        };
        for (String name : o.getOptionNames()) {
            println("OPT " + name + " = " + o.getObject(name, null));
        }
        for (String w : want) {
            for (String name : o.getOptionNames()) {
                if (name.equals(w) || name.startsWith(w + ".")) {
                    try {
                        o.setBoolean(name, true);
                        println("SET " + name + " = true");
                    } catch (Exception e) {
                        println("SKIP " + name + ": " + e);
                    }
                }
            }
        }
    }
}
