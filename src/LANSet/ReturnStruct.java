package LANSet;

import java.util.Vector;

public class ReturnStruct {
    public Vector<Long> code = new Vector<>();
    // Used by visitTuple_access to communicate the resolved local-variable slot index
    // to the callers (visitLvalueTupleAccess, visitDirectEvaluationTuple).
    public Long dir = null;
}
