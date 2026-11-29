package mutestudio.mutestudio.data;

import mutestudio.mutestudio.MuteAuction;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LotStorage {

    private final MuteAuction plugin;
    private final Map<Long, AuctionLot> lots = new LinkedHashMap<>();
    private long nextId = 1;

    public LotStorage(MuteAuction plugin) {
        this.plugin = plugin;
    }

    public void load(List<AuctionLot> loaded) {
        lots.clear();
        nextId = 1;
        for (AuctionLot l : loaded) {
            l.tags = plugin.tags().compute(l.item);
            lots.put(l.id, l);
            nextId = Math.max(nextId, l.id + 1);
        }
    }

    public void retag() {
        for (AuctionLot l : lots.values()) l.tags = plugin.tags().compute(l.item);
    }

    public Collection<AuctionLot> all() {
        return lots.values();
    }

    public boolean exists(AuctionLot l) {
        return l != null && lots.get(l.id) == l;
    }

    public AuctionLot createActive(UUID seller, String sellerName, ItemStack item, double price, long protect) {
        long now = System.currentTimeMillis();
        AuctionLot l = new AuctionLot();
        l.id = nextId++;
        l.seller = seller;
        l.sellerName = sellerName;
        l.owner = seller;
        l.item = item.clone();
        l.price = price;
        l.created = now;
        l.expires = now + Math.max(1000L, plugin.settings().sellingDuration);
        l.protectedUntil = protect > 0 ? now + protect : 0;
        l.status = AuctionLot.ACTIVE;
        l.resellable = true;
        l.tags = plugin.tags().compute(l.item);
        lots.put(l.id, l);
        if (!plugin.database().saveNow(l)) {
            lots.remove(l.id);
            return null;
        }
        return l;
    }

    public AuctionLot createVault(UUID owner, String name, ItemStack item, double price, boolean resellable) {
        long now = System.currentTimeMillis();
        AuctionLot l = new AuctionLot();
        l.id = nextId++;
        l.seller = owner;
        l.sellerName = name;
        l.owner = owner;
        l.item = item.clone();
        l.price = price;
        l.created = now;
        l.expires = now;
        l.protectedUntil = 0;
        l.status = AuctionLot.VAULT;
        l.resellable = resellable;
        l.tags = plugin.tags().compute(l.item);
        lots.put(l.id, l);
        if (!plugin.database().saveNow(l)) {
            lots.remove(l.id);
            return null;
        }
        return l;
    }

    public void toVault(AuctionLot l) {
        l.status = AuctionLot.VAULT;
        l.owner = l.seller;
        l.expires = System.currentTimeMillis();
        l.resellable = true;
        plugin.database().save(l);
    }

    public void relist(AuctionLot l) {
        long now = System.currentTimeMillis();
        l.status = AuctionLot.ACTIVE;
        l.owner = l.seller;
        l.created = now;
        l.expires = now + Math.max(1000L, plugin.settings().sellingDuration);
        l.protectedUntil = 0;
        plugin.database().save(l);
    }

    public boolean remove(AuctionLot l) {
        if (!exists(l)) return false;
        if (!plugin.database().deleteNow(l.id)) return false;
        lots.remove(l.id);
        return true;
    }

    public boolean restore(AuctionLot l) {
        lots.put(l.id, l);
        if (plugin.database().saveNow(l)) return true;
        lots.remove(l.id);
        return false;
    }

    public void dropExpired(AuctionLot l) {
        if (lots.remove(l.id) != null) plugin.database().delete(l.id);
    }

    public List<AuctionLot> active() {
        List<AuctionLot> out = new ArrayList<>();
        for (AuctionLot l : lots.values()) if (l.active()) out.add(l);
        return out;
    }

    public int activeCount(UUID seller) {
        int n = 0;
        for (AuctionLot l : lots.values()) if (l.active() && l.seller.equals(seller)) n++;
        return n;
    }

    public List<AuctionLot> personal(UUID player, boolean withActive) {
        List<AuctionLot> out = new ArrayList<>();
        for (AuctionLot l : lots.values()) {
            if (l.status == AuctionLot.VAULT && l.owner.equals(player)) out.add(l);
            else if (withActive && l.status == AuctionLot.ACTIVE && l.seller.equals(player)) out.add(l);
        }
        return out;
    }

    public List<AuctionLot> resellable(UUID player) {
        List<AuctionLot> out = new ArrayList<>();
        for (AuctionLot l : lots.values()) {
            if (l.status == AuctionLot.VAULT && l.owner.equals(player) && l.seller.equals(player) && l.resellable && l.price > 0) out.add(l);
        }
        return out;
    }

    public Double averageUnit(String materialKey, AuctionLot exclude) {
        List<Double> prices = new ArrayList<>();
        for (AuctionLot l : lots.values()) {
            if (l == exclude || !l.active()) continue;
            if (l.materialKey().equals(materialKey)) prices.add(l.unitPrice());
        }
        if (prices.size() < Math.max(1, plugin.settings().minSamples)) return null;
        prices.sort(Double::compare);
        int n = prices.size();
        return n % 2 == 1 ? prices.get(n / 2) : (prices.get(n / 2 - 1) + prices.get(n / 2)) / 2.0;
    }

    public UUID findSeller(String name) {
        for (AuctionLot l : lots.values()) if (l.sellerName != null && l.sellerName.equalsIgnoreCase(name)) return l.seller;
        return null;
    }

    public String sellerName(UUID id) {
        for (AuctionLot l : lots.values()) if (l.seller.equals(id) && l.sellerName != null) return l.sellerName;
        return null;
    }

    public void tick() {
        long now = System.currentTimeMillis();
        long vaultExpire = plugin.settings().vaultExpire;
        List<AuctionLot> drop = new ArrayList<>();
        for (AuctionLot l : lots.values()) {
            if (l.status == AuctionLot.ACTIVE && l.expires <= now) toVault(l);
            else if (l.status == AuctionLot.VAULT && vaultExpire > 0 && l.expires + vaultExpire <= now) drop.add(l);
        }
        for (AuctionLot l : drop) dropExpired(l);
    }
}
