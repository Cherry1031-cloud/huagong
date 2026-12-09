package com.huagong.erp.platform.approval.service;

import com.huagong.erp.common.exception.BizException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Safe condition expression evaluator for approval steps.
 *
 * <p>Grammar (OR binds looser than AND, parentheses group):
 * <pre>
 *   expr    := and (OR and)*
 *   and     := atom (AND atom)*
 *   atom    := '(' expr ')' | comparison
 *   compare := field op value
 * </pre>
 * Fields: {@code amount}, {@code bizType}, {@code bizNo}, or
 * {@code payload.a.b}. Values are numbers, bare words, or quoted strings.
 * Supported operators: {@code > >= < <= = == != contains}.
 */
public final class ApprovalConditionEvaluator {

    private ApprovalConditionEvaluator() {
    }

    public static void validate(String expression) {
        if (expression == null || expression.isBlank()) {
            throw BizException.badRequest("条件表达式不能为空");
        }
        new Parser(expression).parse();
    }

    public static boolean evaluate(String expression, Map<String, String> values) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        try {
            return new Parser(expression).parse().test(values);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private interface Node {
        boolean test(Map<String, String> values);
    }

    private record AndNode(List<Node> children) implements Node {
        @Override
        public boolean test(Map<String, String> values) {
            for (Node child : children) {
                if (!child.test(values)) {
                    return false;
                }
            }
            return true;
        }
    }

    private record OrNode(List<Node> children) implements Node {
        @Override
        public boolean test(Map<String, String> values) {
            for (Node child : children) {
                if (child.test(values)) {
                    return true;
                }
            }
            return false;
        }
    }

    private record Comparison(String field, String operator, String expected) implements Node {
        @Override
        public boolean test(Map<String, String> values) {
            String actual = values.get(field);
            if (actual == null) {
                return false;
            }
            if ("contains".equals(operator)) {
                return actual.toLowerCase().contains(expected.toLowerCase());
            }
            BigDecimal left = number(actual);
            BigDecimal right = number(expected);
            int cmp = left != null && right != null
                    ? left.compareTo(right)
                    : actual.compareToIgnoreCase(expected);
            return switch (operator) {
                case ">" -> cmp > 0;
                case ">=" -> cmp >= 0;
                case "<" -> cmp < 0;
                case "<=" -> cmp <= 0;
                case "=", "==" -> cmp == 0;
                case "!=" -> cmp != 0;
                default -> false;
            };
        }

        private static BigDecimal number(String value) {
            try {
                return new BigDecimal(value.trim());
            } catch (RuntimeException ex) {
                return null;
            }
        }
    }

    private enum Kind { FIELD, OPERATOR, VALUE, AND, OR, LPAREN, RPAREN, EOF }

    private record Token(Kind kind, String text) {
    }

    private static final class Parser {
        private final List<Token> tokens;
        private int index;

        Parser(String expression) {
            this.tokens = tokenize(expression);
        }

        Node parse() {
            Node node = parseOr();
            if (peek().kind() != Kind.EOF) {
                throw invalid("多余的内容：" + peek().text());
            }
            return node;
        }

        private Node parseOr() {
            List<Node> children = new ArrayList<>();
            children.add(parseAnd());
            while (peek().kind() == Kind.OR) {
                next();
                children.add(parseAnd());
            }
            return children.size() == 1 ? children.get(0) : new OrNode(children);
        }

        private Node parseAnd() {
            List<Node> children = new ArrayList<>();
            children.add(parseAtom());
            while (peek().kind() == Kind.AND) {
                next();
                children.add(parseAtom());
            }
            return children.size() == 1 ? children.get(0) : new AndNode(children);
        }

        private Node parseAtom() {
            if (peek().kind() == Kind.LPAREN) {
                next();
                Node node = parseOr();
                expect(Kind.RPAREN, "缺少右括号");
                return node;
            }
            Token fieldToken = next();
            if (fieldToken.kind() != Kind.FIELD) {
                throw invalid("缺少条件字段");
            }
            String field = fieldToken.text().toLowerCase();
            validateField(field);
            Token operatorToken = next();
            if (operatorToken.kind() != Kind.OPERATOR) {
                throw invalid("缺少条件运算符");
            }
            String operator = operatorToken.text().toLowerCase();
            Token valueToken = next();
            if (valueToken.kind() != Kind.FIELD && valueToken.kind() != Kind.VALUE) {
                throw invalid("缺少条件值");
            }
            String value = valueToken.text().trim();
            if (value.isEmpty()) {
                throw invalid("条件值不能为空");
            }
            if ("amount".equals(field) && Comparison.number(value) == null) {
                throw BizException.badRequest("金额条件值必须是数字");
            }
            return new Comparison(field, operator, value);
        }

        private void validateField(String field) {
            if ("amount".equals(field) || "biztype".equals(field) || "bizno".equals(field)) {
                return;
            }
            if (!field.matches("payload\\.[a-z0-9_]+(\\.[a-z0-9_]+)*")) {
                throw BizException.badRequest("不支持的条件字段：" + field);
            }
        }

        private Token peek() {
            return tokens.get(index);
        }

        private Token next() {
            Token token = tokens.get(index);
            if (token.kind() != Kind.EOF) {
                index++;
            }
            return token;
        }

        private void expect(Kind kind, String message) {
            if (next().kind() != kind) {
                throw invalid(message);
            }
        }

        private BizException invalid(String detail) {
            return BizException.badRequest("条件表达式格式不正确：" + detail);
        }
    }

    private static List<Token> tokenize(String expression) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        while (i < expression.length()) {
            char c = expression.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == '(') {
                tokens.add(new Token(Kind.LPAREN, "("));
                i++;
                continue;
            }
            if (c == ')') {
                tokens.add(new Token(Kind.RPAREN, ")"));
                i++;
                continue;
            }
            if (c == '\'' || c == '"') {
                char quote = c;
                StringBuilder value = new StringBuilder();
                i++;
                boolean closed = false;
                while (i < expression.length()) {
                    char ch = expression.charAt(i++);
                    if (ch == '\\' && i < expression.length()) {
                        value.append(expression.charAt(i++));
                    } else if (ch == quote) {
                        closed = true;
                        break;
                    } else {
                        value.append(ch);
                    }
                }
                if (!closed) {
                    throw BizException.badRequest("条件表达式格式不正确：引号未闭合");
                }
                tokens.add(new Token(Kind.VALUE, value.toString()));
                continue;
            }
            if (c == '>' || c == '<' || c == '=' || c == '!') {
                String op;
                if (i + 1 < expression.length()) {
                    String two = expression.substring(i, i + 2);
                    if (two.equals(">=") || two.equals("<=") || two.equals("!=") || two.equals("==")) {
                        op = two;
                        i += 2;
                    } else if (c == '!') {
                        throw BizException.badRequest("条件表达式格式不正确：运算符 " + c);
                    } else {
                        op = String.valueOf(c);
                        i++;
                    }
                } else if (c == '!' || c == '=') {
                    throw BizException.badRequest("条件表达式格式不正确：运算符 " + c);
                } else {
                    op = String.valueOf(c);
                    i++;
                }
                tokens.add(new Token(Kind.OPERATOR, op));
                continue;
            }
            int start = i;
            while (i < expression.length()) {
                char ch = expression.charAt(i);
                if (Character.isWhitespace(ch) || ch == '(' || ch == ')'
                        || ch == '>' || ch == '<' || ch == '=' || ch == '!') {
                    break;
                }
                i++;
            }
            String word = expression.substring(start, i);
            String upper = word.toUpperCase();
            if ("AND".equals(upper)) {
                tokens.add(new Token(Kind.AND, word));
            } else if ("OR".equals(upper)) {
                tokens.add(new Token(Kind.OR, word));
            } else if ("CONTAINS".equals(upper)) {
                tokens.add(new Token(Kind.OPERATOR, word));
            } else {
                tokens.add(new Token(Kind.FIELD, word));
            }
        }
        tokens.add(new Token(Kind.EOF, ""));
        return tokens;
    }
}
