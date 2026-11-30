package mutestudio.mutestudio.service;

import mutestudio.mutestudio.cache.TtlCache;
import mutestudio.mutestudio.config.TagRules;
import mutestudio.mutestudio.util.Glob;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

public final class ItemTagService {

    public static final String CONTAINER = "container";
    public static final String EMPTY_CONTAINER = "empty_container";
    private static final String EMPTY_BUNDLE = "empty_bundle";
    private static final String NO_COMPONENTS = "has_no_componets";
    private static final long GLOB_TTL = 600_000L;
    private static final int GLOB_CACHE_SIZE = 2048;

    private final Supplier<TagRules> rules;
    private final Map<Material, Set<String>> vanilla;
    private final TtlCache<String, Glob> globs = new TtlCache<>(GLOB_TTL, GLOB_CACHE_SIZE);

    public ItemTagService(Supplier<TagRules> rules) {
        this.rules = rules;
        this.vanilla = loadVanilla();
    }

    private static Map<Material, Set<String>> loadVanilla() {
        Map<Material, Set<String>> out = new EnumMap<>(Material.class);
        for (Tag<Material> tag : Bukkit.getTags(Tag.REGISTRY_ITEMS, Material.class)) {
            String name = tag.getKey().getKey();
            for (Material material : tag.getValues()) out.computeIfAbsent(material, k -> new HashSet<>()).add(name);
        }
        out.replaceAll((material, tags) -> Set.copyOf(tags));
        return out;
    }

    public void clearCache() {
        globs.invalidateAll();
    }

    public void cleanupCache() {
        globs.cleanup();
    }

    public Set<String> compute(ItemStack item) {
        TagRules r = rules.get();
        Set<String> tags = new HashSet<>();
        Material material = item.getType();
        String key = material.name().toLowerCase(Locale.ROOT);
        tags.add(key);
        tags.addAll(vanilla.getOrDefault(material, Set.of()));
        if (!r.cleanup().isEmpty()) {
            tags.removeIf(tag -> !tag.equals(key) && r.cleanup().stream().anyMatch(glob -> glob.matches(tag)));
        }
        if (material.isBlock()) tags.add("block");
        if (material.isEdible()) tags.add("edible");
        boolean plain = !item.hasItemMeta() || componentTags(item, item.getItemMeta(), r, tags);
        if (key.endsWith("shulker_box") && !tags.contains(CONTAINER)) tags.add(EMPTY_CONTAINER);
        if (key.endsWith("bundle") && !tags.contains(CONTAINER)) {
            tags.add(EMPTY_CONTAINER);
            tags.add(EMPTY_BUNDLE);
        }
        if (plain) tags.add(NO_COMPONENTS);
        for (Map.Entry<String, List<String>> entry : r.appender().entrySet()) {
            for (String expression : entry.getValue()) {
                if (matches(expression, tags)) {
                    tags.add(entry.getKey());
                    break;
                }
            }
        }
        return tags;
    }

    private boolean componentTags(ItemStack item, ItemMeta meta, TagRules r, Set<String> tags) {
        boolean plain = !meta.hasDisplayName() && !meta.hasLore() && !meta.hasEnchants();
        enchants(tags, meta.getEnchants());
        if (meta instanceof EnchantmentStorageMeta stored) enchants(tags, stored.getStoredEnchants());
        int maxDurability = item.getType().getMaxDurability();
        if (meta instanceof Damageable damageable && maxDurability > 0 && !r.damage().isEmpty()) {
            int percent = damageable.getDamage() * 100 / maxDurability;
            Map.Entry<Integer, String> entry = r.damage().higherEntry(percent);
            tags.add(entry != null ? entry.getValue() : r.damage().lastEntry().getValue());
        }
        if (meta instanceof BlockStateMeta stateMeta && stateMeta.hasBlockState()) {
            BlockState state = stateMeta.getBlockState();
            if (state instanceof ShulkerBox box) {
                tags.add(isEmpty(box.getInventory().getContents()) ? EMPTY_CONTAINER : CONTAINER);
            } else if (state instanceof CreatureSpawner spawner) {
                EntityType type = spawner.getSpawnedType();
                if (type != null) tags.add(type.getKey().getKey());
            }
        }
        if (meta instanceof BundleMeta bundle) {
            if (bundle.getItems().isEmpty()) {
                tags.add(EMPTY_CONTAINER);
                tags.add(EMPTY_BUNDLE);
            } else {
                tags.add(CONTAINER);
            }
        }
        return plain;
    }

    private static boolean isEmpty(ItemStack[] contents) {
        for (ItemStack stack : contents) {
            if (stack != null && !stack.getType().isAir()) return false;
        }
        return true;
    }

    private static void enchants(Set<String> tags, Map<?, Integer> enchants) {
        for (Map.Entry<?, Integer> entry : enchants.entrySet()) {
            if (entry.getKey() instanceof Keyed keyed) {
                String name = keyed.getKey().getKey();
                tags.add(name);
                tags.add(name + ":" + entry.getValue());
            }
        }
    }

    public boolean matches(String expression, Set<String> tags) {
        if (expression == null || expression.isBlank()) return true;
        for (String alternative : expression.split("\\|")) {
            boolean all = true;
            boolean any = false;
            for (String part : alternative.split("&")) {
                String term = part.trim();
                if (term.isEmpty()) continue;
                any = true;
                boolean negate = term.startsWith("!");
                if (negate) term = term.substring(1).trim();
                if (negate == has(tags, term.toLowerCase(Locale.ROOT))) {
                    all = false;
                    break;
                }
            }
            if (any && all) return true;
        }
        return false;
    }

    public boolean matchesAny(List<String> expressions, Set<String> tags) {
        for (String expression : expressions) {
            if (matches(expression, tags)) return true;
        }
        return false;
    }

    private boolean has(Set<String> tags, String term) {
        if (term.indexOf('*') < 0) return tags.contains(term);
        Glob glob = globs.get(term, Glob::compile);
        for (String tag : tags) {
            if (glob.matches(tag)) return true;
        }
        return false;
    }

    public List<String> resolveSearch(String query) {
        return rules.get().resolveSearch(query);
    }
}
