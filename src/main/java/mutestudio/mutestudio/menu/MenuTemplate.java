package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.util.YamlUtil;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MenuTemplate {

    public final String id;
    public final String provider;
    public final int size;
    public final String title;
    public final Map<String, Object> raw;
    public final Map<String, Object> args;
    public final Map<String, Map<String, Object>> items = new LinkedHashMap<>();
    public final List<Map<String, Object>> animation = new ArrayList<>();
    public final List<Integer> area;
    public final Map<String, Object> events;

    private MenuTemplate(Map<String, Object> raw) {
        this.raw = raw;
        this.id = normalize(YamlUtil.str(raw, "id", ""));
        this.provider = YamlUtil.str(raw, "provider", "default").toLowerCase(Locale.ROOT);
        int s = YamlUtil.integer(raw, "size", 54);
        if (s < 9) s = 9;
        if (s > 54) s = 54;
        this.size = s - s % 9;
        this.title = YamlUtil.str(raw, "title", "");
        this.args = YamlUtil.map(raw, "args");
        for (Map.Entry<String, Object> e : YamlUtil.map(raw, "items").entrySet()) {
            if (e.getValue() instanceof Map) items.put(e.getKey(), YamlUtil.cast(e.getValue()));
        }
        Object anim = raw.get("animation");
        if (anim instanceof List<?> list) {
            for (Object o : list) if (o instanceof Map) animation.add(YamlUtil.cast(o));
        }
        this.area = YamlUtil.slots(raw.get("slots"));
        this.events = YamlUtil.map(raw, "menu-events");
    }

    public static String normalize(String id) {
        if (id == null) return "";
        String s = id.trim().toLowerCase(Locale.ROOT);
        return s;
    }

    public String kind() {
        int i = provider.indexOf(':');
        return i >= 0 ? provider.substring(i + 1) : provider;
    }

    public Map<String, Object> section(String key) {
        Map<String, Object> m = items.get(key);
        if (m != null) return m;
        Object o = raw.get(key);
        return o instanceof Map ? YamlUtil.cast(o) : null;
    }

    public static MenuTemplate load(File file) {
        Map<String, Object> raw = YamlUtil.load(file);
        Object inc = raw.get("include");
        if (inc != null) {
            for (String path : YamlUtil.strings(inc)) {
                File f = new File(file.getParentFile(), path);
                if (f.exists()) YamlUtil.mergeAbsent(raw, YamlUtil.load(f));
            }
        }
        if (!raw.containsKey("id")) return null;
        return new MenuTemplate(raw);
    }
}
