package mutestudio.mutestudio.config;

import mutestudio.mutestudio.util.TextFormatter;
import mutestudio.mutestudio.util.YamlUtil;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

public final class LangConfig {

    private final Map<String, String> values = new HashMap<>();

    public void load(File file) {
        values.clear();
        Map<String, Object> raw = YamlUtil.load(file);
        String lang = YamlUtil.str(raw, "$lang", "ru_RU");
        Map<String, Object> section = YamlUtil.map(raw, lang);
        for (Map.Entry<String, Object> e : section.entrySet()) values.put(e.getKey(), TextFormatter.stringify(e.getValue()));
    }

    public String get(String key) {
        String v = values.get(key);
        return v == null ? key : v;
    }

    public boolean has(String key) {
        return values.containsKey(key);
    }
}
