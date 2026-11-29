package mutestudio.mutestudio.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MathParser {

    private final String s;
    private int pos;

    private MathParser(String s) {
        this.s = s.replace(",", "").replace(" ", "");
    }

    public static double eval(String expr) {
        try {
            MathParser m = new MathParser(expr);
            double v = m.expr();
            return m.pos == m.s.length() ? v : Double.NaN;
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    private double expr() {
        double v = term();
        while (pos < s.length()) {
            char c = s.charAt(pos);
            if (c == '+') {
                pos++;
                v += term();
            } else if (c == '-') {
                pos++;
                v -= term();
            } else break;
        }
        return v;
    }

    private double term() {
        double v = factor();
        while (pos < s.length()) {
            char c = s.charAt(pos);
            if (c == '*') {
                pos++;
                v *= factor();
            } else if (c == '/') {
                pos++;
                v /= factor();
            } else if (c == '%') {
                pos++;
                v %= factor();
            } else break;
        }
        return v;
    }

    private double factor() {
        if (pos >= s.length()) throw new IllegalStateException();
        char c = s.charAt(pos);
        if (c == '-') {
            pos++;
            return -factor();
        }
        if (c == '+') {
            pos++;
            return factor();
        }
        if (c == '(') {
            pos++;
            double v = expr();
            expect(')');
            return v;
        }
        if (Character.isDigit(c) || c == '.') {
            int start = pos;
            while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.' || s.charAt(pos) == 'E' || s.charAt(pos) == 'e')) pos++;
            return Double.parseDouble(s.substring(start, pos));
        }
        if (Character.isLetter(c)) {
            int start = pos;
            while (pos < s.length() && Character.isLetter(s.charAt(pos))) pos++;
            String name = s.substring(start, pos).toLowerCase(Locale.ROOT);
            expect('(');
            List<Double> args = new ArrayList<>();
            if (pos < s.length() && s.charAt(pos) != ')') {
                args.add(expr());
                while (pos < s.length() && s.charAt(pos) == ';') {
                    pos++;
                    args.add(expr());
                }
            }
            expect(')');
            double a = args.isEmpty() ? 0 : args.get(0);
            return switch (name) {
                case "ceil" -> Math.ceil(a);
                case "floor" -> Math.floor(a);
                case "round" -> Math.round(a);
                case "abs" -> Math.abs(a);
                case "sqrt" -> Math.sqrt(a);
                case "min" -> args.stream().mapToDouble(Double::doubleValue).min().orElse(0);
                case "max" -> args.stream().mapToDouble(Double::doubleValue).max().orElse(0);
                default -> throw new IllegalStateException();
            };
        }
        throw new IllegalStateException();
    }

    private void expect(char c) {
        if (pos >= s.length() || s.charAt(pos) != c) throw new IllegalStateException();
        pos++;
    }
}
