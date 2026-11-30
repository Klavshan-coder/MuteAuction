package mutestudio.mutestudio.config;

import mutestudio.mutestudio.menu.template.MenuItem;
import mutestudio.mutestudio.menu.template.MenuParser;
import mutestudio.mutestudio.model.SortOrder;
import mutestudio.mutestudio.util.Format;
import mutestudio.mutestudio.util.Glob;
import mutestudio.mutestudio.util.YamlUtil;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record PluginConfig(boolean enabled, Timings timings, List<SortOrder> sorting, List<String> blacklist,
                           Slots slots, Prices prices, Market market, ResourcePack resourcePack,
                           CacheSettings cache, Map<String, Visual> visuals) {

    public static final int VERSION = 1;

    public record Timings(long joinDelay, long lotDuration, long protection, long resellCooldown,
                          long storageExpire, long sessionTimeout) {
    }

    public record PermissionAmount(int amount, String permission) {
    }

    public record Slots(int base, List<PermissionAmount> limits, List<PermissionAmount> bonus) {
    }

    public record Prices(double min, double max, Map<String, Double> minByTag, Map<String, Double> maxByTag) {
    }

    public record MarketItem(double suspiciousPrice, double tooCheap, double tooExpensive, double suspicious) {
    }

    public record MarketRule(Glob material, MarketItem item) {
    }

    public record Market(boolean enabled, int minSamples, double tooCheap, double tooExpensive, double suspicious,
                         long confirmTime, List<MarketRule> rules) {

        public MarketItem item(String material) {
            for (MarketRule rule : rules) {
                if (rule.material().matches(material)) return rule.item();
            }
            return null;
        }

        public double tooCheapFor(String material) {
            MarketItem item = item(material);
            return item != null && item.tooCheap() > 0 ? item.tooCheap() : tooCheap;
        }

        public double tooExpensiveFor(String material) {
            MarketItem item = item(material);
            return item != null && item.tooExpensive() > 0 ? item.tooExpensive() : tooExpensive;
        }

        public double suspiciousFor(String material) {
            MarketItem item = item(material);
            return item != null && item.suspicious() > 0 ? item.suspicious() : suspicious;
        }

        public double suspiciousPriceFor(String material) {
            MarketItem item = item(material);
            return item == null ? -1 : item.suspiciousPrice();
        }
    }

    public record ResourcePack(boolean enabled, String file, String url, String host, String bind, int port,
                               boolean required, boolean sendOnJoin, int delayTicks, String prompt) {
    }

    public record Visual(MenuItem item, int durationTicks) {
    }

    public record CacheSettings(long ttl, int maxSize, int maxPlayers) {
    }

    public static PluginConfig load(FileConfiguration c) {
        Timings timings = new Timings(
                duration(c, "join-delay", "10s"),
                positive(duration(c, "lot-duration", "1d"), "lot-duration"),
                duration(c, "protection-time", "10s"),
                duration(c, "resell-cooldown", "1m"),
                duration(c, "vault-expire", "0"),
                positive(duration(c, "session-timeout", "10m"), "session-timeout"));

        List<SortOrder> sorting = new ArrayList<>();
        for (String id : c.getStringList("sorting")) {
            SortOrder order = SortOrder.parse(id);
            if (order == null) throw new ConfigException("Неизвестная сортировка в sorting: " + id);
            sorting.add(order);
        }
        if (sorting.isEmpty()) sorting = List.of(SortOrder.values());

        Slots slots = new Slots(Math.max(0, c.getInt("slots.default", 3)),
                permissionAmounts(c.getStringList("slots.limits"), "slots.limits"),
                permissionAmounts(c.getStringList("slots.bonus"), "slots.bonus"));

        Prices prices = new Prices(number(c.get("prices.min"), 1, "prices.min"), number(c.get("prices.max"), 10_000_000, "prices.max"),
                priceMap(c.getConfigurationSection("prices.min-by-tag")), priceMap(c.getConfigurationSection("prices.max-by-tag")));
        if (prices.min() > prices.max()) throw new ConfigException("prices.min больше prices.max");

        List<MarketRule> marketRules = new ArrayList<>();
        ConfigurationSection items = c.getConfigurationSection("market.items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection item = items.getConfigurationSection(key);
                if (item == null) continue;
                marketRules.add(new MarketRule(Glob.compile(key), new MarketItem(
                        number(item.get("suspicious-price"), -1, key), item.getDouble("too-cheap", -1),
                        item.getDouble("too-expensive", -1), item.getDouble("suspicious", -1))));
            }
        }
        Market market = new Market(c.getBoolean("market.enabled", true), Math.max(1, c.getInt("market.min-samples", 5)),
                factor(c.getDouble("market.too-cheap", 0.3), "market.too-cheap"),
                factor(c.getDouble("market.too-expensive", 4.0), "market.too-expensive"),
                factor(c.getDouble("market.suspicious", 3.0), "market.suspicious"),
                duration(c, "market.confirm-time", "30s"), List.copyOf(marketRules));

        int port = c.getInt("resource-pack.port", 8164);
        if (port < 1 || port > 65535) throw new ConfigException("resource-pack.port вне диапазона 1-65535");
        ResourcePack pack = new ResourcePack(c.getBoolean("resource-pack.enabled", true),
                c.getString("resource-pack.file", "resourcepack.zip"), c.getString("resource-pack.url", ""),
                c.getString("resource-pack.host", ""), c.getString("resource-pack.bind", "0.0.0.0"), port,
                c.getBoolean("resource-pack.required", false), c.getBoolean("resource-pack.send-on-join", true),
                Math.max(1, c.getInt("resource-pack.delay", 20)), c.getString("resource-pack.prompt", ""));

        CacheSettings cache = new CacheSettings(positive(duration(c, "cache.ttl", "5s"), "cache.ttl"),
                Math.max(16, c.getInt("cache.max-size", 512)), Math.max(16, c.getInt("cache.max-players", 1000)));

        Map<String, Visual> visuals = new LinkedHashMap<>();
        ConfigurationSection vs = c.getConfigurationSection("visuals");
        if (vs != null) {
            for (String key : vs.getKeys(false)) {
                ConfigurationSection v = vs.getConfigurationSection(key);
                if (v != null) visuals.put(key, new Visual(MenuParser.item(key, YamlUtil.toMap(v)), Math.max(1, v.getInt("duration", 25))));
            }
        }

        return new PluginConfig(c.getBoolean("enabled", true), timings, List.copyOf(sorting),
                List.copyOf(c.getStringList("blacklist")), slots, prices, market, pack, cache, Map.copyOf(visuals));
    }

    private static long duration(FileConfiguration c, String path, String def) {
        String raw = c.getString(path, def);
        long value = Format.parseDuration(raw);
        if (value < 0) throw new ConfigException("Неверное время в " + path + ": " + raw);
        return value;
    }

    private static long positive(long value, String path) {
        if (value <= 0) throw new ConfigException(path + " должно быть больше нуля");
        return value;
    }

    private static double factor(double value, String path) {
        if (value <= 0) throw new ConfigException(path + " должно быть больше нуля");
        return value;
    }

    private static double number(Object raw, double def, String path) {
        if (raw == null) return def;
        if (raw instanceof Number n) return n.doubleValue();
        double value = Format.parsePrice(String.valueOf(raw));
        if (Double.isNaN(value)) throw new ConfigException("Неверное число в " + path + ": " + raw);
        return value;
    }

    private static Map<String, Double> priceMap(ConfigurationSection section) {
        Map<String, Double> out = new LinkedHashMap<>();
        if (section == null) return out;
        for (String key : section.getKeys(false)) out.put(key, number(section.get(key), 0, key));
        return Map.copyOf(out);
    }

    private static List<PermissionAmount> permissionAmounts(List<String> lines, String path) {
        List<PermissionAmount> out = new ArrayList<>();
        for (String line : lines) {
            String[] parts = line.trim().split("\\s+", 2);
            try {
                if (parts.length < 2) throw new NumberFormatException();
                out.add(new PermissionAmount(Integer.parseInt(parts[0]), parts[1]));
            } catch (NumberFormatException e) {
                throw new ConfigException("Неверная строка в " + path + ": '" + line + "', нужен формат 'число право'");
            }
        }
        return List.copyOf(out);
    }
}
