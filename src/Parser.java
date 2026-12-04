import java.util.List;
import java.util.ArrayList;

public class Parser {

    private static class ParseError extends RuntimeException {
    }

    private final List<Token> tokens;
    private int current = 0;
    private int loopDepth = 0; // Keeps track of loop depth to ensure in loop for break/continue statements

    public Parser(List<Token> tokens) {
        this.tokens = tokens;
    }

    public List<Object> parse() {
        List<Object> declarations = new ArrayList<>();
        while (!isAtEnd()) {
            Object decl = declaration();
            if (decl != null) {
                declarations.add(decl);
            }
        }
        return declarations;
    }

    // Top of the grammar: Declaration -> varDecl | statement ;
    private Object declaration() {
        try {
            if (match(TokenType.VAR)) {
                return varDeclaration();
            }
            return statement();
        } catch (ParseError error) {
            synchronize();
            return null;
        }
    }

    private Object statement() {
        try {
            if (match(TokenType.BREAK)) {
                return breakStatement();
            }

            if (match(TokenType.CONTINUE)) {
                return continueStatement();
            }

            if (match(TokenType.FOR)) {
                return forStatement();
            }

            if (match(TokenType.IF)) {
                return ifStatement();
            }

            if (match(TokenType.PRINT)) {
                Object value = expression();
                consume(TokenType.SEMICOLON, "Expect ';' after value.");
                return new PrintStatement(value);
            }

            if (match(TokenType.WHILE)) {
                return whileStatement();
            }

            if (match(TokenType.LEFT_BRACE)) {
                return new Block(block());
            }

            return assignmentOrExpressionStatement();
        } catch (ParseError error) {
            synchronize();
            return null;
        }
    }

    private Object breakStatement() {
        Token keyword = previous();
        if (loopDepth == 0) {
            error(keyword, "Cannot use 'break' outside of a loop.");
        }
        consume(TokenType.SEMICOLON, "Expect ';' after 'break'.");
        return new BreakStatement(keyword);
    }

    private Object continueStatement() {
        Token keyword = previous();
        if (loopDepth == 0) {
            error(keyword, "Cannot use 'continue' outside of a loop.");
        }
        consume(TokenType.SEMICOLON, "Expect ';' after 'continue'.");
        return new ContinueStatement(keyword);
    }

    // ifStmt -> "if" "(" expression ")" block ( "else" ( ifStmt | block ) )? ;
    private Object ifStatement() {
        consume(TokenType.LEFT_PAREN, "Expect '(' after 'if'.");
        Object condition = expression();
        consume(TokenType.RIGHT_PAREN, "Expect ')' after if condition.");

        consume(TokenType.LEFT_BRACE, "Expect '{' before 'if' body.");
        Object thenBranch = new Block(block());

        // Match ELSE to resolve the dangling else ambiguity problem
        Object elseBranch = null;
        if (match(TokenType.ELSE)) {
            if (match(TokenType.IF)) {
                elseBranch = ifStatement(); // handles else if statements
            } else {
                consume(TokenType.LEFT_BRACE, "Expect '{' before 'else' body.");
                elseBranch = new Block(block());
            }
        }

        return new IfStatement(condition, thenBranch, elseBranch);
    }

    // whileStmt -> "while" "(" expression ")" block ;
    private Object whileStatement() {
        consume(TokenType.LEFT_PAREN, "Expect '(' after 'while'.");
        Object condition = expression();
        consume(TokenType.RIGHT_PAREN, "Expect ')' after condition.");

        try {
            loopDepth++;
            consume(TokenType.LEFT_BRACE, "Expect '{' before 'while' body.");
            Object body = new Block(block());

            return new WhileStatement(condition, body);
        } finally {
            loopDepth--;
        }
    }

    // forStmt -> "for" "(" ( varDecl | exprStmt | ";" ) expression? ";" expression?
    // ")" block ;
    // desugared into: { initializer; while (condition) { body; increment; } }
    private Object forStatement() {
        consume(TokenType.LEFT_PAREN, "Expect '(' after 'for'.");

        Object initializer;
        if (match(TokenType.SEMICOLON)) {
            initializer = null;
        } 
        else if (match(TokenType.VAR)) {
            initializer = varDeclaration();
        } 
        else {
            initializer = assignmentOrExpressionStatement();
        }

        Object condition = null;
        if (!check(TokenType.SEMICOLON)) {
            condition = expression();
        }
        consume(TokenType.SEMICOLON, "Expect ';' after loop condition.");

        Object increment = null;
        if (!check(TokenType.RIGHT_PAREN)) {
            increment = expression();
        }
        consume(TokenType.RIGHT_PAREN, "Expect ')' after for clauses.");

        try {
            loopDepth++;
            consume(TokenType.LEFT_BRACE, "Expect '{' before 'for' body.");
            Object body = new Block(block());

            if (condition == null) {
                condition = new Literal("true");
            }

            // Pass increment into WhileStatement so 'continue' still triggers it
            Object loop = new WhileStatement(condition, body, increment);

            if (initializer != null) {
                List<Object> outerBlock = new ArrayList<>();
                outerBlock.add(initializer);
                outerBlock.add(loop);
                loop = new Block(outerBlock);
            }

            return loop;
        } finally {
            loopDepth--;
        }
    }

    // block -> "{" declaration* "}" ;
    private List<Object> block() {
        List<Object> declarations = new ArrayList<>();

        while (!check(TokenType.RIGHT_BRACE) && !isAtEnd()) {
            Object decl = declaration();
            if (decl != null) {
                declarations.add(decl);
            }
        }

        consume(TokenType.RIGHT_BRACE, "Expect '}' after block.");
        return declarations;
    }

    // Parses: var IDENTIFIER ( "=" expression )? ";"
    private Object varDeclaration() {
        Token name = consume(TokenType.IDENTIFIER, "Expect variable name.");

        Object initializer = null;
        if (match(TokenType.EQUAL)) {
            initializer = expression();
        }

        consume(TokenType.SEMICOLON, "Expect ';' after variable declaration.");
        return new VarDecl(name.getLexeme(), initializer);
    }

private Object assignmentOrExpressionStatement() {
        Object expr = expression();
        consume(TokenType.SEMICOLON, "Expect ';' after expression.");
        return new ExpressionStatement(expr);
    }

    // expression -> logic_or ;
    private Object expression() {
        return assignment();
    }

    //assignment -> IDENTIFIER "=" assignment | logic_or ;
    private Object assignment() {
        Object expr = logicOr();

        if (match(TokenType.EQUAL)) {
            Token equals = previous();
            Object value = assignment(); // Right-associative (supports a = b = 5)

            if (expr instanceof Variable) {
                String name = ((Variable) expr).name.getLexeme();
                return new VarAssign(name, value);
            }

            error(equals, "Invalid assignment target.");
        }

        return expr;
    }

    // logic_or -> logic_and ( "or" logic_and )* ;
    private Object logicOr() {
        Object expr = logicAnd();

        while (match(TokenType.OR)) {
            Token operator = previous();
            Object right = logicAnd();
            expr = new Logical(expr, operator, right);
        }

        return expr;
    }

    // logic_and -> equality ( "and" equality )* ;
    private Object logicAnd() {
        Object expr = equality();

        while (match(TokenType.AND)) {
            Token operator = previous();
            Object right = equality();
            expr = new Logical(expr, operator, right);
        }

        return expr;
    }

    // equality -> comparison ( ( "!=" | "==" ) comparison )* ;
    private Object equality() {
        Object expr = comparison();

        while (match(TokenType.BANG_EQUAL, TokenType.EQUAL_EQUAL)) {
            Token operator = previous();
            Object right = comparison();
            expr = new Binary(expr, operator, right);
        }

        return expr;
    }

    // comparison -> term ( ( ">" | ">=" | "<" | "<=" ) term )* ;
    private Object comparison() {
        Object expr = term();

        while (match(TokenType.GREATER, TokenType.GREATER_EQUAL, TokenType.LESS, TokenType.LESS_EQUAL)) {
            Token operator = previous();
            Object right = term();
            expr = new Binary(expr, operator, right);
        }

        return expr;
    }

    // term -> factor ( ( "-" | "+" ) factor )* ;
    private Object term() {
        Object expr = factor();

        while (match(TokenType.MINUS, TokenType.PLUS)) {
            Token operator = previous();
            Object right = factor();
            expr = new Binary(expr, operator, right);
        }

        return expr;
    }

    // factor -> unary ( ( "/" | "*" ) unary )* ;
    private Object factor() {
        Object expr = unary();

        while (match(TokenType.SLASH, TokenType.STAR)) {
            Token operator = previous();
            Object right = unary();
            expr = new Binary(expr, operator, right);
        }

        return expr;
    }

    // unary -> ( "!" | "-" ) unary | primary ;
    private Object unary() {
        if (match(TokenType.BANG, TokenType.MINUS)) {
            Token operator = previous();
            Object right = unary();
            return new Unary(operator, right);
        }

        return primary();
    }

    // primary -> NUMBER | STRING | "true" | "false" | "nil" | "(" expression ")" ;
    private Object primary() {
        if (match(TokenType.FALSE))
            return new Literal("false");
        if (match(TokenType.TRUE))
            return new Literal("true");
        if (match(TokenType.NIL))
            return new Literal("nil");

        if (match(TokenType.NUMBER, TokenType.STRING)) {
            return new Literal(previous().getLiteralValue());
        }

        // Handle variables/identifiers
        if (match(TokenType.IDENTIFIER)) {
            return new Variable(previous());
        }

        if (match(TokenType.LEFT_PAREN)) {
            Object expr = expression();
            consume(TokenType.RIGHT_PAREN, "Expect ')' after expression.");
            return new Grouping(expr);
        }

        throw error(peek(), "Expect expression.");
    }

    // Helper Utility Methods

    private boolean match(TokenType... types) {
        for (TokenType type : types) {
            if (check(type)) {
                advance();
                return true;
            }
        }
        return false;
    }

    private Token consume(TokenType type, String message) {
        if (check(type))
            return advance();
        throw error(peek(), message);
    }

    private boolean check(TokenType type) {
        if (isAtEnd())
            return false;
        return peek().getType() == type;
    }

    private Token advance() {
        if (!isAtEnd())
            current++;
        return previous();
    }

    private boolean isAtEnd() {
        return peek().getType() == TokenType.EOF;
    }

    private Token peek() {
        return tokens.get(current);
    }

    private Token previous() {
        return tokens.get(current - 1);
    }

    // Synchronization method to recover from errors
    // Method to be added to as more is added to the language
    private void synchronize() {
        advance();

        while (!isAtEnd()) {
            if (previous().getType() == TokenType.SEMICOLON)
                return;

            switch (peek().getType()) {
                case PRINT:
                case VAR:
                case LEFT_BRACE:
                case IF:
                case WHILE:
                case FOR:
                    return;
                default:
                    break;
            }

            advance();
        }
    }

    private ParseError error(Token token, String message) {
        if (token.getType() == TokenType.EOF) {
            System.err.println("[line " + token.getLine() + "] Error at end: " + message);
        } else {
            System.err.println("[line " + token.getLine() + "] Error at '" + token.getLexeme() + "': " + message);
        }
        return new ParseError();
    }
}