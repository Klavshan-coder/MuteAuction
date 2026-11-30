package mutestudio.mutestudio.util;

import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ConditionParser {

    private static final Pattern OP = Pattern.compile("^(.*?)\\s*(>=|<=|!=|==|>|<)\\s*(.*)$");

    private ConditionParser() {
    }

    public static boolean test(String raw, Player p) {
        if (raw == null) return true;
        String s = raw.trim();
        if (s.isEmpty()) return true;
        String low = s.toLowerCase(Locale.ROOT);
        if (low.startsWith("!has ")) return p == null || !p.hasPermission(s.substring(5).trim());
        if (low.startsWith("has ")) return p != null && p.hasPermission(s.substring(4).trim());
        Matcher m = OP.matcher(s);
        if (m.matches() && !m.group(1).isEmpty()) {
            String a = m.group(1).trim();
            String b = m.group(3).trim();
            Double x = num(a), y = num(b);
            String op = m.group(2);
            if (x != null && y != null) {
                return switch (op) {
                    case ">=" -> x >= y;
                    case "<=" -> x <= y;
                    case ">" -> x > y;
                    case "<" -> x < y;
                    case "==" -> x.doubleValue() == y.doubleValue();
                    default -> x.doubleValue() != y.doubleValue();
                };
            }
            return switch (op) {
                case "==" -> a.equalsIgnoreCase(b);
                case "!=" -> !a.equalsIgnoreCase(b);
                default -> false;
            };
        }
        if (s.startsWith("!")) return !test(s.substring(1), p);
        if (low.equals("true") || low.equals("yes")) return true;
        if (low.equals("false") || low.equals("no")) return false;
        Double n = num(s);
        if (n != null) return n != 0;
        return false;
    }

    private static Double num(String s) {
        try {
            return Double.parseDouble(s.replace(",", "").replace(" ", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
