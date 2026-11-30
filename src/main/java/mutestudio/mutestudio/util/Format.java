package mutestudio.mutestudio.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

public final class Format {

    private static final int MAX_INPUT_LENGTH = 48;
    private static final double MAX_PRICE = 1.0E15;
    private static final ThreadLocal<DecimalFormat> PRICE_FORMAT =
            ThreadLocal.withInitial(() -> new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US)));

    private Format() {
    }

    public static String price(double value) {
        return PRICE_FORMAT.get().format(value);
    }

    public static String number(double value) {
        return value == Math.rint(value) && !Double.isInfinite(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    public static String stringify(Object value) {
        if (value instanceof List<?>) return String.join("\n", YamlUtil.strings(value));
        if (value instanceof Double d) return number(d);
        return String.valueOf(value);
    }

    public static String safe(String text) {
        if (text == null) return "";
        return text.replace('%', '％').replace('{', '｛').replace('}', '｝');
    }

    public static String cleanInput(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == ' ' || c == '_' || c == '-' || c == '.' || c == ':') sb.append(c);
        }
        String out = sb.toString().trim().replaceAll("\\s+", " ");
        return out.length() > MAX_INPUT_LENGTH ? out.substring(0, MAX_INPUT_LENGTH) : out;
    }

    public static double parsePrice(String text) {
        if (text == null) return Double.NaN;
        String t = text.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("_", "").replace("$", "");
        double multiplier = 1;
        while (!t.isEmpty()) {
            char c = t.charAt(t.length() - 1);
            if (c == 'k' || c == 'к') multiplier *= 1000;
            else if (c == 'm' || c == 'м') multiplier *= 1_000_000;
            else if (c == 'b') multiplier *= 1_000_000_000;
            else break;
            t = t.substring(0, t.length() - 1);
        }
        if (!t.matches("[0-9]+(\\.[0-9]+)?")) return Double.NaN;
        double value = Math.floor(Double.parseDouble(t) * multiplier * 100) / 100;
        return value > 0 && value <= MAX_PRICE ? value : Double.NaN;
    }

    public static long parseDuration(String text) {
        if (text == null || text.isBlank()) return 0;
        long total = 0;
        boolean any = false;
        StringBuilder number = new StringBuilder();
        for (char c : text.trim().toLowerCase(Locale.ROOT).toCharArray()) {
            if (Character.isDigit(c) || c == '.') {
                number.append(c);
                any = true;
                continue;
            }
            if (Character.isWhitespace(c)) continue;
            if (number.isEmpty()) return -1;
            long unit = switch (c) {
                case 's' -> 1000L;
                case 'm' -> 60_000L;
                case 'h' -> 3_600_000L;
                case 'd' -> 86_400_000L;
                case 'w' -> 604_800_000L;
                default -> -1;
            };
            if (unit < 0) return -1;
            total += (long) (parseNumber(number) * unit);
            number.setLength(0);
        }
        if (!number.isEmpty()) total += (long) (parseNumber(number) * 1000L);
        return any ? total : -1;
    }

    private static double parseNumber(CharSequence value) {
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
