package mutestudio.mutestudio.menu.template;

import mutestudio.mutestudio.menu.action.Action;
import mutestudio.mutestudio.menu.action.ActionParser;
import mutestudio.mutestudio.util.Format;
import mutestudio.mutestudio.util.YamlUtil;
import org.bukkit.event.inventory.ClickType;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class MenuParser {

    private static final int ROW = 9;
    private static final int MAX_SIZE = 54;
    private static final int SELL_AREA_LIMIT = 36;
    private static final String DEFAULT_PAGE_FONT = "minecraft:title_6";
    private static final Set<String> RESERVED = Set.of("items", "args", "animation", "menu-events", "container_glyphs",
            "defaults", "default", "include");
    private static final Set<String> ITEM_KEYS = Set.of("material", "name", "lore", "oneOf", "on_click", "on_left_click",
            "on_right_click", "on_shift_left_click", "on_shift_right_click", "on_swap_offhand_click", "on_view");
    private static final Map<String, List<ClickType>> CLICK_KEYS = Map.of(
            "on_left_click", List.of(ClickType.LEFT),
            "on_shift_left_click", List.of(ClickType.SHIFT_LEFT),
            "on_right_click", List.of(ClickType.RIGHT),
            "on_shift_right_click", List.of(ClickType.SHIFT_RIGHT),
            "on_swap_offhand_click", List.of(ClickType.SWAP_OFFHAND),
            "on_middle_click", List.of(ClickType.MIDDLE),
            "on_drop_click", List.of(ClickType.DROP, ClickType.CONTROL_DROP));

    private MenuParser() {
    }

    public static MenuTemplate load(File file) {
        Map<String, Object> raw = YamlUtil.load(file);
        for (String include : YamlUtil.strings(raw.get("include"))) {
            File included = new File(file.getParentFile(), include);
            if (!included.isFile()) throw new IllegalStateException("не найден include " + include);
            YamlUtil.mergeAbsent(raw, YamlUtil.load(included));
        }
        return raw.containsKey("id") ? template(raw) : null;
    }

    public static String normalizeId(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    private static MenuTemplate template(Map<String, Object> raw) {
        String id = normalizeId(YamlUtil.str(raw, "id", ""));
        if (id.isEmpty()) throw new IllegalStateException("пустой id меню");
        MenuKind kind = MenuKind.fromProvider(YamlUtil.str(raw, "provider", "default"));
        int size = Math.max(ROW, Math.min(MAX_SIZE, YamlUtil.integer(raw, "size", MAX_SIZE)));
        size -= size % ROW;

        Map<String, MenuItem> items = new LinkedHashMap<>();
        YamlUtil.map(raw, "items").forEach((key, value) -> {
            if (value instanceof Map<?, ?> map) items.put(key, item(key, YamlUtil.cast(map)));
        });
        Map<String, MenuItem> sections = new LinkedHashMap<>();
        raw.forEach((key, value) -> {
            if (RESERVED.contains(key) || !(value instanceof Map<?, ?> map)) return;
            Map<String, Object> section = YamlUtil.cast(map);
            if (section.keySet().stream().anyMatch(ITEM_KEYS::contains)) sections.put(key, item(key, section));
        });

        List<Integer> area = YamlUtil.slots(raw.get("slots"));
        if (area.isEmpty() && kind == MenuKind.SELL_GUI) {
            for (int i = 0; i < Math.min(SELL_AREA_LIMIT, size - ROW); i++) area.add(i);
        }

        Map<String, String> containerGlyphs = new LinkedHashMap<>();
        YamlUtil.map(raw, "container_glyphs").forEach((key, value) -> containerGlyphs.put(key, String.valueOf(value)));

        TitleSettings title = new TitleSettings(YamlUtil.str(raw, "caption", ""), YamlUtil.str(raw, "search_caption", ""),
                YamlUtil.str(raw, "search_line", TitleSettings.INPUT), YamlUtil.str(raw, "player_lots_line", TitleSettings.INPUT),
                raw.containsKey("title_center") ? YamlUtil.integer(raw, "title_center", -1) : -1,
                YamlUtil.integer(raw, "search_max_width", 0), YamlUtil.str(raw, "page_font", DEFAULT_PAGE_FONT));

        return new MenuTemplate(id, kind, size, YamlUtil.str(raw, "title", ""),
                Collections.unmodifiableMap(new LinkedHashMap<>(YamlUtil.map(raw, "args"))),
                Collections.unmodifiableMap(items), Collections.unmodifiableMap(sections), animation(raw.get("animation")),
                List.copyOf(area), ActionParser.parse(YamlUtil.map(raw, "menu-events").get("on_open")), title,
                Map.copyOf(containerGlyphs), YamlUtil.str(raw, "size_glyphs", ""),
                !"vault".equalsIgnoreCase(YamlUtil.str(raw, "vault_type", "vault_and_active")),
                ticking(items) || ticking(sections));
    }

    private static boolean ticking(Map<String, MenuItem> items) {
        for (MenuItem item : items.values()) {
            if (item.ticking() || item.variants().stream().anyMatch(MenuItem::ticking)) return true;
        }
        return false;
    }

    public static MenuItem item(String key, Map<String, Object> raw) {
        Map<String, Object> base = new LinkedHashMap<>(raw);
        Object oneOf = base.remove("oneOf");
        List<MenuItem> variants = new ArrayList<>();
        if (oneOf instanceof List<?> options) {
            for (Object option : options) {
                if (option instanceof Map<?, ?> map) variants.add(single(key, merge(base, YamlUtil.cast(map)), List.of()));
            }
        }
        return single(key, base, List.copyOf(variants));
    }

    private static Map<String, Object> merge(Map<String, Object> base, Map<String, Object> option) {
        Map<String, Object> merged = new LinkedHashMap<>(base);
        option.forEach((name, value) -> {
            if (name.equals("args") && merged.get("args") instanceof Map<?, ?> baseArgs && value instanceof Map<?, ?> extra) {
                Map<String, Object> args = new LinkedHashMap<>(YamlUtil.cast(baseArgs));
                args.putAll(YamlUtil.cast(extra));
                merged.put(name, args);
            } else {
                merged.put(name, value);
            }
        });
        return merged;
    }

    private static MenuItem single(String key, Map<String, Object> raw, List<MenuItem> variants) {
        Map<ClickType, Action> clicks = new EnumMap<>(ClickType.class);
        CLICK_KEYS.forEach((name, types) -> {
            Object value = raw.get(name);
            if (value == null) return;
            Action action = ActionParser.parse(value);
            for (ClickType type : types) clicks.put(type, action);
        });
        Object amount = raw.get("amount");
        Object enchanted = raw.get("enchanted");
        return new MenuItem(key, List.copyOf(YamlUtil.slots(raw.get("slot"))), YamlUtil.str(raw, "material", null),
                amount == null ? null : String.valueOf(amount),
                raw.containsKey("name") ? YamlUtil.str(raw, "name", "") : null,
                raw.containsKey("lore") ? List.copyOf(YamlUtil.strings(raw.get("lore"))) : null,
                List.copyOf(YamlUtil.strings(raw.get("on_view"))), variants,
                Collections.unmodifiableMap(new LinkedHashMap<>(YamlUtil.map(raw, "args"))),
                clicks.isEmpty() ? Map.of() : Collections.unmodifiableMap(clicks), ActionParser.parse(raw.get("on_click")),
                YamlUtil.integer(raw, "tick_speed", 0), ActionParser.parse(raw.get("on_tick")),
                YamlUtil.bool(raw, "hide_tooltip", false), YamlUtil.bool(raw, "all_flags", false),
                enchanted == null ? null : String.valueOf(enchanted), modelData(raw.get("model_data")));
    }

    private static String modelData(Object raw) {
        if (raw == null) return null;
        if (raw instanceof Number number) return Format.number(number.doubleValue());
        if (raw instanceof Map<?, ?> map) {
            Object floats = map.get("floats");
            if (floats instanceof List<?> list) floats = list.isEmpty() ? null : list.get(0);
            if (floats instanceof Number number) return Format.number(number.doubleValue());
            return floats == null ? null : String.valueOf(floats);
        }
        return String.valueOf(raw);
    }

    private static Map<Long, List<AnimationStep>> animation(Object raw) {
        if (!(raw instanceof List<?> frames)) return Map.of();
        Map<Long, List<AnimationStep>> out = new TreeMap<>();
        for (Object frame : frames) {
            if (!(frame instanceof Map<?, ?> map)) continue;
            Map<String, Object> data = YamlUtil.cast(map);
            long tick = YamlUtil.integer(data, "tick", -1);
            if (tick < 0 || !(data.get("opcodes") instanceof List<?> opcodes)) continue;
            List<AnimationStep> steps = out.computeIfAbsent(tick, t -> new ArrayList<>());
            for (Object opcode : opcodes) {
                if (!(opcode instanceof Map<?, ?> op)) continue;
                op.forEach((name, value) -> {
                    AnimationStep step = step(String.valueOf(name), String.valueOf(value).trim());
                    if (step != null) steps.add(step);
                });
            }
        }
        out.replaceAll((tick, steps) -> List.copyOf(steps));
        return Collections.unmodifiableMap(out);
    }

    private static AnimationStep step(String name, String value) {
        return switch (name) {
            case "set" -> {
                String[] parts = value.split("\\s+", 2);
                yield parts.length < 2 ? null : new AnimationStep.Place(parts[0], List.copyOf(YamlUtil.slots(parts[1])));
            }
            case "remove" -> new AnimationStep.Clear(List.copyOf(YamlUtil.slots(value)));
            case "sound" -> new AnimationStep.Sound(value);
            default -> null;
        };
    }
}
