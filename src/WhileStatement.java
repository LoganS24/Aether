public class WhileStatement {
    public final Object condition;
    public final Object body;
    public final Object increment; //Null for standard while loops; non-null for desugard for loops

    public WhileStatement(Object condition, Object body) {
        this(condition, body, null);
    }

    public WhileStatement(Object condition, Object body, Object increment) {
        this.condition = condition;
        this.body = body;
        this.increment = increment;
    }

    public String toString() {
        return "(while " + condition + " " + body + ")";
    }
}