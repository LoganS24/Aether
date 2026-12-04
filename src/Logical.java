public class Logical {
    public final Object left;
    public final Token operator;
    public final Object right;
    
    public Logical(Object left, Token operator, Object right) {
        this.left = left;
        this.operator = operator;
        this.right = right;
    }

    public String toString() {
        return "(" + operator.lexeme + " " + left + " " + right + ")";
    }
}
