package mutestudio.mutestudio.config;

import mutestudio.mutestudio.auction.TagManager;
import mutestudio.mutestudio.util.TextFormatter;
import mutestudio.mutestudio.util.YamlUtil;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PluginConfig {

    public record PermValue(int value, String perm) {
    }

    public boolean enabled;
    public List<String> sorting = new ArrayList<>();
    public boolean pricesEnabled;
    public double maxPrice;
    public double minPrice;
    public Map<String, Double> maxByTag = new LinkedHashMap<>();
    public Map<String, Double> minByTag = new LinkedHashMap<>();
    public boolean marketEnabled;
    public int minSamples;
    public double tooCheap;
    public double tooExpensive;
    public double suspicious;
    public long confirmMs;
    public Map<String, Map<String, Object>> marketByItem = new LinkedHashMap<>();
    public boolean joinDelayEnabled;
    public long joinDelay;
    public String ahMenu;
    public List<String> disabledCommands = new ArrayList<>();
    public Map<String, String> renamer = new HashMap<>();
    public String searchMaxPricePerm;
    public long resellCooldown;
    public long sellingDuration;
    public long dsellProtection;
    public long vaultExpire;
    public int defaultSlots;
    public List<PermValue> selectMax = new ArrayList<>();
    public List<PermValue> addSlots = new ArrayList<>();
    public Map<String, Map<String, Object>> visual = new HashMap<>();
    public String spaceFont;
    public int spaceZero;
    public boolean rpEnabled;
    public String rpFile;
    public String rpUrl;
    public String rpHost;
    public String rpBind;
    public int rpPort;
    public boolean rpRequired;
    public boolean rpSendOnJoin;
    public String rpPrompt;
    public int rpDelay;
    public List<String> illegal = new ArrayList<>();
    public String rentMenu;
    public String confirmMenu;
    public String suspiciousMenu;
    public String containerMenu;
    public String bundleMenu;
    public String sellGuiMenu;
    public String vaultMenu;

    public void load(File file) {
        Map<String, Object> c = YamlUtil.load(file);
        enabled = YamlUtil.bool(c, "enabled", true);
        sorting = new ArrayList<>(YamlUtil.strings(c, "sorting"));
        if (sorting.isEmpty()) sorting = new ArrayList<>(List.of("newest", "cheaper", "oldest", "expensive"));

        Map<String, Object> prices = YamlUtil.map(c, "prices");
        pricesEnabled = YamlUtil.bool(prices, "enabled", true);
        maxPrice = price(prices.get("max"), 10_000_000);
        minPrice = price(prices.get("min"), 1);
        maxByTag = priceMap(YamlUtil.map(prices, "by_tag"));
        minByTag = priceMap(YamlUtil.map(prices, "min_by_tag"));

        Map<String, Object> market = YamlUtil.map(c, "market");
        marketEnabled = YamlUtil.bool(market, "enabled", true);
        minSamples = YamlUtil.integer(market, "min_samples", 5);
        tooCheap = YamlUtil.dbl(market, "too_cheap_factor", 0.3);
        tooExpensive = YamlUtil.dbl(market, "too_expensive_factor", 4.0);
        suspicious = YamlUtil.dbl(market, "suspicious_factor", 3.0);
        confirmMs = YamlUtil.integer(market, "confirm_seconds", 30) * 1000L;
        marketByItem.clear();
        for (Map.Entry<String, Object> e : YamlUtil.map(market, "by_item").entrySet()) {
            if (e.getValue() instanceof Map) marketByItem.put(e.getKey().toLowerCase(Locale.ROOT), YamlUtil.cast(e.getValue()));
        }

        Map<String, Object> delay = YamlUtil.map(c, "post_join_use_delay");
        joinDelayEnabled = YamlUtil.bool(delay, "enable", true);
        joinDelay = TextFormatter.parseDuration(YamlUtil.str(delay, "delay", "10s"));

        Map<String, Object> cmd = YamlUtil.map(c, "commands");
        ahMenu = YamlUtil.str(cmd, "ah_menu", "muteauction:home");
        disabledCommands = new ArrayList<>();
        for (String s : YamlUtil.strings(cmd, "disabled_commands")) disabledCommands.add(s.toLowerCase(Locale.ROOT));
        renamer = new HashMap<>();
        for (Map.Entry<String, Object> e : YamlUtil.map(cmd, "commands_renamer").entrySet()) {
            renamer.put(e.getKey().toLowerCase(Locale.ROOT), String.valueOf(e.getValue()).toLowerCase(Locale.ROOT));
        }

        searchMaxPricePerm = YamlUtil.str(c, "ah_search_max_price_perm", "muteauction.search.price");
        resellCooldown = TextFormatter.parseDuration(YamlUtil.str(c, "resell_cooldown", "1m"));
        sellingDuration = TextFormatter.parseDuration(YamlUtil.str(c, "selling_duration", "1d"));
        dsellProtection = TextFormatter.parseDuration(YamlUtil.str(c, "dsell_protection", "10s"));
        vaultExpire = TextFormatter.parseDuration(YamlUtil.str(c, "vault_expire", "0"));

        Map<String, Object> slots = YamlUtil.map(c, "slots");
        defaultSlots = YamlUtil.integer(slots, "default", 3);
        selectMax = permValues(YamlUtil.strings(slots, "select_max"));
        addSlots = permValues(YamlUtil.strings(slots, "add_slots"));

        visual.clear();
        for (Map.Entry<String, Object> e : YamlUtil.map(c, "visual").entrySet()) {
            if (e.getValue() instanceof Map) visual.put(e.getKey(), YamlUtil.cast(e.getValue()));
        }
        Map<String, Object> rp = YamlUtil.map(c, "resourcepack");
        spaceFont = YamlUtil.str(rp, "space_font", "minecraft:auction_space");
        try {
            spaceZero = Integer.parseInt(YamlUtil.str(rp, "space_zero", "D0000").replace("0x", ""), 16);
        } catch (NumberFormatException e) {
            spaceZero = 0xD0000;
        }
        rpEnabled = YamlUtil.bool(rp, "enabled", true);
        rpFile = YamlUtil.str(rp, "file", "resourcepack.zip");
        rpUrl = YamlUtil.str(rp, "url", "");
        rpHost = YamlUtil.str(rp, "host", "");
        rpBind = YamlUtil.str(rp, "bind", "0.0.0.0");
        rpPort = YamlUtil.integer(rp, "port", 8164);
        rpRequired = YamlUtil.bool(rp, "required", false);
        rpSendOnJoin = YamlUtil.bool(rp, "send_on_join", true);
        rpPrompt = YamlUtil.str(rp, "prompt", "");
        rpDelay = YamlUtil.integer(rp, "send_delay_ticks", 20);
        illegal = new ArrayList<>(YamlUtil.strings(c, "illegal_items"));

        Map<String, Object> menus = YamlUtil.map(c, "menus");
        rentMenu = YamlUtil.str(menus, "rent", "muteauction:rent");
        confirmMenu = YamlUtil.str(menus, "confirm", "muteauction:confirm");
        suspiciousMenu = YamlUtil.str(menus, "suspicious_price", "muteauction:suspicious_price");
        containerMenu = YamlUtil.str(menus, "container_view", "muteauction:container_view");
        bundleMenu = YamlUtil.str(menus, "bundle_view", "muteauction:bundle_view");
        sellGuiMenu = YamlUtil.str(menus, "sell_gui", "muteauction:sell_gui");
        vaultMenu = YamlUtil.str(menus, "vault", "muteauction:vault");
    }

    private static double price(Object o, double def) {
        if (o == null) return def;
        if (o instanceof Number n) return n.doubleValue();
        double v = TextFormatter.parsePrice(String.valueOf(o));
        return Double.isNaN(v) ? def : v;
    }

    private static Map<String, Double> priceMap(Map<String, Object> m) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : m.entrySet()) out.put(e.getKey(), price(e.getValue(), 0));
        return out;
    }

    private static List<PermValue> permValues(List<String> list) {
        List<PermValue> out = new ArrayList<>();
        for (String s : list) {
            String[] parts = s.trim().split("\\s+", 2);
            if (parts.length < 2) continue;
            try {
                out.add(new PermValue(Integer.parseInt(parts[0]), parts[1]));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public double marketValue(String materialKey, String key, double def) {
        for (Map.Entry<String, Map<String, Object>> e : marketByItem.entrySet()) {
            if (TagManager.glob(e.getKey(), materialKey) && e.getValue().containsKey(key)) {
                return price(e.getValue().get(key), def);
            }
        }
        return def;
    }
}
