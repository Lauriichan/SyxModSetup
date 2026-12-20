package me.lauriichan.maven.syxmodsetup;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Objects;

public final class ExpressionEvaluator {

    private static enum TokenType {

        OPERATOR,
        VARIABLE,
        STRING,
        NUMBER,
        BOOLEAN,
        BRACKET_OPEN,
        BRACKET_CLOSE,
        NEGATE,
        UNKNOWN;

    }

    private static record SyntaxError(int position, String message) {}

    private static record Token(String value, int position, TokenType type, int priority) {
        public Token(String value, int position, TokenType type) {
            this(value, position, type, -1);
        }

        public Token copy(int position) {
            return new Token(value, position, type);
        }

        public SyntaxError error(String message) {
            return new SyntaxError(position, message.replace("$value", value).replace("$type", type.name()));
        }
    }

    private static final Token[] MATCHABLES = new Token[] {
        new Token("&&", -1, TokenType.OPERATOR, 2),
        new Token("||", -1, TokenType.OPERATOR, 1),
        new Token(">=", -1, TokenType.OPERATOR, 3),
        new Token("<=", -1, TokenType.OPERATOR, 3),
        new Token("==", -1, TokenType.OPERATOR, 3),
        new Token("!=", -1, TokenType.OPERATOR, 3),
        new Token(">", -1, TokenType.OPERATOR, 3),
        new Token("<", -1, TokenType.OPERATOR, 3),
        new Token("+", -1, TokenType.OPERATOR, 4),
        new Token("-", -1, TokenType.OPERATOR, 4),
        new Token("*", -1, TokenType.OPERATOR, 5),
        new Token("/", -1, TokenType.OPERATOR, 5),
        new Token("!", -1, TokenType.NEGATE, 6),
        new Token("(", -1, TokenType.BRACKET_OPEN, 0),
        new Token(")", -1, TokenType.BRACKET_CLOSE),
    };

    private static final Token[] LITERALS = new Token[] {
        new Token("true", -1, TokenType.BOOLEAN),
        new Token("false", -1, TokenType.BOOLEAN),
    };

    private static final int ERROR_CONTEXT_WINDOW = 12;

    private ExpressionEvaluator() {
        throw new UnsupportedOperationException();
    }

    public static HashMap<String, String> parseVariables(Object... variables) {
        HashMap<String, String> variableMap = new HashMap<>();
        if (variables != null && variables.length != 0) {
            String varName = null, variable, value = null;
            for (Object variableRaw : variables) {
                if (variableRaw == null) {
                    continue;
                }
                variable = Objects.toString(variableRaw);
                if (variable.isBlank()) {
                    continue;
                }
                if (varName != null) {
                    variableMap.put(varName, variable);
                    varName = null;
                    continue;
                }
                switch (variable.charAt(0)) {
                case '!':
                    variable = variable.substring(1);
                    value = "true";
                    break;
                case '?':
                    variable = variable.substring(1);
                    value = "false";
                    break;
                case '#':
                    variable = variable.substring(1);
                    value = "";
                    break;
                }
                if (!variable.matches("[a-zA-Z0-9_]+")) {
                    throw new IllegalArgumentException(
                        "Invalid variable name '%s' has to match [a-zA-Z0-9_]+, and will be transformed to lower case");
                }
                if (value == null) {
                    varName = variable.toLowerCase();
                    continue;
                }
                variableMap.put(varName, value);
            }
            if (varName != null) {
                variableMap.put(varName, "");
            }
        }
        return variableMap;
    }

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static String parseTemplate(String string, HashMap<String, String> variables) {
        try {
            return parseTemplate(new StringReader(string), variables);
        } catch (IOException exp) {
            throw new IllegalStateException("Failed to parse string template", exp);
        }
    }

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static String parseTemplate(String path, Class<?> resourceOwner, HashMap<String, String> variables) throws IOException {
        return parseTemplate(path, resourceOwner, StandardCharsets.UTF_8, variables);
    }

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static String parseTemplate(String path, Class<?> resourceOwner, Charset charset, HashMap<String, String> variables)
        throws IOException {
        try (InputStreamReader reader = new InputStreamReader(resourceOwner.getResourceAsStream(path), charset)) {
            return parseTemplate(reader, variables);
        }
    }

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static String parseTemplate(Reader reader, HashMap<String, String> variables) throws IOException {
        try (BufferedReader lineReader = new BufferedReader(reader)) {
            StringBuilder output = new StringBuilder(), block = new StringBuilder();
            boolean inBlock = false, skipTillFi = false, defSuccess = false;
            String type = null;
            String line;
            String[] parts;
            int lineCount = 0;
            while ((line = lineReader.readLine()) != null) {
                lineCount++;
                if (!line.startsWith("#")) {
                    line = resolve(line, variables);
                    if (inBlock) {
                        block.append(line).append('\n');
                    } else {
                        output.append(line).append('\n');
                    }
                    continue;
                }
                parts = line.substring(1).toLowerCase().split(" ", 2);
                switch (parts[0]) {
                case "if" -> {
                    if (inBlock) {
                        throw new IllegalStateException("[line %s] #if used inside of #if".formatted(lineCount));
                    }
                    if (type != null) {
                        throw new IllegalStateException("[line %s] #if can only be the first in an #if statement".formatted(lineCount));
                    }
                    if (parts.length < 2) {
                        throw new IllegalStateException("[line %s] #if without parameters".formatted(lineCount));
                    }
                    type = parts[0];
                    defSuccess = evaluateBoolean(parts[1], '#' + type, lineCount, variables);
                    inBlock = true;
                }
                case "elif" -> {
                    if (!inBlock) {
                        throw new IllegalStateException("[line %s] #elif used outside of #if".formatted(lineCount));
                    }
                    if (!(type.equals("if") || type.equals("elif"))) {
                        throw new IllegalStateException("[line %s] #elif can only be used after #if or #elif".formatted(lineCount));
                    }
                    type = parts[0];
                    if (skipTillFi) {
                        block.setLength(0);
                        break;
                    }
                    if (defSuccess) {
                        output.append(block);
                        block.setLength(0);
                        defSuccess = false;
                        skipTillFi = true;
                        break;
                    }
                    if (parts.length < 2) {
                        throw new IllegalStateException("[line %s] #elif without parameters".formatted(lineCount));
                    }
                    defSuccess = evaluateBoolean(parts[1], '#' + type, lineCount, variables);
                    block.setLength(0);
                }
                case "else" -> {
                    if (!inBlock) {
                        throw new IllegalStateException("[line %s] #else used outside of #if".formatted(lineCount));
                    }
                    if (!(type.equals("if") || type.equals("elif"))) {
                        throw new IllegalStateException("[line %s] #else can only be used after #if or #elif".formatted(lineCount));
                    }
                    type = parts[0];
                    if (skipTillFi) {
                        block.setLength(0);
                        break;
                    }
                    if (defSuccess) {
                        output.append(block);
                        block.setLength(0);
                        defSuccess = false;
                        skipTillFi = true;
                        break;
                    }
                    block.setLength(0);
                    defSuccess = true;
                }
                case "fi" -> {
                    if (!inBlock) {
                        throw new IllegalStateException("[line %s] #fi used outside of #if".formatted(lineCount));
                    }
                    type = null;
                    if (skipTillFi) {
                        block.setLength(0);
                        inBlock = false;
                        skipTillFi = false;
                        break;
                    }
                    inBlock = false;
                    if (defSuccess) {
                        output.append(block);
                        defSuccess = false;
                    }
                    block.setLength(0);
                }
                }
            }
            if (inBlock) {
                throw new IllegalStateException("[line %s] #if statement not ended with #fi".formatted(lineCount));
            }
            return output.toString();
        }
    }

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static String resolve(String string, HashMap<String, String> variables) {
        char ch, lCh;
        boolean inVar = false;
        StringBuilder output = new StringBuilder(), var = new StringBuilder();
        String varName;
        for (int i = 0; i < string.length(); i++) {
            ch = string.charAt(i);
            if (inVar) {
                lCh = Character.toLowerCase(ch);
                if ((lCh >= 'a' && lCh <= 'z') || (lCh >= '0' && lCh <= '9') || lCh == '_') {
                    var.append(lCh);
                    continue;
                }
                inVar = false;
                if (ch == ';') {
                    varName = var.toString();
                    var.setLength(0);
                    String varValue = variables.get(varName);
                    if (varValue == null) {
                        output.append('$').append(varName).append(';');
                        continue;
                    }
                    output.append(varValue);
                    continue;
                }
                output.append('$').append(var);
                var.setLength(0);
            }
            if (ch == '$') {
                inVar = true;
                continue;
            }
            output.append(ch);
        }
        if (inVar) {
            output.append('$').append(var);
        }
        return output.toString();
    }

    /*
     * Evaluation
     */

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static String evaluateString(String expression, String type, int lineCount, HashMap<String, String> variables) {
        return evaluate(expression, type, lineCount, variables).toString();
    }

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static double evaluateNumber(String expression, String type, int lineCount, HashMap<String, String> variables) {
        return objToNumber(evaluate(expression, type, lineCount, variables));
    }

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static boolean evaluateBoolean(String expression, String type, int lineCount, HashMap<String, String> variables) {
        return objToBoolean(evaluate(expression, type, lineCount, variables));
    }

    /**
     * @apiNote Variable names are expected to be lower case
     */
    public static Object evaluate(String expression, String type, int lineCount, HashMap<String, String> variables) {
        if (expression.isBlank()) {
            throw new IllegalStateException("[line %s] Empty #%s expression".formatted(lineCount, type));
        }
        ArrayList<Token> tokens = tokenizeExpression(expression);
        ArrayList<SyntaxError> errors = new ArrayList<>();

        ArrayList<Token> reverseNotation = new ArrayList<>();
        ArrayList<Token> operators = new ArrayList<>();

        boolean expectsValue = true;
        for (Token token : tokens) {
            if (token.type() == TokenType.UNKNOWN) {
                errors.add(token.error("Unexpected '$value'"));
                continue;
            }
            if (expectsValue) {
                switch (token.type()) {
                case VARIABLE, STRING, NUMBER, BOOLEAN:
                    reverseNotation.add(token);
                    expectsValue = false;
                    break;
                case BRACKET_OPEN, NEGATE:
                    operators.add(0, token);
                    break;
                case OPERATOR, BRACKET_CLOSE:
                    errors.add(token.error("Expected VALUE but got $type token '$value'"));
                default:
                    break;
                }
                continue;
            }
            switch (token.type()) {
            case OPERATOR:
                while (!operators.isEmpty() && operators.get(0).priority() >= token.priority()) {
                    reverseNotation.add(operators.remove(0));
                }
                operators.add(0, token);
                expectsValue = true;
                break;
            case BRACKET_CLOSE:
                while (!operators.isEmpty() && operators.get(0).type() != TokenType.BRACKET_OPEN) {
                    reverseNotation.add(operators.remove(0));
                }
                if (!operators.isEmpty()) {
                    operators.remove(0);
                    break;
                }
                errors.add(token.error("Found $type token without BRACKET_OPEN token preceeding it"));
                break;
            default:
                errors.add(token.error("Expected OPERATOR or BRACKET_CLOSE but got $type token '$value'"));
                break;
            }
        }
        Token token = null;
        if (expectsValue) {
            token = tokens.get(tokens.size() - 1);
            errors.add(new SyntaxError(expression.length() - 1,
                "Expected VALUE but expression unexpectedly ended after %s token '%s'".formatted(token.type(), token.value())));
        }
        while (!operators.isEmpty()) {
            token = operators.remove(0);
            if (token.type() == TokenType.BRACKET_OPEN) {
                errors.add(token.error("Found $s token without BRACKET_CLOSE token closing it"));
                continue;
            }
            reverseNotation.add(token);
        }

        if (!errors.isEmpty()) {
            StringBuilder builder = new StringBuilder();
            if (lineCount >= 1) {
                builder.append("[line ").append(lineCount).append("] ");
            }
            builder.append("Invalid ");
            if (type != null && !type.isBlank()) {
                builder.append(type).append(' ');
            }
            builder.append(" expression:\n");
            int start, end, pos;
            for (SyntaxError error : errors) {
                start = Math.max(0, error.position() - ERROR_CONTEXT_WINDOW);
                end = Math.min(expression.length(), error.position() + ERROR_CONTEXT_WINDOW);
                pos = error.position() - start;
                if (start > 3) {
                    pos += 3;
                    builder.append("...");
                } else {
                    start = 0;
                }
                if (expression.length() - end > 3) {
                    builder.append(expression.substring(start, end)).append("...");
                } else {
                    builder.append(expression.substring(start));
                }
                builder.append('\n').append(" ".repeat(pos));
                builder.append("^===| ").append(error.message()).append("\n\n");
            }
            throw new IllegalStateException(builder.toString());
        }

        ArrayList<Object> stack = new ArrayList<>();
        try {
            Object left, right;
            while (!reverseNotation.isEmpty()) {
                token = reverseNotation.remove(0);
                switch (token.type()) {
                case VARIABLE -> {
                    String var = variables.get(token.value());
                    stack.add(0, var == null ? "" : var);
                }
                case STRING -> stack.add(0, token.value());
                case BOOLEAN -> stack.add(0, Boolean.parseBoolean(token.value()));
                case NUMBER -> stack.add(0, Double.parseDouble(token.value()));
                case NEGATE -> stack.add(0, !objToBoolean(stack.remove(0)));
                case OPERATOR -> {
                    right = stack.remove(0);
                    left = stack.remove(0);
                    stack.add(0, switch (token.value()) {
                    case "&&":
                        yield objToBoolean(left) && objToBoolean(right);
                    case "||":
                        yield objToBoolean(left) || objToBoolean(right);
                    case "==":
                        yield objEquals(left, right);
                    case "!=":
                        yield !objEquals(left, right);
                    case ">=":
                        yield objToNumber(left) >= objToNumber(right);
                    case "<=":
                        yield objToNumber(left) <= objToNumber(right);
                    case ">":
                        yield objToNumber(left) > objToNumber(right);
                    case "<":
                        yield objToNumber(left) < objToNumber(right);
                    case "-":
                        yield objToNumber(left) - objToNumber(right);
                    case "/":
                        yield objToNumber(left) / objToNumber(right);
                    case "*":
                        yield objToNumber(left) * objToNumber(right);
                    case "+":
                        if (left instanceof String || right instanceof String) {
                            yield left.toString() + right.toString();
                        }
                        yield objToNumber(left) + objToNumber(right);
                    default:
                        throw new IllegalArgumentException("Unsupported operator: " + token.value());
                    });
                }
                default -> {
                }
                }
            }
        } catch (RuntimeException re) {
            StringBuilder builder = new StringBuilder();
            if (lineCount >= 1) {
                builder.append("[line ").append(lineCount).append("] ");
            }
            builder.append("Invalid ");
            if (type != null && !type.isBlank()) {
                builder.append(type).append(' ');
            }
            builder.append(" expression:\n");
            int start = Math.max(0, token.position() - ERROR_CONTEXT_WINDOW);
            int end = Math.min(expression.length(), token.position() + ERROR_CONTEXT_WINDOW);
            int pos = token.position() - start;
            if (start > 3) {
                pos += 3;
                builder.append("...");
            } else {
                start = 0;
            }
            if (expression.length() - end > 3) {
                builder.append(expression.substring(start, end)).append("...");
            } else {
                builder.append(expression.substring(start));
            }
            builder.append('\n').append(" ".repeat(pos));
            builder.append("^===| ").append(re.getMessage()).append("\n\n");
            throw new IllegalStateException(builder.toString());
        }
        return objToBoolean(stack.remove(0));
    }

    /*
     * Tokenize
     */

    public static ArrayList<Token> tokenizeExpression(String expression) {
        ArrayList<Token> tokens = new ArrayList<>();
        boolean inString = false, inNumber = false, inVar = false, escaped = false;
        int tokenStart = -1;
        char stringChar = '"', ch, lch;
        StringBuilder builder = new StringBuilder();
        loop:
        for (int i = 0; i < expression.length(); i++) {
            ch = expression.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                    if (ch != stringChar && ch != '\\') {
                        builder.append('\\');
                    }
                    builder.append(ch);
                    continue;
                }
                if (ch == '\\') {
                    escaped = true;
                    continue;
                }
                if (ch == stringChar) {
                    inString = false;
                    tokens.add(new Token(builder.toString(), tokenStart, TokenType.STRING));
                    builder.setLength(0);
                    continue;
                }
                builder.append(ch);
                continue;
            }
            if (inVar) {
                lch = Character.toLowerCase(ch);
                if ((lch >= 'a' && lch <= 'z') || (lch >= '0' && lch <= '9') || lch == '_') {
                    builder.append(lch);
                    continue;
                }
                inVar = false;
                String str = builder.toString();
                builder.setLength(0);
                boolean tokenFound = false;
                for (Token literal : LITERALS) {
                    if (literal.value.equals(str)) {
                        tokens.add(literal.copy(tokenStart));
                        tokenFound = true;
                        break;
                    }
                }
                if (!tokenFound) {
                    tokens.add(new Token(str, tokenStart, TokenType.VARIABLE));
                }
            }
            if (inNumber) {
                if (ch == '.' || Character.isDigit(ch)) {
                    builder.append(ch);
                    continue;
                }
                inNumber = false;
                tokens.add(new Token(builder.toString(), tokenStart, TokenType.NUMBER));
                builder.setLength(0);
            }
            if (Character.isWhitespace(ch)) {
                continue;
            }
            if (ch >= '0' && ch <= '9') {
                if (!builder.isEmpty()) {
                    tokens.add(new Token(builder.toString(), tokenStart, TokenType.UNKNOWN));
                    builder.setLength(0);
                }
                tokenStart = i;
                inNumber = true;
                builder.append(ch);
                continue;
            }
            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || ch == '_') {
                if (!builder.isEmpty()) {
                    tokens.add(new Token(builder.toString(), tokenStart, TokenType.UNKNOWN));
                    builder.setLength(0);
                }
                tokenStart = i;
                inVar = true;
                builder.append(Character.toLowerCase(ch));
                continue;
            }
            if (ch == '"' || ch == '\'') {
                if (!builder.isEmpty()) {
                    tokens.add(new Token(builder.toString(), tokenStart, TokenType.UNKNOWN));
                    builder.setLength(0);
                }
                tokenStart = i;
                stringChar = ch;
                inString = true;
                builder.setLength(0);
                continue;
            }
            matchLoop:
            for (Token token : MATCHABLES) {
                if (i + token.value.length() > expression.length()) {
                    continue;
                }
                for (int n = 0; n < token.value.length(); n++) {
                    if (Character.toLowerCase(expression.charAt(i + n)) != token.value.charAt(n)) {
                        continue matchLoop;
                    }
                }
                if (!builder.isEmpty()) {
                    tokens.add(new Token(builder.toString(), tokenStart, TokenType.UNKNOWN));
                    builder.setLength(0);
                }
                tokens.add(token.copy(i));
                i += token.value.length() - 1;
                continue loop;
            }
            if (builder.isEmpty()) {
                tokenStart = i;
            }
            builder.append(ch);
        }
        if (!builder.isEmpty()) {
            if (inVar) {
                String str = builder.toString();
                builder.setLength(0);
                boolean tokenFound = false;
                for (Token literal : LITERALS) {
                    if (literal.value.equals(str)) {
                        tokens.add(literal.copy(tokenStart));
                        tokenFound = true;
                        break;
                    }
                }
                if (!tokenFound) {
                    tokens.add(new Token(str, tokenStart, TokenType.VARIABLE));
                }
            } else {
                tokens.add(new Token(builder.toString(), tokenStart,
                    inNumber ? TokenType.NUMBER : (inString ? TokenType.STRING : TokenType.UNKNOWN)));
                builder.setLength(0);
            }
        }
        return tokens;
    }

    /*
     * Helper
     */

    private static boolean objEquals(Object left, Object right) {
        if (left instanceof Number || right instanceof Number) {
            return objToNumber(left) == objToNumber(right);
        }
        if (left instanceof Boolean || right instanceof Number) {
            return objToBoolean(left) == objToBoolean(right);
        }
        return left.toString().equals(right.toString());
    }

    private static double objToNumber(Object object) {
        if (object instanceof Number number) {
            return number.doubleValue();
        }
        if (object instanceof Boolean bool) {
            return bool ? 1 : 0;
        }
        if (object instanceof String string) {
            return Double.parseDouble(string);
        }
        return 0;
    }

    private static boolean objToBoolean(Object object) {
        if (object instanceof Boolean bool) {
            return bool;
        }
        if (object instanceof Number number) {
            return number.doubleValue() > 0;
        }
        if (object instanceof String string) {
            return Boolean.parseBoolean(string);
        }
        return false;
    }

}
