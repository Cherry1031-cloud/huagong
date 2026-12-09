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
            Node left = parseAdditive();
            skipWhitespace();
            String operator = readComparison();
            if (operator == null) {
                return left;
            }
            return new Compare(operator, left, parseAdditive());
        }

        private String readComparison() {
            if (pos + 1 < text.length()) {
                String two = text.substring(pos, pos + 2);
                if (two.equals(">=") || two.equals("<=") || two.equals("==") || two.equals("!=")) {
                    pos += 2;
                    return two;
                }
            }
            if (pos < text.length()) {
                char one = text.charAt(pos);
                if (one == '>' || one == '<') {
                    pos++;
                    return String.valueOf(one);
                }
            }
            return null;
        }

        private Node parseAdditive() {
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
                String name = readIdentifier();
                skipWhitespace();
                if (consume('(')) {
                    return parseFunction(name);
                }
                if (!allowedFields.contains(name)) {
                    throw new IllegalArgumentException("计算表达式引用了不可用字段：" + name);
                }
                return new Reference(name);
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
            return text.substring(start, pos);
        }

        private Node parseFunction(String name) {
            java.util.List<Node> args = new java.util.ArrayList<>();
            skipWhitespace();
            if (!consume(')')) {
                while (true) {
                    args.add(parseExpression());
                    skipWhitespace();
                    if (consume(',')) {
                        continue;
                    }
                    if (consume(')')) {
                        break;
                    }
                    throw new IllegalArgumentException("函数 " + name + " 参数缺少逗号或右括号");
                }
            }
            return new Function(name, args);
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

    private record Compare(String operator, Node left, Node right) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> values) {
            BigDecimal a = left.eval(values);
            BigDecimal b = right.eval(values);
            if (a == null || b == null) {
                return BigDecimal.ZERO;
            }
            int cmp = a.compareTo(b);
            boolean result = switch (operator) {
                case ">" -> cmp > 0;
                case "<" -> cmp < 0;
                case ">=" -> cmp >= 0;
                case "<=" -> cmp <= 0;
                case "==" -> cmp == 0;
                case "!=" -> cmp != 0;
                default -> false;
            };
            return result ? BigDecimal.ONE : BigDecimal.ZERO;
        }
    }

    private record Function(String name, java.util.List<Node> args) implements Node {
        @Override
        public BigDecimal eval(Map<String, BigDecimal> values) {
            String fn = name.toUpperCase(java.util.Locale.ROOT);
            return switch (fn) {
                case "IF" -> {
                    requireArgs(args, 3, name);
                    BigDecimal condition = args.get(0).eval(values);
                    if (condition == null) {
                        yield null;
                    }
                    yield (condition.signum() != 0 ? args.get(1) : args.get(2)).eval(values);
                }
                case "ROUND" -> {
                    if (args.size() != 2) {
                        throw new IllegalArgumentException("ROUND 需要 2 个参数");
                    }
                    BigDecimal value = args.get(0).eval(values);
                    BigDecimal digits = args.get(1).eval(values);
                    yield value == null || digits == null ? null
                            : value.setScale(digits.intValue(), RoundingMode.HALF_UP);
                }
                case "ABS" -> {
                    requireArgs(args, 1, name);
                    BigDecimal value = args.get(0).eval(values);
                    yield value == null ? null : value.abs();
                }
                case "MAX" -> aggregate(values, true);
                case "MIN" -> aggregate(values, false);
                case "YEAR" -> datePart(values, 10000);
                case "MONTH" -> datePart(values, 100);
                default -> throw new IllegalArgumentException("不支持的函数：" + name);
            };
        }

        private BigDecimal aggregate(Map<String, BigDecimal> values, boolean max) {
            if (args.isEmpty()) {
                throw new IllegalArgumentException(name + " 至少需要 1 个参数");
            }
            BigDecimal result = null;
            for (Node arg : args) {
                BigDecimal value = arg.eval(values);
                if (value == null) {
                    continue;
                }
                if (result == null) {
                    result = value;
                } else {
                    result = max ? result.max(value) : result.min(value);
                }
            }
            return result;
        }

        /** Dates may be stored as yyyyMMdd numbers in report sources. */
        private BigDecimal datePart(Map<String, BigDecimal> values, int divisor) {
            requireArgs(args, 1, name);
            BigDecimal value = args.get(0).eval(values);
            if (value == null) {
                return null;
            }
            long number = value.abs().longValue();
            if (divisor == 10000) {
                return BigDecimal.valueOf(number / 10000);
            }
            return BigDecimal.valueOf((number % 10000) / 100);
        }

        private static void requireArgs(java.util.List<Node> args, int count, String name) {
            if (args.size() != count) {
                throw new IllegalArgumentException(name + " 需要 " + count + " 个参数");
            }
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
