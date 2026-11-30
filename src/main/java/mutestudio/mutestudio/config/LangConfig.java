package mutestudio.mutestudio.config;

import mutestudio.mutestudio.util.YamlUtil;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public final class LangConfig {

    private static final String DEFAULT_LANGUAGE = "ru_RU";

    private final Map<String, String> values;

    private LangConfig(Map<String, String> values) {
        this.values = values;
    }

    public static LangConfig load(File file) {
        Map<String, Object> root = YamlUtil.load(file);
        String language = YamlUtil.str(root, "$lang", DEFAULT_LANGUAGE);
        Map<String, String> values = new HashMap<>();
        YamlUtil.map(root, language).forEach((key, value) -> values.put(key, String.valueOf(value)));
        if (values.isEmpty()) throw new ConfigException("lang.yml: не найден раздел " + language);
        return new LangConfig(Map.copyOf(values));
    }

    public String get(String key) {
        return values.getOrDefault(key, key);
    }
}
