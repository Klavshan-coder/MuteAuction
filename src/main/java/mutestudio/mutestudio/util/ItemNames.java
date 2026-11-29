package mutestudio.mutestudio.util;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class ItemNames {

    private static final Map<String, String> NAMES = new HashMap<>();

    private ItemNames() {
    }

    public static void load(InputStream in) {
        NAMES.clear();
        if (in == null) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq > 0) NAMES.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
        } catch (Exception ignored) {
        }
    }

    public static String get(String materialKey) {
        String key = materialKey.toLowerCase(Locale.ROOT);
        String v = NAMES.get(key);
        if (v != null) return v;
        String pretty = key.replace('_', ' ');
        return pretty.isEmpty() ? pretty : Character.toUpperCase(pretty.charAt(0)) + pretty.substring(1);
    }

    public static boolean has(String materialKey) {
        return NAMES.containsKey(materialKey.toLowerCase(Locale.ROOT));
    }
}
