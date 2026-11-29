package mutestudio.mutestudio.auction;

import mutestudio.mutestudio.MuteAuction;
import mutestudio.mutestudio.config.MessageConfig;
import mutestudio.mutestudio.config.PluginConfig;
import mutestudio.mutestudio.data.AuctionLot;
import mutestudio.mutestudio.menu.MenuSession;
import mutestudio.mutestudio.util.TextFormatter;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class AuctionManager {

    private record Pending(String sig, long until) {
    }

    private record Problem(String key, Map<String, Object> ph) {
    }

    private final MuteAuction pl;
    private final Map<UUID, Long> joins = new HashMap<>();
    private final Map<UUID, Long> resellCooldown = new HashMap<>();
    private final Map<UUID, Pending> pending = new HashMap<>();

    public AuctionManager(MuteAuction pl) {
        this.pl = pl;
    }

    public void joined(Player p) {
        joins.put(p.getUniqueId(), System.currentTimeMillis());
    }

    public void quit(Player p) {
        joins.remove(p.getUniqueId());
        pending.remove(p.getUniqueId());
    }

    public boolean ready(Player p) {
        if (!pl.settings().enabled || !pl.economy().ready()) {
            pl.messages().send(p, "auction_is_disabled");
            return false;
        }
        if (pl.settings().joinDelayEnabled && !p.hasPermission("muteauction.bypass.delay")) {
            Long j = joins.get(p.getUniqueId());
            if (j != null) {
                long left = j + pl.settings().joinDelay - System.currentTimeMillis();
                if (left > 0) {
                    pl.messages().send(p, "post_join_use_delay", MessageConfig.ph("time", (long) Math.ceil(left / 1000.0)));
                    return false;
                }
            }
        }
        return true;
    }

    public int maxSlots(Player p) {
        PluginConfig s = pl.settings();
        int max = s.defaultSlots;
        for (PluginConfig.PermValue v : s.selectMax) if (p.hasPermission(v.perm())) max = Math.max(max, v.value());
        for (PluginConfig.PermValue v : s.addSlots) if (p.hasPermission(v.perm())) max += v.value();
        return max;
    }

    public int freeSlots(Player p) {
        return Math.max(0, maxSlots(p) - pl.lots().activeCount(p.getUniqueId()));
    }

    private Map<String, Object> itemPh(ItemStack item, double price) {
        Map<String, Object> m = new HashMap<>();
        m.put("item_type", TextFormatter.itemName(item));
        m.put("count", item.getAmount());
        m.put("count_suffix", item.getAmount() > 1 ? " x" + item.getAmount() : "");
        m.put("price", TextFormatter.price(price));
        return m;
    }

    private boolean illegal(Set<String> tags) {
        for (String e : pl.settings().illegal) if (pl.tags().matches(e, tags)) return true;
        return false;
    }

    private Problem priceProblem(ItemStack item, Set<String> tags, double price) {
        PluginConfig s = pl.settings();
        if (!s.pricesEnabled) return null;
        int amount = Math.max(1, item.getAmount());
        double maxUnit = s.maxPrice;
        boolean maxTag = false;
        for (Map.Entry<String, Double> e : s.maxByTag.entrySet()) {
            if (pl.tags().matches(e.getKey(), tags)) {
                maxUnit = e.getValue();
                maxTag = true;
                break;
            }
        }
        double minUnit = s.minPrice;
        boolean minTag = false;
        for (Map.Entry<String, Double> e : s.minByTag.entrySet()) {
            if (pl.tags().matches(e.getKey(), tags)) {
                minUnit = e.getValue();
                minTag = true;
                break;
            }
        }
        double max = maxUnit * amount;
        double min = minUnit * amount;
        if (maxUnit > 0 && price > max) {
            Map<String, Object> ph = itemPh(item, price);
            ph.put("max", TextFormatter.price(max));
            return new Problem(maxTag ? "maximum_price" : "maximum_price_default", ph);
        }
        if (price < min) {
            Map<String, Object> ph = itemPh(item, price);
            ph.put("min", TextFormatter.price(min));
            return new Problem(minTag ? "minimum_price" : "minimum_price_default", ph);
        }
        return null;
    }

    public void sell(Player p, String priceArg, boolean protect) {
        if (!ready(p)) return;
        PlayerInventory inv = p.getInventory();
        ItemStack hand = inv.getItemInMainHand();
        if (hand == null || hand.getType().isAir() || hand.getAmount() <= 0) {
            pl.messages().send(p, "sell_req_item");
            return;
        }
        double price = TextFormatter.parsePrice(priceArg);
        if (Double.isNaN(price)) {
            pl.messages().send(p, "sell_req_price");
            return;
        }
        ItemStack item = hand.clone();
        Set<String> tags = pl.tags().compute(item);
        if (illegal(tags)) {
            pl.messages().send(p, "illegal_item");
            return;
        }
        Problem pr = priceProblem(item, tags, price);
        if (pr != null) {
            pl.messages().send(p, pr.key(), pr.ph());
            return;
        }
        if (freeSlots(p) <= 0) {
            pl.messages().send(p, "slots_limited");
            return;
        }
        PluginConfig s = pl.settings();
        if (s.marketEnabled) {
            String key = item.getType().name().toLowerCase(Locale.ROOT);
            Double avg = pl.lots().averageUnit(key, null);
            if (avg != null && avg > 0) {
                double unit = price / Math.max(1, item.getAmount());
                double cheap = s.marketValue(key, "too_cheap_factor", s.tooCheap);
                double exp = s.marketValue(key, "too_expensive_factor", s.tooExpensive);
                String warn = unit < avg * cheap ? "sell_too_cheap" : unit > avg * exp ? "sell_too_expensive" : null;
                if (warn != null) {
                    String sig = key + ":" + item.getAmount() + ":" + price + ":" + protect;
                    long now = System.currentTimeMillis();
                    Pending pd = pending.get(p.getUniqueId());
                    if (pd == null || !pd.sig().equals(sig) || pd.until() < now) {
                        pending.put(p.getUniqueId(), new Pending(sig, now + s.confirmMs));
                        pl.messages().send(p, warn, itemPh(item, price));
                        return;
                    }
                    pending.remove(p.getUniqueId());
                }
            }
        }
        ItemStack again = inv.getItemInMainHand();
        if (again == null || !again.isSimilar(item) || again.getAmount() != item.getAmount()) {
            pl.messages().send(p, "lots_add_error");
            return;
        }
        AuctionLot l = pl.lots().createActive(p.getUniqueId(), p.getName(), item, price, protect ? s.dsellProtection : 0);
        if (l == null) {
            pl.messages().send(p, "lots_add_error");
            return;
        }
        inv.setItemInMainHand(null);
        pl.messages().send(p, "sell_success", itemPh(item, price));
        if (l.tags.contains("empty_container")) pl.messages().send(p, "empty_container_no_name_search");
        MenuSession cur = pl.menus().current(p);
        if (cur != null) cur.refresh();
    }

    public void openSellGui(Player p, String priceArg) {
        if (!ready(p)) return;
        double price = TextFormatter.parsePrice(priceArg);
        if (Double.isNaN(price)) {
            pl.messages().send(p, "sell_req_price");
            return;
        }
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("__price", price);
        pl.menus().open(p, pl.settings().sellGuiMenu, a, null);
    }

    public void doSellGui(Player p, MenuSession s) {
        if (s.sold) return;
        s.sold = true;
        List<ItemStack> items = s.takeSellItems();
        List<ItemStack> back = new ArrayList<>();
        Problem first = null;
        boolean illegalFound = false;
        boolean slotsFull = false;
        int count = 0;
        for (ItemStack it : items) {
            Set<String> tags = pl.tags().compute(it);
            if (illegal(tags)) {
                illegalFound = true;
                back.add(it);
                continue;
            }
            Problem pr = priceProblem(it, tags, s.price);
            if (pr != null) {
                if (first == null) first = pr;
                back.add(it);
                continue;
            }
            if (freeSlots(p) <= 0) {
                slotsFull = true;
                back.add(it);
                continue;
            }
            if (pl.lots().createActive(p.getUniqueId(), p.getName(), it, s.price, 0) == null) {
                back.add(it);
                continue;
            }
            count++;
        }
        boolean vault = false;
        for (ItemStack it : back) if (!give(p, it, false)) vault = true;
        if (count > 0) pl.messages().send(p, "sell_gui", MessageConfig.ph("count", count, "price", TextFormatter.price(s.price)));
        if (illegalFound) pl.messages().send(p, "illegal_item");
        if (first != null) pl.messages().send(p, first.key(), first.ph());
        if (slotsFull) pl.messages().send(p, "slots_limited");
        if (vault) pl.messages().send(p, "sell_qa_moved_to_vault");
        p.closeInventory();
    }

    public boolean suspicious(AuctionLot l) {
        PluginConfig s = pl.settings();
        if (!s.marketEnabled) return false;
        String key = l.materialKey();
        double unit = l.unitPrice();
        double sp = s.marketValue(key, "suspicious_price", -1);
        if (sp > 0 && unit >= sp) return true;
        Double avg = pl.lots().averageUnit(key, l);
        return avg != null && avg > 0 && unit > avg * s.marketValue(key, "suspicious_factor", s.suspicious);
    }

    private boolean valid(Player p, AuctionLot l, MenuSession s) {
        if (l == null || !pl.lots().exists(l) || !l.active()) {
            pl.messages().send(p, "outdated_lot");
            if (s != null) s.refresh();
            return false;
        }
        return true;
    }

    public void openBuy(Player p, AuctionLot l, MenuSession from) {
        if (!valid(p, l, from)) return;
        if (l.seller.equals(p.getUniqueId())) {
            take(p, l, from);
            return;
        }
        String id = suspicious(l) ? pl.settings().suspiciousMenu : pl.settings().confirmMenu;
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("__lot", l);
        pl.menus().open(p, id, a, from);
    }

    public void quickBuy(Player p, AuctionLot l, MenuSession from) {
        if (!valid(p, l, from)) return;
        if (suspicious(l)) {
            openBuy(p, l, from);
            return;
        }
        buy(p, l, from);
    }

    public void openContainer(Player p, AuctionLot l, MenuSession from) {
        if (!valid(p, l, from)) return;
        String id = l.materialKey().endsWith("bundle") ? pl.settings().bundleMenu : pl.settings().containerMenu;
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("__lot", l);
        pl.menus().open(p, id, a, from);
    }

    public void accept(Player p, MenuSession s) {
        AuctionLot l = s.lot;
        boolean ok = buy(p, l, null);
        if (ok || !pl.lots().exists(l)) pl.menus().back(s);
    }

    public boolean buy(Player p, AuctionLot l, MenuSession s) {
        if (!ready(p)) return false;
        if (!valid(p, l, s)) return false;
        if (l.seller.equals(p.getUniqueId())) {
            pl.messages().send(p, "not_owner_lot");
            return false;
        }
        if (l.protectedUntil > System.currentTimeMillis()) {
            pl.messages().send(p, "lot_protected");
            return false;
        }
        double price = l.price;
        if (!pl.economy().has(p, price) || !pl.economy().withdraw(p, price)) {
            pl.messages().send(p, "insufficient_balance");
            return false;
        }
        if (!pl.lots().remove(l)) {
            pl.economy().deposit(p, price);
            pl.messages().send(p, "outdated_lot");
            MenuSession cur = pl.menus().current(p);
            if (cur != null) cur.refresh();
            return false;
        }
        OfflinePlayer seller = Bukkit.getOfflinePlayer(l.seller);
        if (!pl.economy().deposit(seller, price)) {
            pl.economy().deposit(p, price);
            if (!pl.lots().restore(l)) pl.getLogger().severe("Лот #" + l.id + " не удалось вернуть после ошибки экономики, предмет: " + l.item);
            pl.getLogger().warning("Не удалось зачислить деньги продавцу " + l.sellerName + " за лот #" + l.id + ", покупка отменена.");
            pl.messages().send(p, "lots_add_error");
            return false;
        }
        give(p, l.item, true);
        Map<String, Object> ph = itemPh(l.item, price);
        pl.messages().send(p, "buy_success", ph);
        Player online = Bukkit.getPlayer(l.seller);
        if (online != null) {
            Map<String, Object> sp = new HashMap<>(ph);
            sp.put("buyer", p.getName());
            pl.messages().send(online, "on_sell_lot", sp);
            MenuSession os = pl.menus().current(online);
            if (os != null) os.refresh();
        }
        MenuSession cur = pl.menus().current(p);
        if (cur != null) cur.refresh();
        return true;
    }

    public void take(Player p, AuctionLot l, MenuSession s) {
        if (l == null || !pl.lots().exists(l)) {
            pl.messages().send(p, "outdated_lot");
            MenuSession cur = pl.menus().current(p);
            if (cur != null) cur.refresh();
            return;
        }
        UUID id = p.getUniqueId();
        if (l.status == AuctionLot.ACTIVE) {
            if (!l.seller.equals(id)) {
                pl.messages().send(p, "not_owner_lot");
                return;
            }
            if (fits(p, l.item)) {
                if (!pl.lots().remove(l)) {
                    pl.messages().send(p, "lots_add_error");
                    return;
                }
                addOrDrop(p, l.item);
                pl.messages().send(p, "item_taken");
            } else {
                pl.lots().toVault(l);
                pl.messages().send(p, "err_full_inv_added_to_vault");
            }
        } else {
            if (!l.owner.equals(id)) {
                pl.messages().send(p, "not_owner_lot");
                return;
            }
            if (!fits(p, l.item)) {
                pl.messages().send(p, "vault_take_inv_is_full");
                return;
            }
            if (!pl.lots().remove(l)) {
                pl.messages().send(p, "lots_add_error");
                return;
            }
            addOrDrop(p, l.item);
        }
        MenuSession cur = pl.menus().current(p);
        if (cur != null) cur.refresh();
    }

    public void resell(Player p) {
        if (!ready(p)) return;
        long now = System.currentTimeMillis();
        Long cd = resellCooldown.get(p.getUniqueId());
        if (cd != null && cd > now) {
            pl.messages().send(p, "resell_failed", MessageConfig.ph("time", (long) Math.ceil((cd - now) / 1000.0)));
            return;
        }
        List<AuctionLot> items = pl.lots().resellable(p.getUniqueId());
        items.removeIf(l -> illegal(l.tags) || priceProblem(l.item, l.tags, l.price) != null);
        if (items.isEmpty()) {
            pl.messages().send(p, "has_no_items_resell");
            return;
        }
        int free = freeSlots(p);
        if (free <= 0) {
            pl.messages().send(p, "slots_limited");
            return;
        }
        int n = 0;
        for (AuctionLot l : items) {
            if (n >= free) break;
            pl.lots().relist(l);
            n++;
        }
        resellCooldown.put(p.getUniqueId(), now + pl.settings().resellCooldown);
        pl.messages().send(p, "resell_success", MessageConfig.ph("count", n));
        MenuSession cur = pl.menus().current(p);
        if (cur != null) cur.refresh();
    }

    public boolean fits(Player p, ItemStack item) {
        int need = item.getAmount();
        int max = Math.max(1, item.getMaxStackSize());
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s == null || s.getType().isAir()) need -= max;
            else if (s.isSimilar(item)) need -= Math.max(0, max - s.getAmount());
            if (need <= 0) return true;
        }
        return need <= 0;
    }

    private void addOrDrop(Player p, ItemStack item) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(item.clone());
        if (left == null) return;
        for (ItemStack rest : left.values()) {
            if (rest == null || rest.getType().isAir()) continue;
            if (pl.lots().createVault(p.getUniqueId(), p.getName(), rest, 0, false) == null) {
                p.getWorld().dropItemNaturally(p.getLocation(), rest);
            }
        }
    }

    public boolean give(Player p, ItemStack item, boolean notify) {
        if (fits(p, item)) {
            addOrDrop(p, item);
            return true;
        }
        storeInVault(p, item);
        if (notify) pl.messages().send(p, "err_full_inv_added_to_vault");
        return false;
    }

    public void storeInVault(Player p, ItemStack item) {
        if (pl.lots().createVault(p.getUniqueId(), p.getName(), item, 0, false) == null) {
            pl.getLogger().warning("Не удалось сохранить предмет в хранилище " + p.getName() + ", предмет выброшен рядом с игроком.");
            p.getWorld().dropItemNaturally(p.getLocation(), item.clone());
        }
    }

    public void openSearch(Player p, String query, double maxPrice, double maxUnit, MenuSession from) {
        openSearch(p, query, null, maxPrice, maxUnit, from);
    }

    public void openSearch(Player p, String query, String title, double maxPrice, double maxUnit, MenuSession from) {
        if (!ready(p)) return;
        List<String> exprs = pl.tags().resolveSearch(query);
        String q = query.toLowerCase(Locale.ROOT);
        boolean byName = false;
        for (AuctionLot l : pl.lots().active()) {
            if (nameMatch(l, q)) {
                byName = true;
                break;
            }
        }
        if (exprs.isEmpty() && !byName) {
            pl.messages().send(p, "search_not_found");
            return;
        }
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("__search", query);
        a.put("__search_exprs", exprs);
        if (title != null) a.put("__search_title", title);
        a.put("__max_price", maxPrice);
        a.put("__max_unit", maxUnit);
        pl.menus().open(p, pl.settings().ahMenu, a, from);
    }

    private static boolean nameMatch(AuctionLot l, String q) {
        if (q.isEmpty()) return false;
        ItemMeta meta = l.item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) return false;
        return TextFormatter.plain(meta.displayName()).toLowerCase(Locale.ROOT).replace('ё', 'е').contains(q.replace('ё', 'е'));
    }

    public List<AuctionLot> query(MenuSession s) {
        List<AuctionLot> out = new ArrayList<>();
        String catExpr = s.searchText == null && s.seller == null ? pl.categories().get(s.category) : null;
        String q = s.searchText == null ? null : s.searchText.toLowerCase(Locale.ROOT);
        for (AuctionLot l : pl.lots().active()) {
            if (s.seller != null && !l.seller.equals(s.seller)) continue;
            if (catExpr != null && !catExpr.isEmpty() && !pl.tags().matches(catExpr, l.tags)) continue;
            if (q != null) {
                boolean ok = nameMatch(l, q);
                if (!ok && s.searchExprs != null) {
                    for (String e : s.searchExprs) {
                        if (pl.tags().matches(e, l.tags)) {
                            ok = true;
                            break;
                        }
                    }
                }
                if (!ok) continue;
            }
            if (s.maxPrice > 0 && l.price > s.maxPrice) continue;
            if (s.maxUnit > 0 && l.unitPrice() > s.maxUnit) continue;
            out.add(l);
        }
        List<String> sorting = pl.settings().sorting;
        String mode = sorting.isEmpty() ? "newest" : sorting.get(s.sort % sorting.size());
        Comparator<AuctionLot> c = switch (mode) {
            case "oldest" -> Comparator.comparingLong(l -> l.created);
            case "cheaper" -> Comparator.comparingDouble((AuctionLot l) -> l.price).thenComparingDouble(AuctionLot::unitPrice);
            case "expensive" -> Comparator.comparingDouble((AuctionLot l) -> l.price).reversed();
            case "cheaper_unit" -> Comparator.comparingDouble(AuctionLot::unitPrice);
            case "expensive_unit" -> Comparator.comparingDouble(AuctionLot::unitPrice).reversed();
            default -> Comparator.comparingLong((AuctionLot l) -> l.created).reversed();
        };
        out.sort(c);
        return out;
    }
}
