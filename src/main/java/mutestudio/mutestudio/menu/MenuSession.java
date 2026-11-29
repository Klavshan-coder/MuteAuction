package mutestudio.mutestudio.menu;

import mutestudio.mutestudio.resourcepack.FontMetrics;
import mutestudio.mutestudio.MuteAuction;
import mutestudio.mutestudio.data.AuctionLot;
import mutestudio.mutestudio.util.ConditionParser;
import mutestudio.mutestudio.util.MathParser;
import mutestudio.mutestudio.util.TextFormatter;
import mutestudio.mutestudio.util.YamlUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MenuSession {

    private record Visual(ItemStack item, long until) {
    }

    public final MuteAuction pl;
    public final Player player;
    public final MenuTemplate def;
    public MenuSession parent;
    public final Map<String, Object> args = new LinkedHashMap<>();

    public MenuHolder holder;
    public Inventory inv;
    private String currentTitle;
    private final Map<Integer, String> placed = new HashMap<>();
    private final Map<Integer, String> animPlaced = new HashMap<>();
    private final Map<Integer, AuctionLot> lotSlots = new HashMap<>();
    private final Map<Integer, Visual> visuals = new HashMap<>();
    private final Set<Integer> blocked = new HashSet<>();
    private List<AuctionLot> list = Collections.emptyList();
    private Map<String, Object> vars = new HashMap<>();

    public int page;
    public String category = "any";
    public int sort;
    public String searchText;
    public String searchTitle;
    public List<String> searchExprs;
    public UUID seller;
    public String sellerName;
    public double maxPrice = -1;
    public double maxUnit = -1;
    public AuctionLot lot;
    public double price;
    public boolean sold;

    private BukkitTask task;
    private long tick;
    public int lastClick = -1;
    public boolean switching;

    public MenuSession(MuteAuction pl, Player player, MenuTemplate def, Map<String, Object> open, MenuSession parent) {
        this.pl = pl;
        this.player = player;
        this.def = def;
        this.parent = parent;
        args.putAll(YamlUtil.cast(YamlUtil.copy(def.args)));
        applyArgs(open);
    }

    @SuppressWarnings("unchecked")
    public void applyArgs(Map<String, Object> a) {
        if (a == null || a.isEmpty()) return;
        for (Map.Entry<String, Object> e : a.entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            switch (k) {
                case "__lot" -> {
                    if (v instanceof AuctionLot l) lot = l;
                }
                case "__price" -> {
                    if (v instanceof Number n) price = n.doubleValue();
                }
                case "__seller" -> {
                    if (!(v instanceof UUID id)) continue;
                    seller = id;
                    searchExprs = null;
                    searchText = null;
                    category = "any";
                    page = 0;
                }
                case "__seller_name" -> sellerName = String.valueOf(v);
                case "__search" -> {
                    searchText = String.valueOf(v);
                    searchTitle = null;
                    seller = null;
                    category = "any";
                    page = 0;
                }
                case "__search_title" -> searchTitle = v == null ? null : String.valueOf(v);
                case "__search_exprs" -> {
                    if (v instanceof List<?> list) searchExprs = (List<String>) list;
                }
                case "__max_price" -> {
                    if (v instanceof Number n) maxPrice = n.doubleValue();
                }
                case "__max_unit" -> {
                    if (v instanceof Number n) maxUnit = n.doubleValue();
                }
                case "category" -> {
                    category = pl.category(String.valueOf(v));
                    seller = null;
                    searchExprs = null;
                    searchText = null;
                    maxPrice = -1;
                    maxUnit = -1;
                    page = 0;
                    args.put(k, v);
                }
                default -> args.put(k, v);
            }
        }
    }

    public String kind() {
        return def.kind();
    }

    public boolean isHome() {
        return kind().equals("home");
    }

    public boolean isVault() {
        return kind().equals("vault");
    }

    public boolean isSellGui() {
        return kind().equals("sell_gui");
    }

    public boolean isConfirm() {
        return kind().equals("confirm");
    }

    public boolean isContainer() {
        return kind().equals("container_view");
    }

    public List<Integer> area() {
        if (!def.area.isEmpty()) return def.area;
        if (isSellGui()) {
            List<Integer> out = new ArrayList<>();
            for (int i = 0; i < Math.min(36, def.size - 9); i++) out.add(i);
            return out;
        }
        return Collections.emptyList();
    }

    public boolean isItemSlot(int slot) {
        return isSellGui() && area().contains(slot) && !blocked.contains(slot);
    }

    private void refreshList() {
        if (isHome()) list = pl.auction().query(this);
        else if (isVault()) {
            boolean withActive = !"vault".equalsIgnoreCase(YamlUtil.str(def.raw, "vault_type", "vault_and_active"));
            list = pl.lots().personal(player.getUniqueId(), withActive);
            list.sort(Comparator.comparingLong((AuctionLot l) -> l.created).reversed());
        } else list = Collections.emptyList();
    }

    private int perPage() {
        return Math.max(1, area().size());
    }

    private int maxPage() {
        return Math.max(1, (list.size() + perPage() - 1) / perPage());
    }

    private Map<String, Object> computeVars() {
        Map<String, Object> m = new HashMap<>(args);
        int max = maxPage();
        if (page >= max) page = max - 1;
        if (page < 0) page = 0;
        m.put("current_page", page + 1);
        m.put("max_page", max);
        m.put("has_next_page", page + 1 < max ? "true" : "false");
        m.put("player_name", player.getName());
        m.put("category", category);
        m.put("sorting", pl.settings().sorting.isEmpty() ? "" : pl.settings().sorting.get(sort % pl.settings().sorting.size()));
        boolean filtered = searchText != null || seller != null;
        m.put("searching", searchText != null ? "true" : "false");
        String plainLine = "";
        if (isHome()) {
            String title;
            String input = "";
            if (searchText != null) {
                title = pl.lang().get("categories.search.title");
                String line = YamlUtil.str(def.raw, "search_line", "{input}");
                String shown = searchTitle != null ? searchTitle : searchText;
                input = pl.text().args(line, Map.of("input", fit(line, TextFormatter.safe(shown))));
            } else if (seller != null) {
                title = "";
                String line = YamlUtil.str(def.raw, "player_lots_line", "{input}");
                input = pl.text().args(line, Map.of("input", fit(line, sellerName == null ? "?" : sellerName)));
            } else {
                title = pl.lang().get("categories." + category + ".title");
            }
            plainLine = input;
            m.put("current_category_title", title);
            m.put("search_input", input);
            m.put("category_glyph", pl.categoryGlyph(filtered ? "search" : category));
            m.put("title_caption", YamlUtil.str(def.raw, filtered ? "search_caption" : "caption", ""));
        }
        if (def.raw.containsKey("title_center")) {
            m.put("page_offset", pageOffset(page + 1, max, filtered, plainLine));
            if (pl.resourcePack().metrics().loaded()) layoutTitle(m, filtered, page + 1, max);
        }
        if (lot != null) {
            m.putAll(lotVars(lot));
            Map<String, Object> glyphs = YamlUtil.map(def.raw, "container_glyphs");
            Object g = glyphs.get(lot.materialKey());
            if (g == null) g = glyphs.get("default");
            m.put("container_glyph", g == null ? "" : String.valueOf(g));
        }
        if (isSellGui()) {
            m.put("price", TextFormatter.price(price));
            String glyphs = YamlUtil.str(def.raw, "size_glyphs", "");
            if (!glyphs.isEmpty()) {
                int rows = Math.max(1, (area().size() + 8) / 9);
                m.put("size_glyph", String.valueOf(glyphs.charAt(Math.min(glyphs.length(), rows) - 1)));
            } else m.put("size_glyph", "");
        }
        return m;
    }

    private int charWidth(String ch) {
        Map<String, Object> widths = YamlUtil.map(def.raw, "char_widths");
        for (Map.Entry<String, Object> e : widths.entrySet()) {
            if (e.getKey().contains(ch)) return YamlUtil.integer(widths, e.getKey(), 6);
        }
        return YamlUtil.integer(def.raw, "char_width_default", 6);
    }

    private int textWidth(String s) {
        int w = 0;
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            w += charWidth(ch);
            i += Character.charCount(cp);
        }
        return w;
    }

    private static String stripTags(String s) {
        return s.replaceAll("<[^<>]*>", "").replaceAll("%[^%\\s]+%", "");
    }

    private void layoutTitle(Map<String, Object> m, boolean filtered, int current, int max) {
        FontMetrics fm = pl.resourcePack().metrics();
        int center = YamlUtil.integer(def.raw, "title_center", 88);
        String title = def.title;
        if (isHome() && filtered) {
            int idx = title.indexOf("{search_input}");
            Object lineObj = m.get("search_input");
            if (idx >= 0 && lineObj != null && !String.valueOf(lineObj).isEmpty()) {
                String line = String.valueOf(lineObj);
                double cursor = measure(title.substring(0, idx), m);
                double w = fm.width(TextFormatter.legacyToMini(pl.text().apply(line, player, m)));
                m.put("search_input", space((int) Math.round(center - (w - 1) / 2.0 - cursor)) + line);
            }
        }
        int idx = title.indexOf("{page_offset}");
        if (idx >= 0) {
            m.put("page_offset", "");
            double cursor = measure(title.substring(0, idx), m);
            String pageFont = YamlUtil.str(def.raw, "page_font", "minecraft:title_6");
            double w = fm.width("<font:" + pageFont + ">" + current + "/" + max);
            m.put("page_offset", space((int) Math.round(center - (w - 1) / 2.0 - cursor)));
        }
    }

    private double measure(String template, Map<String, Object> m) {
        return 8 + pl.resourcePack().metrics().width(TextFormatter.legacyToMini(pl.text().apply(template, player, m)));
    }

    private String space(int px) {
        int offset = Math.max(-1024, Math.min(1024, px));
        if (offset == 0) return "";
        return "<font:" + pl.settings().spaceFont + ">" + new String(Character.toChars(pl.settings().spaceZero + offset)) + "</font>";
    }

    private String fit(String line, String input) {
        int max = YamlUtil.integer(def.raw, "search_max_width", 0);
        if (max <= 0) return input;
        FontMetrics fm = pl.resourcePack().metrics();
        if (fm.loaded()) {
            int end = 0;
            int i = 0;
            while (i < input.length()) {
                int cp = input.codePointAt(i);
                int next = i + Character.charCount(cp);
                String candidate = TextFormatter.legacyToMini(line.replace("{input}", input.substring(0, next)));
                if (fm.width(candidate) - 1 > max) break;
                end = next;
                i = next;
            }
            return input.substring(0, end);
        }
        String prefix = stripTags(line.replace("{input}", ""));
        int budget = max - textWidth(prefix);
        StringBuilder sb = new StringBuilder();
        int used = 0;
        int i = 0;
        while (i < input.length()) {
            int cp = input.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            int w = charWidth(ch);
            if (used + w > budget) break;
            sb.append(ch);
            used += w;
            i += Character.charCount(cp);
        }
        return sb.toString();
    }

    private String pageOffset(int current, int max, boolean filtered, String searchLine) {
        int center = YamlUtil.integer(def.raw, "title_center", 88);
        int cursor;
        if (filtered && def.raw.containsKey("cursor_after_search_caption")) {
            cursor = YamlUtil.integer(def.raw, "cursor_after_search_caption", 186) + textWidth(stripTags(searchLine));
        } else {
            cursor = YamlUtil.integer(def.raw, "cursor_after_caption", 179);
        }
        int digits = String.valueOf(current).length() + String.valueOf(max).length();
        int width = digits * YamlUtil.integer(def.raw, "page_digit_width", 5) + YamlUtil.integer(def.raw, "page_slash_width", 6);
        int offset = (int) Math.round(center - width / 2.0 - cursor);
        offset = Math.max(-1024, Math.min(1024, offset));
        String ch = new String(Character.toChars(pl.settings().spaceZero + offset));
        return "<font:" + pl.settings().spaceFont + ">" + ch + "</font>";
    }

    public Map<String, Object> lotVars(AuctionLot l) {
        Map<String, Object> m = new HashMap<>();
        m.put("price", TextFormatter.price(l.price));
        m.put("unit_price", TextFormatter.price(l.unitPrice()));
        m.put("seller_name", l.sellerName == null ? "?" : l.sellerName);
        m.put("expires", l.active() ? pl.text().duration(l.expires - System.currentTimeMillis()) : "-");
        m.put("lot_status", pl.lang().get(l.active() ? "lot.status.lot" : "lot.status.vault"));
        m.put("item_name_no_colors", TextFormatter.itemPlainName(l.item));
        m.put("item_type", TextFormatter.itemName(l.item));
        m.put("count", l.item.getAmount());
        m.put("count_suffix", l.item.getAmount() > 1 ? " x" + l.item.getAmount() : "");
        return m;
    }

    public void open() {
        refreshList();
        vars = computeVars();
        if (isSellGui() && holder != null) {
            pl.menus().rawOpen(player, inv, this);
            startTask();
            return;
        }
        String title = pl.text().apply(def.title, player, vars);
        holder = new MenuHolder(this);
        inv = Bukkit.createInventory(holder, def.size, TextFormatter.comp(title));
        holder.inventory = inv;
        currentTitle = title;
        animPlaced.clear();
        visuals.clear();
        tick = 0;
        if (isSellGui()) setupSellGui();
        render();
        pl.menus().rawOpen(player, inv, this);
        startTask();
        Object onOpen = def.events.get("on_open");
        if (onOpen != null) {
            run(onOpen, new HashMap<>(vars), -1, lot);
            vars = computeVars();
            render();
        }
    }

    private void setupSellGui() {
        blocked.clear();
        int free = pl.auction().freeSlots(player);
        List<Integer> area = area();
        for (int i = 0; i < area.size(); i++) if (i >= free) blocked.add(area.get(i));
    }

    public void refresh() {
        if (inv == null || pl.menus().current(player) != this) return;
        refreshList();
        vars = computeVars();
        String title = pl.text().apply(def.title, player, vars);
        if (!isSellGui() && !title.equals(currentTitle)) {
            Inventory old = inv;
            holder = new MenuHolder(this);
            inv = Bukkit.createInventory(holder, def.size, TextFormatter.comp(title));
            holder.inventory = inv;
            currentTitle = title;
            render();
            if (old != null) {
                switching = true;
                pl.menus().rawOpen(player, inv, this);
                switching = false;
            }
            return;
        }
        render();
    }

    private void render() {
        if (isSellGui()) {
            for (int s = 0; s < inv.getSize(); s++) if (!area().contains(s)) inv.setItem(s, null);
        } else {
            inv.clear();
        }
        placed.clear();
        lotSlots.clear();
        if (isHome() || isVault()) fillLots();
        else if (isConfirm()) fillConfirm();
        else if (isContainer()) fillContainer();
        else if (isSellGui()) fillSellGui();
        for (Map.Entry<String, Map<String, Object>> e : def.items.entrySet()) {
            Object slot = e.getValue().get("slot");
            if (slot == null) continue;
            Map<String, Object> r = resolve(e.getValue());
            if (r == null) continue;
            ItemStack is = build(e.getKey(), r);
            for (int s : YamlUtil.slots(r.get("slot"))) {
                if (s < 0 || s >= inv.getSize()) continue;
                inv.setItem(s, is);
                placed.put(s, e.getKey());
                lotSlots.remove(s);
            }
        }
        for (Map.Entry<Integer, String> e : animPlaced.entrySet()) setSlot(e.getKey(), e.getValue());
        for (Map.Entry<Integer, Visual> e : visuals.entrySet()) inv.setItem(e.getKey(), e.getValue().item);
    }

    private void fillLots() {
        List<Integer> area = area();
        int per = perPage();
        int from = page * per;
        String forced = isVault() ? "vault_lot" : null;
        for (int i = 0; i < per && from + i < list.size(); i++) {
            int slot = area.get(i);
            if (slot < 0 || slot >= inv.getSize()) continue;
            AuctionLot l = list.get(from + i);
            String sec = forced != null ? forced : lotSection(l);
            inv.setItem(slot, lotItem(l, def.section(sec)));
            lotSlots.put(slot, l);
        }
    }

    public String lotSection(AuctionLot l) {
        if (isVault()) return "vault_lot";
        if (l.seller.equals(player.getUniqueId()) && def.section("owned") != null) return "owned";
        if (l.tags != null && l.tags.contains("container") && def.section("container") != null) return "container";
        if (l.item.getAmount() > 1 && def.section("many") != null) return "many";
        return "one";
    }

    private void fillConfirm() {
        Map<String, Object> show = def.section("show_item");
        if (show == null || lot == null) return;
        for (int s : YamlUtil.slots(show.get("slot"))) {
            if (s < 0 || s >= inv.getSize()) continue;
            inv.setItem(s, lotItem(lot, show));
            placed.put(s, "show_item");
        }
    }

    private void fillContainer() {
        if (lot == null) return;
        List<ItemStack> contents = contents(lot.item);
        int limit = Math.max(0, inv.getSize() - 9);
        for (int i = 0; i < contents.size() && i < limit; i++) {
            ItemStack c = contents.get(i);
            if (c != null && !c.getType().isAir()) inv.setItem(i, c.clone());
        }
    }

    public static List<ItemStack> contents(ItemStack item) {
        List<ItemStack> out = new ArrayList<>();
        try {
            ItemMeta meta = item.getItemMeta();
            if (meta instanceof BlockStateMeta bsm && bsm.hasBlockState()) {
                BlockState st = bsm.getBlockState();
                if (st instanceof ShulkerBox box) Collections.addAll(out, box.getInventory().getContents());
            } else if (meta instanceof BundleMeta bm) {
                out.addAll(bm.getItems());
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private void fillSellGui() {
        List<Integer> area = area();
        Map<String, Object> filler = def.section("filler");
        if (filler != null) {
            Map<String, Object> r = resolve(filler);
            if (r != null) {
                ItemStack is = build("filler", r);
                for (int s = 0; s < inv.getSize(); s++) {
                    if (area.contains(s)) continue;
                    inv.setItem(s, is);
                    placed.put(s, "filler");
                }
            }
        }
        for (String key : new String[]{"confirm", "cancel"}) {
            Map<String, Object> sec = def.section(key);
            if (sec == null) continue;
            Map<String, Object> r = resolve(sec);
            if (r == null) continue;
            ItemStack is = build(key, r);
            List<Integer> slots = YamlUtil.slots(r.get("slot"));
            if (slots.isEmpty()) slots = List.of(key.equals("confirm") ? inv.getSize() - 4 : inv.getSize() - 6);
            for (int s : slots) {
                if (s < 0 || s >= inv.getSize()) continue;
                inv.setItem(s, is);
                placed.put(s, key);
            }
        }
        Map<String, Object> b = def.section("blocked");
        if (b != null) {
            Map<String, Object> r = resolve(b);
            ItemStack is = r == null ? null : build("blocked", r);
            for (int s : blocked) {
                inv.setItem(s, is);
                placed.put(s, "blocked");
            }
        }
    }

    public List<ItemStack> takeSellItems() {
        List<ItemStack> out = new ArrayList<>();
        if (inv == null) return out;
        for (int s : area()) {
            if (blocked.contains(s)) continue;
            ItemStack it = inv.getItem(s);
            if (it != null && !it.getType().isAir()) out.add(it.clone());
            inv.setItem(s, null);
        }
        return out;
    }

    private Map<String, Object> itemCtx(Map<String, Object> item) {
        Map<String, Object> c = new HashMap<>(vars);
        c.putAll(args);
        Object a = item == null ? null : item.get("args");
        if (a instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) c.put(String.valueOf(e.getKey()), e.getValue());
        }
        return c;
    }

    private Map<String, Object> resolve(Map<String, Object> item) {
        if (item == null) return null;
        Map<String, Object> base = new LinkedHashMap<>(item);
        Object one = base.remove("oneOf");
        if (one instanceof List<?> options) {
            for (Object o : options) {
                if (!(o instanceof Map)) continue;
                Map<String, Object> opt = YamlUtil.cast(o);
                Map<String, Object> merged = new LinkedHashMap<>(base);
                for (Map.Entry<String, Object> e : opt.entrySet()) {
                    if (e.getKey().equals("args") && merged.get("args") instanceof Map && e.getValue() instanceof Map) {
                        Map<String, Object> a = new LinkedHashMap<>(YamlUtil.cast(merged.get("args")));
                        a.putAll(YamlUtil.cast(e.getValue()));
                        merged.put("args", a);
                    } else merged.put(e.getKey(), e.getValue());
                }
                if (view(merged, itemCtx(merged))) return merged;
            }
        }
        return view(base, itemCtx(base)) ? base : null;
    }

    private boolean view(Map<String, Object> item, Map<String, Object> ctx) {
        Object v = item.get("on_view");
        if (v == null) return true;
        for (String c : YamlUtil.strings(v)) {
            if (!ConditionParser.test(pl.text().apply(c, player, ctx), player)) return false;
        }
        return true;
    }

    private ItemStack build(String key, Map<String, Object> m) {
        Map<String, Object> ctx = itemCtx(m);
        String matName = pl.text().apply(YamlUtil.str(m, "material", "stone"), player, ctx).trim();
        Material mat = Material.matchMaterial(matName);
        if (mat == null || mat.isAir()) mat = Material.matchMaterial("stone");
        int amount = 1;
        Object am = m.get("amount");
        if (am != null) {
            double d = MathParser.eval(pl.text().apply(String.valueOf(am), player, ctx));
            if (!Double.isNaN(d)) amount = (int) Math.max(1, Math.min(99, d));
        }
        ItemStack it = new ItemStack(mat, amount);
        decorate(it, m, ctx, null);
        if (isHome() && key.equals("categories")) appendCategoryLines(it);
        return it;
    }

    private ItemStack lotItem(AuctionLot l, Map<String, Object> sec) {
        ItemStack it = l.item.clone();
        if (sec == null) return it;
        Map<String, Object> ctx = itemCtx(sec);
        ctx.putAll(lotVars(l));
        ItemMeta meta = it.getItemMeta();
        List<Component> orig = new ArrayList<>();
        if (meta != null && meta.hasLore() && meta.lore() != null) orig.addAll(meta.lore());
        Map<String, Object> m = new LinkedHashMap<>(sec);
        m.remove("material");
        m.remove("name");
        m.remove("amount");
        decorate(it, m, ctx, orig);
        return it;
    }

    private void decorate(ItemStack it, Map<String, Object> m, Map<String, Object> ctx, List<Component> orig) {
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return;
        if (m.containsKey("name")) meta.displayName(TextFormatter.line(pl.text().apply(YamlUtil.str(m, "name", ""), player, ctx)));
        if (m.containsKey("lore")) meta.lore(lore(m.get("lore"), ctx, orig));
        if (YamlUtil.bool(m, "hide_tooltip", false)) {
            try {
                meta.setHideTooltip(true);
            } catch (Throwable ignored) {
            }
        }
        if (YamlUtil.bool(m, "all_flags", false)) {
            try {
                meta.addItemFlags(ItemFlag.values());
            } catch (Throwable ignored) {
            }
        }
        Object ench = m.get("enchanted");
        if (ench != null && ConditionParser.test(pl.text().apply(String.valueOf(ench), player, ctx), player)) {
            try {
                meta.setEnchantmentGlintOverride(true);
            } catch (Throwable ignored) {
            }
        }
        Object md = m.get("model_data");
        if (md != null) {
            Integer cmd = null;
            if (md instanceof Number n) cmd = n.intValue();
            else if (md instanceof Map<?, ?> mm) {
                Object f = mm.get("floats");
                if (f instanceof List<?> fl && !fl.isEmpty()) f = fl.get(0);
                if (f instanceof Number n) cmd = n.intValue();
                else if (f != null) {
                    try {
                        cmd = (int) Double.parseDouble(String.valueOf(f));
                    } catch (NumberFormatException ignored) {
                    }
                }
            } else {
                try {
                    cmd = (int) Double.parseDouble(pl.text().apply(String.valueOf(md), player, ctx));
                } catch (NumberFormatException ignored) {
                }
            }
            if (cmd != null) {
                try {
                    meta.setCustomModelData(cmd);
                } catch (Throwable ignored) {
                }
            }
        }
        it.setItemMeta(meta);
    }

    private List<Component> lore(Object def, Map<String, Object> ctx, List<Component> orig) {
        List<Component> out = new ArrayList<>();
        for (String line : YamlUtil.strings(def)) {
            if (line.trim().equals("{item_lore}")) {
                if (orig != null) out.addAll(orig);
                continue;
            }
            String s = pl.text().apply(line, player, ctx);
            out.addAll(TextFormatter.lines(s));
        }
        return out;
    }

    private void appendCategoryLines(ItemStack it) {
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return;
        List<Component> lore = new ArrayList<>();
        if (meta.hasLore() && meta.lore() != null) lore.addAll(meta.lore());
        Map<String, Object> cl = YamlUtil.map(def.raw, "category_line");
        Map<String, Object> sl = YamlUtil.map(def.raw, "sorting_line");
        if (!cl.isEmpty()) {
            lore.add(TextFormatter.line(""));
            for (String id : pl.categories().keySet()) {
                String t = YamlUtil.str(cl, id.equals(category) && searchText == null && seller == null ? "if_selected" : "else", "{id}");
                lore.add(TextFormatter.line(pl.text().apply(t, player, Map.of("id", id))));
            }
        }
        if (!sl.isEmpty()) {
            lore.add(TextFormatter.line(""));
            List<String> sorting = pl.settings().sorting;
            for (int i = 0; i < sorting.size(); i++) {
                String t = YamlUtil.str(sl, i == sort % sorting.size() ? "if_selected" : "else", "{id}");
                lore.add(TextFormatter.line(pl.text().apply(t, player, Map.of("id", sorting.get(i)))));
            }
        }
        meta.lore(lore);
        it.setItemMeta(meta);
    }

    private void setSlot(int slot, String key) {
        if (slot < 0 || slot >= inv.getSize()) return;
        Map<String, Object> sec = def.section(key);
        Map<String, Object> r = resolve(sec);
        if (r == null) {
            inv.setItem(slot, null);
            placed.remove(slot);
            return;
        }
        inv.setItem(slot, build(key, r));
        placed.put(slot, key);
        lotSlots.remove(slot);
    }

    public void updateSlot(int slot) {
        String key = placed.get(slot);
        if (key == null || inv == null) return;
        vars = computeVars();
        setSlot(slot, key);
    }

    public void showVisual(Map<String, Object> vdef) {
        int slot = lastClick;
        if (inv == null || slot < 0 || slot >= inv.getSize()) return;
        ItemStack is = build("visual", vdef);
        int ticks = Math.max(1, YamlUtil.integer(vdef, "tick_speed", 25));
        visuals.put(slot, new Visual(is, tick + ticks));
        inv.setItem(slot, is);
    }

    private void startTask() {
        stopTask();
        task = Bukkit.getScheduler().runTaskTimer(pl, this::onTick, 1L, 1L);
    }

    public void stopTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void onTick() {
        if (inv == null) return;
        long t = tick++;
        for (Map<String, Object> frame : def.animation) {
            if (YamlUtil.integer(frame, "tick", -1) != t) continue;
            Object ops = frame.get("opcodes");
            if (!(ops instanceof List<?> list)) continue;
            for (Object o : list) {
                if (!(o instanceof Map<?, ?> op)) continue;
                for (Map.Entry<?, ?> e : op.entrySet()) {
                    String k = String.valueOf(e.getKey());
                    String v = String.valueOf(e.getValue()).trim();
                    switch (k) {
                        case "set" -> {
                            String[] parts = v.split("\\s+", 2);
                            if (parts.length < 2) continue;
                            for (int s : YamlUtil.slots(parts[1])) {
                                animPlaced.put(s, parts[0]);
                                setSlot(s, parts[0]);
                            }
                        }
                        case "remove" -> {
                            for (int s : YamlUtil.slots(v)) {
                                animPlaced.remove(s);
                                placed.remove(s);
                                if (s >= 0 && s < inv.getSize()) inv.setItem(s, null);
                            }
                        }
                        case "sound" -> TextFormatter.sound(player, pl.text().apply(v, player, vars));
                        default -> {
                        }
                    }
                }
            }
        }
        if (t > 0) {
            for (Map.Entry<Integer, String> e : new ArrayList<>(placed.entrySet())) {
                Map<String, Object> sec = def.section(e.getValue());
                if (sec == null) continue;
                int speed = YamlUtil.integer(sec, "tick_speed", 0);
                if (speed > 0 && t % speed == 0 && sec.get("on_tick") != null) {
                    run(sec.get("on_tick"), itemCtx(sec), e.getKey(), lot);
                }
            }
        }
        if (!visuals.isEmpty()) {
            boolean expired = visuals.values().removeIf(v -> v.until <= t);
            if (expired) refresh();
        }
    }

    public void click(int slot, ClickType type) {
        if (inv == null || slot < 0 || slot >= inv.getSize()) return;
        lastClick = slot;
        if (visuals.containsKey(slot)) return;
        AuctionLot l = lotSlots.get(slot);
        if (l != null) {
            if (!pl.lots().exists(l) || (isHome() && !l.active())) {
                pl.messages().send(player, "outdated_lot");
                refresh();
                return;
            }
            Map<String, Object> sec = def.section(lotSection(l));
            if (sec == null) return;
            Map<String, Object> ctx = itemCtx(sec);
            ctx.putAll(lotVars(l));
            run(actions(sec, type), ctx, slot, l);
            return;
        }
        String key = placed.get(slot);
        if (key == null) return;
        Map<String, Object> r = resolve(def.section(key));
        if (r == null) return;
        Map<String, Object> ctx = itemCtx(r);
        if (lot != null) ctx.putAll(lotVars(lot));
        run(actions(r, type), ctx, slot, lot);
    }

    private static Object actions(Map<String, Object> sec, ClickType t) {
        String specific = switch (t) {
            case LEFT -> "on_left_click";
            case SHIFT_LEFT -> "on_shift_left_click";
            case RIGHT -> "on_right_click";
            case SHIFT_RIGHT -> "on_shift_right_click";
            case SWAP_OFFHAND -> "on_swap_offhand_click";
            case MIDDLE -> "on_middle_click";
            case DROP, CONTROL_DROP -> "on_drop_click";
            default -> null;
        };
        if (specific != null && sec.get(specific) != null) return sec.get(specific);
        return sec.get("on_click");
    }

    public void run(Object actions, Map<String, Object> ctx, int slot, AuctionLot l) {
        if (actions == null) return;
        if (actions instanceof List<?> list) {
            for (Object a : new ArrayList<>(list)) runOne(a, ctx, slot, l);
        } else {
            runOne(actions, ctx, slot, l);
        }
    }

    private void runOne(Object a, Map<String, Object> ctx, int slot, AuctionLot l) {
        if (a == null) return;
        if (a instanceof String s) {
            String t = s.trim();
            int close = t.indexOf(']');
            if (t.startsWith("[") && close > 0) {
                String tag = t.substring(1, close).trim().toLowerCase(Locale.ROOT);
                runKey(tag, t.substring(close + 1).trim(), ctx, slot, l);
            } else {
                pl.messages().raw(player, s, ctx);
            }
            return;
        }
        if (a instanceof Map<?, ?> raw) {
            Map<String, Object> m = YamlUtil.cast(raw);
            if (m.containsKey("commands") || m.containsKey("requirements")) {
                for (Object req : YamlUtil.map(m, "requirements").values()) {
                    if (!(req instanceof Map)) continue;
                    Map<String, Object> rq = YamlUtil.cast(req);
                    String expr = YamlUtil.str(rq, "expression", YamlUtil.str(rq, "input", ""));
                    boolean ok = expr.isEmpty() || ConditionParser.test(pl.text().apply(expr, player, ctx), player);
                    if (ok) run(rq.get("commands"), ctx, slot, l);
                    else run(rq.get("deny_commands"), ctx, slot, l);
                }
                run(m.get("commands"), ctx, slot, l);
                return;
            }
            if (m.containsKey("if")) {
                boolean ok = true;
                for (String c : YamlUtil.strings(m.get("if"))) {
                    if (!ConditionParser.test(pl.text().apply(c, player, ctx), player)) {
                        ok = false;
                        break;
                    }
                }
                if (ok) run(m.get("do"), ctx, slot, l);
                else {
                    Object e = m.get("else");
                    if (e instanceof Map<?, ?> em && em.containsKey("if")) runOne(e, ctx, slot, l);
                    else run(e, ctx, slot, l);
                }
                return;
            }
            for (Map.Entry<String, Object> e : m.entrySet()) runKey(e.getKey().toLowerCase(Locale.ROOT), e.getValue(), ctx, slot, l);
        }
    }

    private void runKey(String k, Object v, Map<String, Object> ctx, int slot, AuctionLot l) {
        String sv = v == null ? "" : TextFormatter.stringify(v);
        switch (k) {
            case "sound" -> TextFormatter.sound(player, pl.text().apply(sv, player, ctx));
            case "message", "msg" -> pl.messages().raw(player, sv, ctx);
            case "open" -> openFrom(v, ctx);
            case "previous_page" -> {
                if (page > 0) {
                    page--;
                    refresh();
                }
            }
            case "next_page" -> {
                if (page + 1 < maxPage()) {
                    page++;
                    refresh();
                }
            }
            case "next_sorting" -> {
                int n = Math.max(1, pl.settings().sorting.size());
                sort = (sort + 1) % n;
                page = 0;
                refresh();
            }
            case "research", "refresh" -> refresh();
            case "update" -> updateSlot(slot);
            case "die" -> {
                visuals.remove(slot);
                refresh();
            }
            case "back_or_close", "back" -> pl.menus().back(this);
            case "close" -> player.closeInventory();
            case "take_lot" -> pl.auction().take(player, l, this);
            case "accept" -> pl.auction().accept(player, this);
            case "buy_lot" -> pl.auction().buy(player, l != null ? l : lot, this);
            case "do_sell" -> pl.auction().doSellGui(player, this);
            case "resell" -> pl.auction().resell(player);
            case "open_buy_menu" -> pl.auction().openBuy(player, l, this);
            case "quick_buy" -> pl.auction().quickBuy(player, l, this);
            case "open_seller_lots" -> {
                if (l != null) pl.menus().openSeller(player, l.seller, l.sellerName, this);
            }
            case "open_container_preview" -> pl.auction().openContainer(player, l, this);
            case "console" -> pl.console(pl.text().apply(sv, player, ctx));
            case "chat", "player" -> {
                String c = pl.text().apply(sv, player, ctx).trim();
                if (c.startsWith("/")) c = c.substring(1);
                if (!c.isEmpty()) player.performCommand(c);
            }
            case "delay" -> {
                String[] parts = sv.trim().split("\\s+", 2);
                long ticks = 1;
                try {
                    ticks = Long.parseLong(parts[0]);
                } catch (NumberFormatException ignored) {
                }
                if (parts.length > 1) {
                    String next = parts[1];
                    Bukkit.getScheduler().runTaskLater(pl, () -> {
                        if (pl.menus().current(player) == this) runOne(next, ctx, slot, l);
                    }, Math.max(1, ticks));
                }
            }
            case "set_param" -> {
                String[] parts = sv.trim().split("\\s+", 2);
                if (parts.length == 2) {
                    String val = pl.text().apply(parts[1], player, ctx);
                    args.put(parts[0], val);
                    vars.put(parts[0], val);
                }
            }
            case "visual" -> pl.menus().visual(player, pl.text().apply(sv, player, ctx));
            default -> {
            }
        }
    }

    private void openFrom(Object v, Map<String, Object> ctx) {
        if (v instanceof Map<?, ?> raw) {
            Map<String, Object> m = new LinkedHashMap<>(YamlUtil.cast(YamlUtil.copy(raw)));
            String id = pl.text().apply(YamlUtil.str(m, "menu", ""), player, ctx);
            m.remove("menu");
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : m.entrySet()) out.put(e.getKey(), argValue(e.getValue(), ctx));
            pl.menus().open(player, id, out, this);
        } else if (v != null) {
            pl.menus().open(player, pl.text().apply(String.valueOf(v), player, ctx), new LinkedHashMap<>(), this);
        }
    }

    private Object argValue(Object v, Map<String, Object> ctx) {
        if (v instanceof String s) {
            String r = s;
            for (int i = 0; i < 6; i++) {
                String n = pl.text().args(r, ctx);
                if (n.equals(r)) break;
                r = n;
            }
            return r;
        }
        if (v instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object o : list) out.add(argValue(o, ctx));
            return out;
        }
        return v;
    }

    public void leave() {
        leave(false);
    }

    public void leave(boolean toVault) {
        stopTask();
        if (isSellGui() && !sold && inv != null) {
            List<ItemStack> items = takeSellItems();
            boolean vault = false;
            for (ItemStack it : items) {
                if (toVault) {
                    pl.auction().storeInVault(player, it);
                    vault = true;
                } else if (!pl.auction().give(player, it, false)) vault = true;
            }
            if (vault) pl.messages().send(player, "sell_qa_moved_to_vault");
        }
    }
}
