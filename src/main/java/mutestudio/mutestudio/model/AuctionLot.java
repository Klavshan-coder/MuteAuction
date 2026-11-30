package mutestudio.mutestudio.model;

import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class AuctionLot {

    private final long id;
    private final UUID seller;
    private final String sellerName;
    private final ItemStack item;
    private final double price;
    private final String materialKey;
    private volatile UUID owner;
    private volatile long created;
    private volatile long expires;
    private volatile long protectedUntil;
    private volatile LotStatus status;
    private volatile boolean resellable;
    private volatile Set<String> tags = Set.of();
    private volatile String searchName = "";

    public AuctionLot(long id, UUID seller, String sellerName, UUID owner, ItemStack item, double price,
                      long created, long expires, long protectedUntil, LotStatus status, boolean resellable) {
        this.id = id;
        this.seller = seller;
        this.sellerName = sellerName;
        this.owner = owner;
        this.item = item.clone();
        this.price = price;
        this.created = created;
        this.expires = expires;
        this.protectedUntil = protectedUntil;
        this.status = status;
        this.resellable = resellable;
        this.materialKey = item.getType().name().toLowerCase(Locale.ROOT);
    }

    public static AuctionLot listing(long id, UUID seller, String sellerName, ItemStack item, double price,
                                     long now, long duration, long protection) {
        return new AuctionLot(id, seller, sellerName, seller, item, price, now, now + duration,
                protection > 0 ? now + protection : 0, LotStatus.ACTIVE, true);
    }

    public static AuctionLot stored(long id, UUID owner, String ownerName, ItemStack item, long now) {
        return new AuctionLot(id, owner, ownerName, owner, item, 0, now, now, 0, LotStatus.STORED, false);
    }

    public void moveToStorage(long now) {
        status = LotStatus.STORED;
        owner = seller;
        expires = now;
        resellable = true;
    }

    public void relist(long now, long duration) {
        status = LotStatus.ACTIVE;
        owner = seller;
        created = now;
        expires = now + duration;
        protectedUntil = 0;
    }

    public boolean isActive(long now) {
        return status == LotStatus.ACTIVE && expires > now;
    }

    public boolean isActive() {
        return isActive(System.currentTimeMillis());
    }

    public boolean isProtected(long now) {
        return protectedUntil > now;
    }

    public boolean isStored() {
        return status == LotStatus.STORED;
    }

    public boolean canResell() {
        return isStored() && resellable && price > 0 && owner.equals(seller);
    }

    public long id() {
        return id;
    }

    public UUID seller() {
        return seller;
    }

    public String sellerName() {
        return sellerName;
    }

    public UUID owner() {
        return owner;
    }

    public ItemStack item() {
        return item.clone();
    }

    public int amount() {
        return item.getAmount();
    }

    public String materialKey() {
        return materialKey;
    }

    public double price() {
        return price;
    }

    public double unitPrice() {
        return price / Math.max(1, item.getAmount());
    }

    public long created() {
        return created;
    }

    public long expires() {
        return expires;
    }

    public long protectedUntil() {
        return protectedUntil;
    }

    public LotStatus status() {
        return status;
    }

    public boolean resellable() {
        return resellable;
    }

    public Set<String> tags() {
        return tags;
    }

    public String searchName() {
        return searchName;
    }

    public void index(Set<String> tagSet, String name) {
        tags = Set.copyOf(tagSet);
        searchName = name;
    }

    public boolean hasTag(String tag) {
        return tags.contains(tag);
    }

    public byte[] serializeItem() {
        return item.serializeAsBytes();
    }
}
