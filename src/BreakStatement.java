public class BreakStatement {
    public final Token keyword;

    public BreakStatement(Token keyword) {
        this.keyword = keyword;
    }

    public String toString() {
        return "(break)";
    }
}