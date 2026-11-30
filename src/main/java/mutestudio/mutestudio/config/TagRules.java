package mutestudio.mutestudio.config;

import mutestudio.mutestudio.util.Glob;
import mutestudio.mutestudio.util.YamlUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

public record TagRules(List<Glob> cleanup, Map<String, List<String>> appender, NavigableMap<Integer, String> damage,
                       Map<String, String> aliases, Map<String, String> search) {

    private static final String DEFAULT_LANGUAGE = "ru_RU";

    public static TagRules load(File file) {
        Map<String, Object> raw = YamlUtil.load(file);
        List<Glob> cleanup = YamlUtil.strings(raw, "cleanup").stream().map(Glob::compile).toList();

        Map<String, List<String>> appender = new LinkedHashMap<>();
        YamlUtil.map(raw, "tag_appender").forEach((tag, value) -> appender.put(tag, YamlUtil.strings(value)));

        TreeMap<Integer, String> damage = new TreeMap<>();
        YamlUtil.map(raw, "damage_extract").forEach((tag, value) -> damage.put(YamlUtil.integer(Map.of("v", value), "v", 0), tag));

        Map<String, Object> searchRoot = YamlUtil.map(raw, "search");
        String language = searchRoot.containsKey(DEFAULT_LANGUAGE) || searchRoot.isEmpty()
                ? DEFAULT_LANGUAGE : searchRoot.keySet().iterator().next();
        Map<String, Object> lang = YamlUtil.map(searchRoot, language);
        Map<String, String> aliases = new LinkedHashMap<>();
        YamlUtil.map(lang, "aliases").forEach((key, value) -> aliases.put(normalize(key), normalize(String.valueOf(value))));
        Map<String, String> search = new LinkedHashMap<>();
        YamlUtil.map(lang, "search").forEach((key, value) -> search.put(applyAliases(aliases, key), String.valueOf(value)));

        return new TagRules(cleanup, java.util.Collections.unmodifiableMap(appender),
                java.util.Collections.unmodifiableNavigableMap(damage),
                Map.copyOf(aliases), java.util.Collections.unmodifiableMap(search));
    }

    public static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е').trim();
    }

    public String applyAliases(String text) {
        return applyAliases(aliases, text);
    }

    private static String applyAliases(Map<String, String> aliases, String text) {
        StringBuilder sb = new StringBuilder();
        for (String word : normalize(text).split("\\s+")) {
            if (word.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(aliases.getOrDefault(word, word));
        }
        return sb.toString();
    }

    public List<String> resolveSearch(String query) {
        List<String> out = new ArrayList<>();
        String normalized = applyAliases(query);
        if (normalized.isEmpty()) return out;
        String exact = search.get(normalized);
        if (exact != null) {
            out.add(exact);
        } else {
            String[] words = normalized.split(" ");
            for (Map.Entry<String, String> entry : search.entrySet()) {
                if (matchesAll(words, entry.getKey().split(" "))) out.add(entry.getValue());
            }
        }
        String raw = normalize(query).replace(' ', '_');
        if (raw.matches("[a-z0-9_:/*!&|]+")) out.add(raw);
        return out;
    }

    private static boolean matchesAll(String[] words, String[] keyWords) {
        for (String word : words) {
            boolean found = false;
            for (String key : keyWords) {
                if (key.startsWith(word) || (key.length() >= 2 && word.startsWith(key))) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }
}
