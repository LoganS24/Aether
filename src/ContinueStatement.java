public class ContinueStatement {
    public final Token keyword;

    public ContinueStatement(Token keyword) {
        this.keyword = keyword;
    }

    public String toString() {
        return "(continue)";
    }
}