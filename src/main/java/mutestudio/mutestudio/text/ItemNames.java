package mutestudio.mutestudio.text;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import mutestudio.mutestudio.util.Format;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ItemNames {

    private final Map<String, String> names;

    private ItemNames(Map<String, String> names) {
        this.names = names;
    }

    public static ItemNames load(InputStream in) throws IOException {
        Map<String, String> names = new HashMap<>();
        if (in != null) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    int eq = line.indexOf('=');
                    if (eq > 0) names.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
                }
            }
        }
        return new ItemNames(Map.copyOf(names));
    }

    public boolean has(String materialKey) {
        return names.containsKey(materialKey.toLowerCase(Locale.ROOT));
    }

    public String get(String materialKey) {
        String key = materialKey.toLowerCase(Locale.ROOT);
        String name = names.get(key);
        if (name != null) return name;
        String pretty = key.replace('_', ' ');
        return pretty.isEmpty() ? pretty : Character.toUpperCase(pretty.charAt(0)) + pretty.substring(1);
    }

    public String displayName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return Format.safe(Components.serialize(meta.displayName()));
        Material material = item.getType();
        String key = material.name().toLowerCase(Locale.ROOT);
        if (has(key)) return Format.safe(get(key));
        return "<lang:" + (material.isBlock() ? "block" : "item") + ".minecraft." + key + ">";
    }

    public String plainName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return Format.safe(Components.plain(meta.displayName()).replace("<", "\\<"));
        return get(item.getType().name());
    }
}
