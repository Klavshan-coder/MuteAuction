package mutestudio.mutestudio.data;

import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class AuctionLot {

    public static final int ACTIVE = 0;
    public static final int VAULT = 1;

    public long id;
    public UUID seller;
    public String sellerName;
    public UUID owner;
    public ItemStack item;
    public double price;
    public long created;
    public long expires;
    public long protectedUntil;
    public int status;
    public boolean resellable;
    public Set<String> tags;

    public boolean active() {
        return status == ACTIVE && expires > System.currentTimeMillis();
    }

    public double unitPrice() {
        return price / Math.max(1, item.getAmount());
    }

    public String materialKey() {
        return item.getType().name().toLowerCase(Locale.ROOT);
    }
}
