package com.huagong.erp.platform.report.custom;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Set;

/**
 * Small arithmetic expression parser for computed report columns. Supports
 * numbers, whitelisted column references, + - * /, unary minus and parentheses.
 * Division by zero yields null (rendered as an empty cell).
 */
public final class ComputedExpression {

    private ComputedExpression() {
    }

    public interface Node {
        BigDecimal eval(Map<String, BigDecimal> values);
    }

    public static Node parse(String expression, Set<String> allowedFields) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("计算表达式不能为空");
        }
        if (expression.length() > 500) {
            throw new IllegalArgumentException("计算表达式不能超过 500 个字符");
        }
        Parser parser = new Parser(expression, allowedFields);
        Node node = parser.parseExpression();
        parser.skipWhitespace();
        if (!parser.atEnd()) {
            throw new IllegalArgumentException("计算表达式结尾存在无法识别的内容");
        }
        return node;
    }

    private static final class Parser {
        private final String text;
        private final Set<String> allowedFields;
        private int pos;

        private Parser(String text, Set<String> allowedFields) {
            this.text = text;
            this.allowedFields = allowedFields;
        }

        private Node parseExpression() {
            Node node = parseTerm();
            while (true) {
                skipWhitespace();
                if (consume('+')) {
                    node = new Binary('+', node, parseTerm());
                } else if (consume('-')) {
                    node = new Binary('-', node, parseTerm());
                } else {
                    return node;
                }
            }
        }

        private Node parseTerm() {
            Node node = parseFactor();
            while (true) {
                skipWhitespace();
                if (consume('*')) {
                    node = new Binary('*', node, parseFactor());
                } else if (consume('/')) {
                    node = new Binary('/', node, parseFactor());
                } else {
                    return node;
                }
            }
        }

        private Node parseFactor() {
            skipWhitespace();
            if (consume('-')) {
                return new Negate(parseFactor());
            }
            if (consume('+')) {
                return parseFactor();
            }
            if (consume('(')) {
                Node node = parseExpression();
                skipWhitespace();
                if (!consume(')')) {
                    throw new IllegalArgumentException("计算表达式缺少右括号");
                }
                return node;
            }
            if (atEnd()) {
                throw new IllegalArgumentException("计算表达式不完整");
            }
            char current = text.charAt(pos);
            if (Character.isDigit(current) || current == '.') {
                return new Literal(readNumber());
            }
            if (Character.isLetter(current) || current == '_') {
                return new Reference(readIdentifier());
            }
            throw new IllegalArgumentException("计算表达式包含非法字符：" + current);
        }

        private BigDecimal readNumber() {
            int start = pos;
            while (pos < text.length()
                    && (Character.isDigit(text.charAt(pos)) || text.charAt(pos) == '.')) {
                pos++;
            }
            try {
                return new BigDecimal(text.substring(start, pos));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("计算表达式中的数字格式不正确");
            }
        }

        private String readIdentifier() {
            int start = pos;
            while (pos < text.length() && isIdentifierPart(text.charAt(pos))) {
                pos++;
            }
            String name = text.substring(start, pos);
            if (!allowedFields.contains(name)) {
                throw new IllegalArgumentException("计算表达式引用了不可用字段：" + name);
            }
            return name;
        }

        private static boolean isIdentifierPart(char value) {
            return Character.isLetterOrDigit(value) || value == '_';
        }

        private void skipWhitespace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        private boolean consume(char expected) {
            if (pos < text.length() && text.charAt(pos) == expected) {
                pos++;
                return true;
            }
            return false;
        }

        private boolean atEnd() {
            return pos >= text.length();
        }
    }

    private record Literal(BigDecimal value) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> values) {
            return value;
        }
    }

    private record Reference(String name) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> values) {
            return values.get(name);
        }
    }

    private record Negate(Node node) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> values) {
            BigDecimal value = node.eval(values);
            return value == null ? null : value.negate();
        }
    }

    private record Binary(char operator, Node left, Node right) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> values) {
            BigDecimal a = left.eval(values);
            BigDecimal b = right.eval(values);
            if (a == null || b == null) {
                return null;
            }
            return switch (operator) {
                case '+' -> a.add(b);
                case '-' -> a.subtract(b);
                case '*' -> a.multiply(b);
                case '/' -> b.signum() == 0 ? null : a.divide(b, 6, RoundingMode.HALF_UP);
                default -> null;
            };
        }
    }
}
