// AnalyzeAll.java - re-run full auto-analysis on the current program (after structural fixes).
import ghidra.app.script.GhidraScript;
public class AnalyzeAll extends GhidraScript { public void run() throws Exception { analyzeAll(currentProgram); println("analyzeAll done; functions=" + currentProgram.getFunctionManager().getFunctionCount()); } }
