package LANSet;

import java.util.ArrayList;
import java.util.List;

class Registre {

    private C_SUPERTYPE supertype;
    private C_TYPE type;
    private Long index = Long.MAX_VALUE;
    private int vecSize = -1;
    private int vecStart = 0;
    private Registre parent;

    private String text;
    private int line = -1;
    private int pos = -1;

    // For FUNCTION_SUPERTYPE / ACTION_SUPERTYPE: ordered list of parameters
    private List<Registre> params = null;

    // For TUPLE_SUPERTYPE: ordered list of field registres
    private List<Registre> fields = null;

    // For parameters: whether this param is passed by reference (entsor)
    private boolean isEntsor = false;

    Registre(String te, C_SUPERTYPE st, C_TYPE t, int l) {
        text = te;
        supertype = st;
        type = t;
        line = l;
    }

    Registre(String te, C_SUPERTYPE st, C_TYPE t, int l, int p) {
        text = te;
        supertype = st;
        type = t;
        line = l;
        pos = p;
    }

    int getVecSize() { return vecSize; }
    void setVecSize(int vecSize) { this.vecSize = vecSize; }

    int getVecStart() { return vecStart; }
    void setVecStart(int vecStart) { this.vecStart = vecStart; }

    Registre getParent() { return parent; }
    void setParent(Registre parent) { this.parent = parent; }

    String getText() { return text; }
    C_SUPERTYPE getSupertype() { return supertype; }
    C_TYPE getType() { return type; }
    Integer getLine() { return line; }
    Integer getPos() { return pos; }

    Long getIndex() {
        if (index == Long.MAX_VALUE)
            System.err.println("Get of uninitialized direction for " + text);
        return index;
    }

    void setIndex(Long index) { this.index = index; }

    // --- Parameter list (for functions/actions) ---

    List<Registre> getParams() { return params; }

    void addParam(Registre r) {
        if (params == null) params = new ArrayList<>();
        params.add(r);
    }

    int getParamCount() { return params == null ? 0 : params.size(); }

    // --- Field list (for tuple types) ---

    List<Registre> getFields() { return fields; }

    void addField(Registre r) {
        if (fields == null) fields = new ArrayList<>();
        fields.add(r);
    }

    int getFieldCount() { return fields == null ? 0 : fields.size(); }

    Registre getField(String name) {
        if (fields == null) return null;
        for (Registre f : fields)
            if (f.getText().equals(name)) return f;
        return null;
    }

    // --- Pass mode (for parameters) ---

    boolean isEntsor() { return isEntsor; }
    void setEntsor(boolean b) { isEntsor = b; }
}
