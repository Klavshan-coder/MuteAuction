package mutestudio.mutestudio.config;

import mutestudio.mutestudio.model.LotFilter;
import mutestudio.mutestudio.util.YamlUtil;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class CategoryConfig {

    private static final String SEARCH_GLYPH = "search";
    private static final String DEFAULT_GLYPH = "default";

    private final Map<String, String> filters;
    private final Map<String, String> glyphs;

    private CategoryConfig(Map<String, String> filters, Map<String, String> glyphs) {
        this.filters = filters;
        this.glyphs = glyphs;
    }

    public static CategoryConfig load(File file) {
        Map<String, Object> root = YamlUtil.load(file);
        Map<String, String> filters = new LinkedHashMap<>();
        Map<String, String> glyphs = new LinkedHashMap<>();
        YamlUtil.map(root, "categories").forEach((id, filter) -> filters.put(id, filter == null ? "" : String.valueOf(filter)));
        YamlUtil.map(root, "glyphs").forEach((id, glyph) -> glyphs.put(id, glyph == null ? "" : String.valueOf(glyph)));
        filters.putIfAbsent(LotFilter.ALL_CATEGORIES, "");
        return new CategoryConfig(java.util.Collections.unmodifiableMap(filters), Map.copyOf(glyphs));
    }

    public String filter(String id) {
        return filters.getOrDefault(id, "");
    }

    public String resolve(String id) {
        if (id == null) return LotFilter.ALL_CATEGORIES;
        String key = id.toLowerCase(Locale.ROOT);
        return filters.containsKey(key) ? key : LotFilter.ALL_CATEGORIES;
    }

    public String glyph(LotFilter filter) {
        String glyph = glyphs.get(filter.filtered() ? SEARCH_GLYPH : filter.category());
        if (glyph == null) glyph = glyphs.get(DEFAULT_GLYPH);
        return glyph == null ? "" : glyph;
    }
}
