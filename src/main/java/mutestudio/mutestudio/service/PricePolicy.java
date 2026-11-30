package mutestudio.mutestudio.service;

import mutestudio.mutestudio.config.PluginConfig;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.text.ItemNames;
import mutestudio.mutestudio.util.Format;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Supplier;

public final class PricePolicy {

    public static final String TOO_CHEAP = "sell_too_cheap";
    public static final String TOO_EXPENSIVE = "sell_too_expensive";

    private final Supplier<PluginConfig> config;
    private final ItemTagService tags;
    private final LotService lots;
    private final ItemNames names;

    public PricePolicy(Supplier<PluginConfig> config, ItemTagService tags, LotService lots, ItemNames names) {
        this.config = config;
        this.tags = tags;
        this.lots = lots;
        this.names = names;
    }

    public Map<String, Object> itemPlaceholders(ItemStack item, double price) {
        Map<String, Object> out = new HashMap<>();
        out.put("item_type", names.displayName(item));
        out.put("count", item.getAmount());
        out.put("count_suffix", item.getAmount() > 1 ? " x" + item.getAmount() : "");
        out.put("price", Format.price(price));
        return out;
    }

    public boolean forbidden(Set<String> itemTags) {
        for (String expression : config.get().blacklist()) {
            if (tags.matches(expression, itemTags)) return true;
        }
        return false;
    }

    public PriceProblem check(ItemStack item, Set<String> itemTags, double price) {
        PluginConfig.Prices prices = config.get().prices();
        int amount = Math.max(1, item.getAmount());
        Double maxByTag = byTag(prices.maxByTag(), itemTags);
        Double minByTag = byTag(prices.minByTag(), itemTags);
        double maxUnit = maxByTag != null ? maxByTag : prices.max();
        double minUnit = minByTag != null ? minByTag : prices.min();
        if (maxUnit > 0 && price > maxUnit * amount) {
            Map<String, Object> placeholders = itemPlaceholders(item, price);
            placeholders.put("max", Format.price(maxUnit * amount));
            return new PriceProblem(maxByTag != null ? "maximum_price" : "maximum_price_default", placeholders);
        }
        if (price < minUnit * amount) {
            Map<String, Object> placeholders = itemPlaceholders(item, price);
            placeholders.put("min", Format.price(minUnit * amount));
            return new PriceProblem(minByTag != null ? "minimum_price" : "minimum_price_default", placeholders);
        }
        return null;
    }

    private Double byTag(Map<String, Double> limits, Set<String> itemTags) {
        for (Map.Entry<String, Double> entry : limits.entrySet()) {
            if (tags.matches(entry.getKey(), itemTags)) return entry.getValue();
        }
        return null;
    }

    public String marketWarning(ItemStack item, double price) {
        PluginConfig.Market market = config.get().market();
        if (!market.enabled()) return null;
        String material = item.getType().name().toLowerCase(java.util.Locale.ROOT);
        OptionalDouble median = lots.marketPrice(material, null);
        if (median.isEmpty() || median.getAsDouble() <= 0) return null;
        double unit = price / Math.max(1, item.getAmount());
        if (unit < median.getAsDouble() * market.tooCheapFor(material)) return TOO_CHEAP;
        if (unit > median.getAsDouble() * market.tooExpensiveFor(material)) return TOO_EXPENSIVE;
        return null;
    }

    public boolean suspicious(AuctionLot lot) {
        PluginConfig.Market market = config.get().market();
        if (!market.enabled()) return false;
        String material = lot.materialKey();
        double unit = lot.unitPrice();
        double threshold = market.suspiciousPriceFor(material);
        if (threshold > 0 && unit >= threshold) return true;
        OptionalDouble median = lots.marketPrice(material, lot);
        return median.isPresent() && median.getAsDouble() > 0 && unit > median.getAsDouble() * market.suspiciousFor(material);
    }
}
