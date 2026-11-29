package mutestudio.mutestudio.auction;

import mutestudio.mutestudio.util.YamlUtil;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.ShulkerBox;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public final class TagManager {

    private static final Map<String, Pattern> GLOBS = new ConcurrentHashMap<>();

    private final Map<Material, Set<String>> vanilla = new EnumMap<>(Material.class);
    private final List<String> cleanup = new ArrayList<>();
    private final Map<String, Object> appender = new LinkedHashMap<>();
    private final TreeMap<Integer, String> damage = new TreeMap<>();
    private final Map<String, String> aliases = new LinkedHashMap<>();
    private final Map<String, String> search = new LinkedHashMap<>();

    public void load(File file, Logger log) {
        Map<String, Object> raw = YamlUtil.load(file);
        cleanup.clear();
        cleanup.addAll(YamlUtil.strings(raw, "cleanup"));
        appender.clear();
        appender.putAll(YamlUtil.map(raw, "tag_appender"));
        damage.clear();
        for (Map.Entry<String, Object> e : YamlUtil.map(raw, "damage_extract").entrySet()) {
            damage.put(YamlUtil.integer(Map.of("v", e.getValue()), "v", 0), e.getKey());
        }
        aliases.clear();
        search.clear();
        Map<String, Object> s = YamlUtil.map(raw, "search");
        Map<String, Object> lang = s.isEmpty() ? s : YamlUtil.map(s, s.containsKey("ru_RU") ? "ru_RU" : s.keySet().iterator().next());
        for (Map.Entry<String, Object> e : YamlUtil.map(lang, "aliases").entrySet()) aliases.put(norm(e.getKey()), norm(String.valueOf(e.getValue())));
        for (Map.Entry<String, Object> e : YamlUtil.map(lang, "search").entrySet()) search.put(normalize(e.getKey()), String.valueOf(e.getValue()));
        loadVanilla(log);
    }

    private void loadVanilla(Logger log) {
        vanilla.clear();
        try {
            Iterable<Tag<Material>> tags = Bukkit.getTags("items", Material.class);
            for (Tag<Material> tag : tags) {
                String name = tag.getKey().getKey();
                for (Object o : tag.getValues()) {
                    if (o instanceof Material m) vanilla.computeIfAbsent(m, k -> new HashSet<>()).add(name);
                }
            }
        } catch (Throwable t) {
            log.warning("Не удалось загрузить ванильные теги предметов: " + t.getMessage());
        }
    }

    public Set<String> compute(ItemStack item) {
        Set<String> t = new HashSet<>();
        Material m = item.getType();
        String key = m.name().toLowerCase(Locale.ROOT);
        t.add(key);
        Set<String> v = vanilla.get(m);
        if (v != null) t.addAll(v);
        if (!cleanup.isEmpty()) t.removeIf(x -> !x.equals(key) && cleanup.stream().anyMatch(g -> glob(g, x)));
        try {
            if (m.isBlock()) t.add("block");
            if (m.isEdible()) t.add("edible");
        } catch (Throwable ignored) {
        }
        ItemMeta meta = item.hasItemMeta() ? item.getItemMeta() : null;
        boolean plain = true;
        if (meta != null) {
            try {
                plain = !meta.hasDisplayName() && !meta.hasLore() && !meta.hasEnchants();
                enchants(t, meta.getEnchants());
                if (meta instanceof EnchantmentStorageMeta es) enchants(t, es.getStoredEnchants());
                int max = m.getMaxDurability();
                if (meta instanceof Damageable d && max > 0 && !damage.isEmpty()) {
                    int pct = d.getDamage() * 100 / max;
                    Map.Entry<Integer, String> e = damage.higherEntry(pct);
                    t.add(e != null ? e.getValue() : damage.lastEntry().getValue());
                }
                if (meta instanceof BlockStateMeta bsm && bsm.hasBlockState()) {
                    BlockState state = bsm.getBlockState();
                    if (state instanceof ShulkerBox box) {
                        boolean empty = true;
                        for (ItemStack s : box.getInventory().getContents()) {
                            if (s != null && !s.getType().isAir()) {
                                empty = false;
                                break;
                            }
                        }
                        t.add(empty ? "empty_container" : "container");
                    } else if (state instanceof CreatureSpawner cs) {
                        Object type = cs.getSpawnedType();
                        if (type instanceof Keyed k) t.add(k.getKey().getKey());
                    }
                }
                if (meta instanceof BundleMeta bm) {
                    List<ItemStack> items = bm.getItems();
                    if (items == null || items.isEmpty()) {
                        t.add("empty_container");
                        t.add("empty_bundle");
                    } else {
                        t.add("container");
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (key.endsWith("shulker_box") && !t.contains("container")) t.add("empty_container");
        if (key.endsWith("bundle") && !t.contains("container")) {
            t.add("empty_container");
            t.add("empty_bundle");
        }
        if (plain) t.add("has_no_componets");
        for (Map.Entry<String, Object> e : appender.entrySet()) {
            Object val = e.getValue();
            if (val instanceof List<?> list) {
                for (Object o : list) {
                    if (matches(String.valueOf(o), t)) {
                        t.add(e.getKey());
                        break;
                    }
                }
            } else if (val != null && matches(String.valueOf(val), t)) {
                t.add(e.getKey());
            }
        }
        return t;
    }

    private static void enchants(Set<String> t, Map<?, Integer> map) {
        if (map == null) return;
        for (Map.Entry<?, Integer> e : map.entrySet()) {
            if (e.getKey() instanceof Keyed k) {
                String n = k.getKey().getKey();
                t.add(n);
                t.add(n + ":" + e.getValue());
            }
        }
    }

    public boolean matches(String expr, Set<String> tags) {
        if (expr == null) return true;
        String e = expr.trim();
        if (e.isEmpty()) return true;
        for (String or : e.split("\\|")) {
            boolean all = true;
            boolean any = false;
            for (String and : or.split("&")) {
                String term = and.trim();
                if (term.isEmpty()) continue;
                any = true;
                boolean neg = term.startsWith("!");
                if (neg) term = term.substring(1).trim();
                boolean has = has(tags, term.toLowerCase(Locale.ROOT));
                if (neg == has) {
                    all = false;
                    break;
                }
            }
            if (any && all) return true;
        }
        return false;
    }

    private static boolean has(Set<String> tags, String term) {
        if (term.indexOf('*') < 0) return tags.contains(term);
        for (String t : tags) if (glob(term, t)) return true;
        return false;
    }

    public static boolean glob(String glob, String s) {
        if (glob.indexOf('*') < 0) return glob.equalsIgnoreCase(s);
        Pattern p = GLOBS.computeIfAbsent(glob.toLowerCase(Locale.ROOT), g -> {
            StringBuilder sb = new StringBuilder();
            String[] parts = g.split("\\*", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) sb.append(".*");
                if (!parts[i].isEmpty()) sb.append(Pattern.quote(parts[i]));
            }
            return Pattern.compile(sb.toString());
        });
        return p.matcher(s.toLowerCase(Locale.ROOT)).matches();
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ё', 'е').trim();
    }

    private String normalize(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : norm(s).split("\\s+")) {
            if (w.isEmpty()) continue;
            String a = aliases.getOrDefault(w, w);
            if (sb.length() > 0) sb.append(' ');
            sb.append(a);
        }
        return sb.toString();
    }

    public List<String> resolveSearch(String query) {
        List<String> out = new ArrayList<>();
        String q = normalize(query);
        if (q.isEmpty()) return out;
        String[] words = q.split(" ");
        String exact = search.get(q);
        if (exact != null) out.add(exact);
        else {
            for (Map.Entry<String, String> e : search.entrySet()) {
                String[] keyWords = e.getKey().split(" ");
                boolean all = true;
                for (String w : words) {
                    boolean found = false;
                    for (String k : keyWords) {
                        if (k.startsWith(w) || (k.length() >= 2 && w.startsWith(k))) {
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        all = false;
                        break;
                    }
                }
                if (all) out.add(e.getValue());
            }
        }
        String raw = norm(query).replace(' ', '_');
        if (raw.matches("[a-z0-9_:/*!&|]+")) out.add(raw);
        return out;
    }
}
