package mutestudio.mutestudio.util;

import java.util.Locale;
import java.util.regex.Pattern;

public record Glob(String source, Pattern pattern) {

    public static Glob compile(String glob) {
        String lower = glob.toLowerCase(Locale.ROOT);
        if (lower.indexOf('*') < 0) return new Glob(lower, null);
        StringBuilder sb = new StringBuilder();
        String[] parts = lower.split("\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(".*");
            if (!parts[i].isEmpty()) sb.append(Pattern.quote(parts[i]));
        }
        return new Glob(lower, Pattern.compile(sb.toString()));
    }

    public boolean matches(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        return pattern == null ? source.equals(lower) : pattern.matcher(lower).matches();
    }
}
