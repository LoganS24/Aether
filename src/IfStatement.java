public class IfStatement {
    public final Object condition;
    public final Object thenBranch;
    public final Object elseBranch;

    public IfStatement(Object condition, Object thenBranch, Object elseBranch) {
        this.condition = condition;
        this.thenBranch = thenBranch;
        this.elseBranch = elseBranch;
    }

    public String toString() {
        if (elseBranch != null) {
            return "(if " + condition + " " + thenBranch + " else " + elseBranch + ")";
        } else {
            return "(if " + condition + " " + thenBranch + ")";
        }
    }
}
