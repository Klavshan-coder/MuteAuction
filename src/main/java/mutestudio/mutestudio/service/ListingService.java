package mutestudio.mutestudio.service;

import mutestudio.mutestudio.cache.TtlCache;
import mutestudio.mutestudio.config.PluginConfig;
import mutestudio.mutestudio.model.AuctionLot;
import mutestudio.mutestudio.text.Messenger;
import mutestudio.mutestudio.text.Placeholders;
import mutestudio.mutestudio.util.Format;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

public final class ListingService {

    private record PendingConfirm(String signature) {
    }

    private final Supplier<PluginConfig> config;
    private final LotService lots;
    private final ItemTagService tags;
    private final PricePolicy prices;
    private final SlotService slots;
    private final DeliveryService delivery;
    private final AccessService access;
    private final Messenger messenger;
    private final TtlCache<UUID, PendingConfirm> confirmations;
    private final TtlCache<UUID, Boolean> resellCooldowns;

    public ListingService(Supplier<PluginConfig> config, LotService lots, ItemTagService tags, PricePolicy prices,
                          SlotService slots, DeliveryService delivery, AccessService access, Messenger messenger) {
        this.config = config;
        this.lots = lots;
        this.tags = tags;
        this.prices = prices;
        this.slots = slots;
        this.delivery = delivery;
        this.access = access;
        this.messenger = messenger;
        int players = config.get().cache().maxPlayers();
        this.confirmations = new TtlCache<>(confirmTime(), players);
        this.resellCooldowns = new TtlCache<>(resellCooldown(), players);
    }

    private long confirmTime() {
        return Math.max(1, config.get().market().confirmTime());
    }

    private long resellCooldown() {
        return Math.max(1, config.get().timings().resellCooldown());
    }

    public void reload() {
        int players = config.get().cache().maxPlayers();
        confirmations.configure(confirmTime(), players);
        resellCooldowns.configure(resellCooldown(), players);
    }

    public void forget(UUID player) {
        confirmations.invalidate(player);
    }

    public void sellFromHand(Player player, String priceArgument, boolean protect) {
        if (!access.ready(player)) return;
        PlayerInventory inventory = player.getInventory();
        ItemStack hand = inventory.getItemInMainHand();
        if (hand.getType().isAir() || hand.getAmount() <= 0) {
            messenger.send(player, "sell_req_item");
            return;
        }
        double price = Format.parsePrice(priceArgument);
        if (Double.isNaN(price)) {
            messenger.send(player, "sell_req_price");
            return;
        }
        ItemStack item = hand.clone();
        Set<String> itemTags = tags.compute(item);
        if (prices.forbidden(itemTags)) {
            messenger.send(player, "illegal_item");
            return;
        }
        PriceProblem problem = prices.check(item, itemTags, price);
        if (problem != null) {
            messenger.send(player, problem.messageKey(), problem.placeholders());
            return;
        }
        if (slots.freeSlots(player) <= 0) {
            messenger.send(player, "slots_limited");
            return;
        }
        if (!confirmed(player, item, price, protect)) return;
        ItemStack current = inventory.getItemInMainHand();
        if (!current.isSimilar(item) || current.getAmount() != item.getAmount()) {
            messenger.send(player, "lots_add_error");
            return;
        }
        long protection = protect ? config.get().timings().protection() : 0;
        AuctionLot lot = lots.createListing(player.getUniqueId(), player.getName(), item, price, protection);
        if (lot == null) {
            messenger.send(player, "lots_add_error");
            return;
        }
        inventory.setItemInMainHand(null);
        messenger.send(player, "sell_success", prices.itemPlaceholders(item, price));
        if (lot.hasTag(ItemTagService.EMPTY_CONTAINER)) messenger.send(player, "empty_container_no_name_search");
    }

    private boolean confirmed(Player player, ItemStack item, double price, boolean protect) {
        String warning = prices.marketWarning(item, price);
        if (warning == null) return true;
        String signature = item.getType().name() + ':' + item.getAmount() + ':' + price + ':' + protect;
        UUID id = player.getUniqueId();
        PendingConfirm pending = confirmations.get(id).orElse(null);
        if (pending != null && pending.signature().equals(signature)) {
            confirmations.invalidate(id);
            return true;
        }
        confirmations.put(id, new PendingConfirm(signature));
        messenger.send(player, warning, prices.itemPlaceholders(item, price));
        return false;
    }

    public boolean validSellPrice(Player player, String priceArgument) {
        if (!Double.isNaN(Format.parsePrice(priceArgument))) return true;
        messenger.send(player, "sell_req_price");
        return false;
    }

    public void sellItems(Player player, List<ItemStack> items, double price) {
        int listed = 0;
        boolean forbidden = false;
        boolean slotsFull = false;
        boolean stored = false;
        PriceProblem firstProblem = null;
        for (ItemStack item : items) {
            Set<String> itemTags = tags.compute(item);
            PriceProblem problem = null;
            boolean rejected;
            if (prices.forbidden(itemTags)) {
                forbidden = true;
                rejected = true;
            } else if ((problem = prices.check(item, itemTags, price)) != null) {
                if (firstProblem == null) firstProblem = problem;
                rejected = true;
            } else if (slots.freeSlots(player) <= 0) {
                slotsFull = true;
                rejected = true;
            } else {
                rejected = lots.createListing(player.getUniqueId(), player.getName(), item, price, 0) == null;
            }
            if (!rejected) listed++;
            else if (!delivery.give(player, item, false)) stored = true;
        }
        if (listed > 0) messenger.send(player, "sell_gui", Placeholders.of("count", listed, "price", Format.price(price)));
        if (forbidden) messenger.send(player, "illegal_item");
        if (firstProblem != null) messenger.send(player, firstProblem.messageKey(), firstProblem.placeholders());
        if (slotsFull) messenger.send(player, "slots_limited");
        if (stored) messenger.send(player, "sell_qa_moved_to_vault");
    }

    public void resell(Player player) {
        if (!access.ready(player)) return;
        UUID id = player.getUniqueId();
        long cooldown = resellCooldowns.remainingMillis(id);
        if (cooldown > 0) {
            messenger.send(player, "resell_failed", Placeholders.of("time", (long) Math.ceil(cooldown / 1000.0)));
            return;
        }
        List<AuctionLot> candidates = lots.resellable(id).stream()
                .filter(lot -> !prices.forbidden(lot.tags()) && prices.check(lot.item(), lot.tags(), lot.price()) == null)
                .toList();
        if (candidates.isEmpty()) {
            messenger.send(player, "has_no_items_resell");
            return;
        }
        int free = slots.freeSlots(player);
        if (free <= 0) {
            messenger.send(player, "slots_limited");
            return;
        }
        int count = 0;
        for (AuctionLot lot : candidates) {
            if (count >= free) break;
            lots.relist(lot);
            count++;
        }
        resellCooldowns.put(id, Boolean.TRUE);
        messenger.send(player, "resell_success", Placeholders.of("count", count));
    }

    public void cleanup() {
        confirmations.cleanup();
        resellCooldowns.cleanup();
    }

    public void clear() {
        confirmations.invalidateAll();
        resellCooldowns.invalidateAll();
    }
}
