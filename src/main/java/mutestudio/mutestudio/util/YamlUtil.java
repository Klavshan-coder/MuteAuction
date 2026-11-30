package mutestudio.mutestudio.util;

import org.bukkit.configuration.ConfigurationSection;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class YamlUtil {

    private YamlUtil() {
    }

    public static Map<String, Object> load(File file) {
        if (!file.exists()) return new LinkedHashMap<>();
        try {
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            Object parsed = new Yaml().load(text);
            Object expanded = expand(parsed);
            if (expanded instanceof Map) return cast(expanded);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Ошибка чтения " + file.getName() + ": " + e.getMessage(), e);
        }
        return new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> cast(Object o) {
        return (Map<String, Object>) o;
    }

    private static Object expand(Object o) {
        if (o instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            Object deep = null;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String key = String.valueOf(e.getKey());
                if (key.equals("<<+")) {
                    deep = e.getValue();
                    continue;
                }
                out.put(key, expand(e.getValue()));
            }
            if (deep instanceof List<?> list) {
                for (Object src : list) if (src instanceof Map) mergeAbsent(out, cast(expand(src)));
            } else if (deep instanceof Map) {
                mergeAbsent(out, cast(expand(deep)));
            }
            return out;
        }
        if (o instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object x : list) out.add(expand(x));
            return out;
        }
        return o;
    }

    public static void mergeAbsent(Map<String, Object> target, Map<String, Object> src) {
        for (Map.Entry<String, Object> e : src.entrySet()) {
            Object cur = target.get(e.getKey());
            if (!target.containsKey(e.getKey())) {
                target.put(e.getKey(), copy(e.getValue()));
            } else if (cur instanceof Map && e.getValue() instanceof Map) {
                mergeAbsent(cast(cur), cast(e.getValue()));
            }
        }
    }

    public static Object copy(Object o) {
        if (o instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : map.entrySet()) out.put(String.valueOf(e.getKey()), copy(e.getValue()));
            return out;
        }
        if (o instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object x : list) out.add(copy(x));
            return out;
        }
        return o;
    }

    public static Map<String, Object> toMap(ConfigurationSection section) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (section == null) return out;
        for (String key : section.getKeys(false)) {
            Object v = section.get(key);
            out.put(key, v instanceof ConfigurationSection child ? toMap(child) : v);
        }
        return out;
    }

    public static Map<String, Object> map(Map<String, Object> m, String key) {
        Object o = m == null ? null : m.get(key);
        return o instanceof Map ? cast(o) : new LinkedHashMap<>();
    }

    public static String str(Map<String, Object> m, String key, String def) {
        Object o = m == null ? null : m.get(key);
        return o == null ? def : String.valueOf(o);
    }

    public static int integer(Map<String, Object> m, String key, int def) {
        Object o = m == null ? null : m.get(key);
        if (o instanceof Number n) return n.intValue();
        if (o != null) {
            try {
                return (int) Double.parseDouble(String.valueOf(o).trim());
            } catch (NumberFormatException e) {
                return def;
            }
        }
        return def;
    }

    public static boolean bool(Map<String, Object> m, String key, boolean def) {
        Object o = m == null ? null : m.get(key);
        if (o instanceof Boolean b) return b;
        if (o != null) return Boolean.parseBoolean(String.valueOf(o).trim());
        return def;
    }

    public static List<String> strings(Map<String, Object> m, String key) {
        Object o = m == null ? null : m.get(key);
        return strings(o);
    }

    public static List<String> strings(Object o) {
        if (o == null) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        flatten(o, out);
        return out;
    }

    private static void flatten(Object o, List<String> out) {
        if (o instanceof List<?> list) {
            for (Object x : list) flatten(x, out);
        } else if (o != null) {
            out.add(String.valueOf(o));
        }
    }

    public static List<Integer> slots(Object o) {
        List<Integer> out = new ArrayList<>();
        if (o == null) return out;
        if (o instanceof Number n) {
            out.add(n.intValue());
            return out;
        }
        if (o instanceof List<?> list) {
            for (Object x : list) out.addAll(slots(x));
            return out;
        }
        for (String part : String.valueOf(o).split(",")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            try {
                int dash = p.indexOf('-');
                if (dash > 0) {
                    int a = Integer.parseInt(p.substring(0, dash).trim());
                    int b = Integer.parseInt(p.substring(dash + 1).trim());
                    for (int i = Math.min(a, b); i <= Math.max(a, b); i++) out.add(i);
                } else {
                    out.add(Integer.parseInt(p));
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("неверный номер слота: " + p, e);
            }
        }
        return out;
    }
}
