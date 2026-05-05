package LANSet;

import java.util.*;

public class SymTable<R> {

	HashMap<String,R> TS;
	private SymTable<R> parent;

	public SymTable() {
		TS = new HashMap<String,R>(101);
	}

	public SymTable(int capacitat) {
		TS = new HashMap<String,R>(capacitat);
	}

	public SymTable(SymTable<R> parent) {
		TS = new HashMap<String,R>(16);
		this.parent = parent;
	}

	public void inserir(String s, R r) {
		TS.put(s, r);
	}

	public R obtenir(String s) {
		R result = TS.get(s);
		if (result == null && parent != null)
			return parent.obtenir(s);
		return result;
	}

	public boolean existeix(String s) {
		return TS.containsKey(s) || (parent != null && parent.existeix(s));
	}

	// Only checks the current (innermost) scope — for detecting redeclarations
	public boolean existeixLocal(String s) {
		return TS.containsKey(s);
	}

	public Set<String> conjuntClaus() {
		return TS.keySet();
	}

	public void llistatClaus() {
		Iterator<String> i = TS.keySet().iterator();
		while (i.hasNext()) {
			System.out.println(i.next());
		}
	}

	public Collection<R> valors() { return TS.values(); }
}
